//go:build !linux

package main

import (
	"fmt"
	"net"
)

func killConntrackEntry(_ uint8, _, _ net.IP, _, _ uint16) error {
	return fmt.Errorf("ctnetlink only supported on linux")
}
