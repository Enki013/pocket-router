//go:build !linux

package main

import (
	"fmt"
	"net"
)

func sendRawDHCPReply(_ string, _, _ net.IP, _ net.HardwareAddr, _ bool, _ []byte) error {
	return fmt.Errorf("raw DHCP replies are only supported on Linux")
}
