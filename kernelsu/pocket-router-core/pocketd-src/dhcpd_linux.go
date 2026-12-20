//go:build linux

package main

import (
	"encoding/binary"
	"fmt"
	"net"
	"syscall"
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

	// UDP header (src 67 -> dst 68; checksum 0 is valid per RFC 768 for IPv4)
	binary.BigEndian.PutUint16(pkt[20:22], 67)
	binary.BigEndian.PutUint16(pkt[22:24], 68)
	binary.BigEndian.PutUint16(pkt[24:26], uint16(udpLen))
	copy(pkt[28:], payload)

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
