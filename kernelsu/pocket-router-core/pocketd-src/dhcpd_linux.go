//go:build linux

package main

import (
	"encoding/binary"
	"fmt"
	"net"
	"os"
	"runtime"
	"syscall"
	"unsafe"
)

func htons(v uint16) uint16 {
	return (v << 8) | (v >> 8)
}

func ipHeaderChecksum(hdr []byte) uint16 {
	var sum uint32
	for i := 0; i < len(hdr); i += 2 {
		if i+1 < len(hdr) {
			sum += uint32(binary.BigEndian.Uint16(hdr[i : i+2]))
		} else {
			sum += uint32(hdr[i]) << 8
		}
	}
	for (sum >> 16) > 0 {
		sum = (sum & 0xFFFF) + (sum >> 16)
	}
	return ^uint16(sum)
}

type linuxDHCPPacketConn struct {
	file    *os.File
	rawConn syscall.RawConn
}

func openDHCPPacketConn(ifaceName string) (dhcpPacketConn, error) {
	ifi, err := net.InterfaceByName(ifaceName)
	if err != nil {
		return nil, err
	}
	proto := htons(syscall.ETH_P_IP)
	fd, err := syscall.Socket(syscall.AF_PACKET, syscall.SOCK_DGRAM, int(proto))
	if err != nil {
		return nil, err
	}

	// Classic BPF filter matching non-fragmented IPv4 UDP packets with dport == 67.
	bpf := []syscall.SockFilter{
		{Code: syscall.BPF_LD | syscall.BPF_B | syscall.BPF_ABS, K: 0},                   // 0: ver+ihl
		{Code: syscall.BPF_ALU | syscall.BPF_RSH | syscall.BPF_K, K: 4},                  // 1: ver
		{Code: syscall.BPF_JMP | syscall.BPF_JEQ | syscall.BPF_K, Jt: 0, Jf: 8, K: 4},    // 2: ver == 4
		{Code: syscall.BPF_LD | syscall.BPF_B | syscall.BPF_ABS, K: 9},                   // 3: proto
		{Code: syscall.BPF_JMP | syscall.BPF_JEQ | syscall.BPF_K, Jt: 0, Jf: 6, K: 17},   // 4: proto == UDP
		{Code: syscall.BPF_LD | syscall.BPF_H | syscall.BPF_ABS, K: 6},                   // 5: flags+frag
		{Code: syscall.BPF_JMP | syscall.BPF_JSET | syscall.BPF_K, Jt: 4, Jf: 0, K: 0x1fff}, // 6: drop fragments
		{Code: syscall.BPF_LDX | syscall.BPF_B | syscall.BPF_MSH, K: 0},                  // 7: X = IHL
		{Code: syscall.BPF_LD | syscall.BPF_H | syscall.BPF_IND, K: 2},                   // 8: UDP dport
		{Code: syscall.BPF_JMP | syscall.BPF_JEQ | syscall.BPF_K, Jt: 0, Jf: 1, K: 67},   // 9: dport == 67
		{Code: syscall.BPF_RET | syscall.BPF_K, K: 2048},                                 // 10: accept
		{Code: syscall.BPF_RET | syscall.BPF_K, K: 0},                                    // 11: drop
	}
	prog := syscall.SockFprog{
		Len:    uint16(len(bpf)),
		Filter: &bpf[0],
	}
	_, _, errno := syscall.Syscall6(
		syscall.SYS_SETSOCKOPT,
		uintptr(fd),
		uintptr(syscall.SOL_SOCKET),
		uintptr(syscall.SO_ATTACH_FILTER),
		uintptr(unsafe.Pointer(&prog)),
		unsafe.Sizeof(prog),
		0,
	)
	runtime.KeepAlive(bpf)
	if errno != 0 {
		_ = syscall.Close(fd)
		return nil, fmt.Errorf("attach dhcp bpf filter: %w", errno)
	}

	if err := syscall.Bind(fd, &syscall.SockaddrLinklayer{
		Protocol: proto,
		Ifindex:  ifi.Index,
	}); err != nil {
		_ = syscall.Close(fd)
		return nil, fmt.Errorf("bind af_packet on %s: %w", ifaceName, err)
	}
	if err := syscall.SetNonblock(fd, true); err != nil {
		_ = syscall.Close(fd)
		return nil, fmt.Errorf("set nonblock on dhcp socket: %w", err)
	}

	f := os.NewFile(uintptr(fd), "dhcp-raw-"+ifaceName)
	rawConn, err := f.SyscallConn()
	if err != nil {
		_ = f.Close()
		return nil, err
	}
	return &linuxDHCPPacketConn{file: f, rawConn: rawConn}, nil
}

func (c *linuxDHCPPacketConn) ReadDHCP(buf []byte) ([]byte, *net.UDPAddr, error) {
	for {
		var n int
		var from syscall.Sockaddr
		var readErr error
		err := c.rawConn.Read(func(fd uintptr) bool {
			n, from, readErr = syscall.Recvfrom(int(fd), buf, 0)
			return readErr != syscall.EAGAIN && readErr != syscall.EWOULDBLOCK
		})
		if err != nil {
			return nil, nil, err
		}
		if readErr != nil {
			if readErr == syscall.EINTR {
				continue
			}
			return nil, nil, readErr
		}
		if ll, ok := from.(*syscall.SockaddrLinklayer); ok && ll.Pkttype == syscall.PACKET_OUTGOING {
			continue
		}
		payload, ok := extractDHCPPayloadFromIPv4(buf[:n])
		if !ok {
			continue
		}
		return payload, nil, nil
	}
}

func (c *linuxDHCPPacketConn) WriteLoopback(_ []byte, _ *net.UDPAddr) error {
	return nil
}

func (c *linuxDHCPPacketConn) Close() error {
	return c.file.Close()
}

func sendRawDHCPReply(ifaceName string, srcIP, dstIP net.IP, dstMAC net.HardwareAddr, broadcast bool, payload []byte) error {
	ifi, err := net.InterfaceByName(ifaceName)
	if err != nil {
		return err
	}
	sIP := srcIP.To4()
	if sIP == nil {
		return fmt.Errorf("invalid source IPv4")
	}
	dIP := net.IPv4bcast.To4()
	if !broadcast && dstIP != nil && dstIP.To4() != nil {
		dIP = dstIP.To4()
	}

	udpLen := 8 + len(payload)
	totalLen := 20 + udpLen
	pkt := make([]byte, totalLen)

	// IPv4 header
	pkt[0] = 0x45
	pkt[1] = 0x00
	binary.BigEndian.PutUint16(pkt[2:4], uint16(totalLen))
	binary.BigEndian.PutUint16(pkt[6:8], 0x4000) // DF
	pkt[8] = 64                                  // TTL
	pkt[9] = syscall.IPPROTO_UDP
	copy(pkt[12:16], sIP)
	copy(pkt[16:20], dIP)
	binary.BigEndian.PutUint16(pkt[10:12], ipHeaderChecksum(pkt[:20]))

	// UDP header (src 67 -> dst 68) with valid RFC 768 checksum.
	binary.BigEndian.PutUint16(pkt[20:22], 67)
	binary.BigEndian.PutUint16(pkt[22:24], 68)
	binary.BigEndian.PutUint16(pkt[24:26], uint16(udpLen))
	copy(pkt[28:], payload)
	binary.BigEndian.PutUint16(pkt[26:28], udpIPv4Checksum(sIP, dIP, pkt[20:]))

	proto := int(htons(syscall.ETH_P_IP))
	fd, err := syscall.Socket(syscall.AF_PACKET, syscall.SOCK_DGRAM, proto)
	if err != nil {
		return err
	}
	defer syscall.Close(fd)

	sa := &syscall.SockaddrLinklayer{
		Protocol: htons(syscall.ETH_P_IP),
		Ifindex:  ifi.Index,
		Halen:    6,
	}
	if broadcast || len(dstMAC) < 6 {
		for i := 0; i < 6; i++ {
			sa.Addr[i] = 0xFF
		}
	} else {
		copy(sa.Addr[:6], dstMAC[:6])
	}
	return syscall.Sendto(fd, pkt, 0, sa)
}
