//go:build linux

package main

import (
	"encoding/binary"
	"fmt"
	"net"
	"syscall"
)

func killConntrackEntry(proto uint8, srcIP, dstIP net.IP, srcPort, dstPort uint16) error {
	msg, err := buildConntrackDeleteMsg(proto, srcIP, dstIP, srcPort, dstPort)
	if err != nil {
		return err
	}
	fd, err := syscall.Socket(syscall.AF_NETLINK, syscall.SOCK_RAW, netlinkNetfilter)
	if err != nil {
		return fmt.Errorf("open NETLINK_NETFILTER: %w", err)
	}
	defer syscall.Close(fd)

	tv := syscall.Timeval{Sec: 2, Usec: 0}
	_ = syscall.SetsockoptTimeval(fd, syscall.SOL_SOCKET, syscall.SO_RCVTIMEO, &tv)
	_ = syscall.SetsockoptTimeval(fd, syscall.SOL_SOCKET, syscall.SO_SNDTIMEO, &tv)

	sa := &syscall.SockaddrNetlink{Family: syscall.AF_NETLINK}
	if err := syscall.Sendto(fd, msg, 0, sa); err != nil {
		return fmt.Errorf("send ctnetlink delete: %w", err)
	}

	buf := make([]byte, 4096)
	n, _, err := syscall.Recvfrom(fd, buf, 0)
	if err != nil {
		return fmt.Errorf("recv ctnetlink ack: %w", err)
	}
	if n < nlmsgHeaderLen+4 {
		return fmt.Errorf("short ctnetlink reply (%d bytes)", n)
	}
	msgType := binary.LittleEndian.Uint16(buf[4:6])
	if msgType != nlmsgTypeError {
		return fmt.Errorf("unexpected ctnetlink reply type 0x%x", msgType)
	}
	errno := int32(binary.LittleEndian.Uint32(buf[nlmsgHeaderLen : nlmsgHeaderLen+4]))
	if errno == 0 {
		return nil
	}
	sysErr := syscall.Errno(-errno)
	if sysErr == syscall.ENOENT {
		return errConntrackNotFound
	}
	return fmt.Errorf("ctnetlink delete failed: %w", sysErr)
}
