//go:build linux

package main

import (
	"encoding/binary"
	"fmt"
	"syscall"
	"time"
)

const netlinkGeneric = 16

func openGenlSocket() (int, error) {
	fd, err := syscall.Socket(syscall.AF_NETLINK, syscall.SOCK_RAW, netlinkGeneric)
	if err != nil {
		return -1, err
	}
	tv := syscall.Timeval{Sec: 3, Usec: 0}
	_ = syscall.SetsockoptTimeval(fd, syscall.SOL_SOCKET, syscall.SO_RCVTIMEO, &tv)
	_ = syscall.SetsockoptTimeval(fd, syscall.SOL_SOCKET, syscall.SO_SNDTIMEO, &tv)
	sa := &syscall.SockaddrNetlink{Family: syscall.AF_NETLINK}
	if err := syscall.Bind(fd, sa); err != nil {
		_ = syscall.Close(fd)
		return -1, err
	}
	return fd, nil
}

func resolveWGFamilyID(fd int, seq uint32) (uint16, error) {
	req := buildGenlGetFamilyMsg(seq, wgGenlName)
	sa := &syscall.SockaddrNetlink{Family: syscall.AF_NETLINK}
	if err := syscall.Sendto(fd, req, 0, sa); err != nil {
		return 0, err
	}
	buf := make([]byte, 8192)
	n, _, err := syscall.Recvfrom(fd, buf, 0)
	if err != nil {
		return 0, err
	}
	return parseGenlFamilyID(buf[:n])
}

func probeWGKernelSupport() bool {
	fd, err := openGenlSocket()
	if err != nil {
		return false
	}
	defer func() { _ = syscall.Close(fd) }()
	_, err = resolveWGFamilyID(fd, uint32(time.Now().UnixNano()))
	return err == nil
}

func configureWGDevice(iface string, privKey [32]byte, listenPort uint16, peers []wgPeerNetlinkSpec) error {
	fd, err := openGenlSocket()
	if err != nil {
		return fmt.Errorf("open genl socket: %w", err)
	}
	defer func() { _ = syscall.Close(fd) }()
	seq := uint32(time.Now().UnixNano())
	familyID, err := resolveWGFamilyID(fd, seq)
	if err != nil {
		return fmt.Errorf("resolve wireguard family: %w", err)
	}
	req, err := buildWGSetDeviceMsg(seq+1, familyID, iface, privKey, listenPort, peers)
	if err != nil {
		return err
	}
	sa := &syscall.SockaddrNetlink{Family: syscall.AF_NETLINK}
	if err := syscall.Sendto(fd, req, 0, sa); err != nil {
		return fmt.Errorf("send WG_CMD_SET_DEVICE: %w", err)
	}
	buf := make([]byte, 8192)
	n, _, err := syscall.Recvfrom(fd, buf, 0)
	if err != nil {
		return fmt.Errorf("recv WG_CMD_SET_DEVICE ack: %w", err)
	}
	if n < nlmsgHdrLen+4 {
		return fmt.Errorf("short WG_CMD_SET_DEVICE ack: %d", n)
	}
	msgType := binary.LittleEndian.Uint16(buf[4:6])
	if msgType == nlMsgTypeError {
		errno := int32(binary.LittleEndian.Uint32(buf[nlmsgHdrLen : nlmsgHdrLen+4]))
		if errno != 0 {
			return fmt.Errorf("kernel wireguard set error: %s (%d)", syscall.Errno(-errno).Error(), errno)
		}
	}
	return nil
}

func readWGDeviceStatus(iface string) (wgDeviceReply, error) {
	fd, err := openGenlSocket()
	if err != nil {
		return wgDeviceReply{}, err
	}
	defer func() { _ = syscall.Close(fd) }()
	seq := uint32(time.Now().UnixNano())
	familyID, err := resolveWGFamilyID(fd, seq)
	if err != nil {
		return wgDeviceReply{}, err
	}
	req := buildWGGetDeviceMsg(seq+1, familyID, iface)
	sa := &syscall.SockaddrNetlink{Family: syscall.AF_NETLINK}
	if err := syscall.Sendto(fd, req, 0, sa); err != nil {
		return wgDeviceReply{}, err
	}
	var stream []byte
	buf := make([]byte, 65536)
	for attempts := 0; attempts < 16; attempts++ {
		n, _, err := syscall.Recvfrom(fd, buf, 0)
		if err != nil {
			if len(stream) > 0 {
				break
			}
			return wgDeviceReply{}, err
		}
		chunk := buf[:n]
		stream = append(stream, chunk...)
		done := false
		off := 0
		for off+nlmsgHdrLen <= len(chunk) {
			ml := int(binary.LittleEndian.Uint32(chunk[off : off+4]))
			mt := binary.LittleEndian.Uint16(chunk[off+4 : off+6])
			if ml < nlmsgHdrLen || off+ml > len(chunk) {
				break
			}
			if mt == nlMsgTypeDone || mt == nlMsgTypeError {
				done = true
				break
			}
			off += nlaAlign(ml)
		}
		if done {
			break
		}
	}
	return parseWGDeviceReply(stream)
}
