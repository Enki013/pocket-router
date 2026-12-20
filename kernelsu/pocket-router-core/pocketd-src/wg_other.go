//go:build !linux

package main

import "fmt"

func probeWGKernelSupport() bool {
	return false
}

func configureWGDevice(iface string, privKey [32]byte, listenPort uint16, peers []wgPeerNetlinkSpec) error {
	return fmt.Errorf("kernel wireguard is only supported on Linux")
}

func readWGDeviceStatus(iface string) (wgDeviceReply, error) {
	return wgDeviceReply{}, fmt.Errorf("kernel wireguard is only supported on Linux")
}
