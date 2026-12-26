//go:build !linux

package main

import (
	"fmt"
	"net"
)

type udpDHCPPacketConn struct {
	conn *net.UDPConn
}

func openDHCPPacketConn(_ string) (dhcpPacketConn, error) {
	conn, err := net.ListenUDP("udp4", &net.UDPAddr{Port: localDHCPPort})
	if err != nil {
		return nil, err
	}
	return &udpDHCPPacketConn{conn: conn}, nil
}

func (c *udpDHCPPacketConn) ReadDHCP(buf []byte) ([]byte, *net.UDPAddr, error) {
	n, raddr, err := c.conn.ReadFromUDP(buf)
	if err != nil {
		return nil, nil, err
	}
	if raddr != nil && raddr.IP.IsLoopback() {
		return buf[:n], raddr, nil
	}
	return buf[:n], nil, nil
}

func (c *udpDHCPPacketConn) WriteLoopback(reply []byte, addr *net.UDPAddr) error {
	_, err := c.conn.WriteToUDP(reply, addr)
	return err
}

func (c *udpDHCPPacketConn) Close() error {
	return c.conn.Close()
}

func sendRawDHCPReply(_ string, _, _ net.IP, _ net.HardwareAddr, _ bool, _ []byte) error {
	return fmt.Errorf("raw DHCP replies are only supported on Linux")
}
