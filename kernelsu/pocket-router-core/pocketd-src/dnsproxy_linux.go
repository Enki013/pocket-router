//go:build linux

package main

import "syscall"

// dnsSocketControl binds dnsproxy's LAN-facing sockets to the hotspot interface
// so replies from uid 0 match Android's per-interface policy rule
// (`ip rule 11000: iif lo oif <iface> uidrange 0-0 lookup <iface>`) before VPN
// rules (e.g. tun0 at pref 13000). Without this, replies are routed through tun0
// and conntrack cannot reverse the REDIRECT back to port 53 / original DNS IP.
func dnsSocketControl(iface string) func(network, address string, c syscall.RawConn) error {
	if iface == "" || !ifacePattern.MatchString(iface) {
		return nil
	}
	return func(_, _ string, c syscall.RawConn) error {
		var bindErr error
		if err := c.Control(func(fd uintptr) {
			bindErr = syscall.BindToDevice(int(fd), iface)
		}); err != nil {
			return err
		}
		return bindErr
	}
}
