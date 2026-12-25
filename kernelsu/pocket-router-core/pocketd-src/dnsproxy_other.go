//go:build !linux

package main

import "syscall"

func dnsSocketControl(_ string) func(network, address string, c syscall.RawConn) error {
	return nil
}
