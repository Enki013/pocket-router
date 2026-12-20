package main

import (
	"encoding/binary"
	"net"
	"testing"
	"time"
)

func buildTestDHCPRequest(macStr string, msgType byte, reqIP net.IP, flags uint16) []byte {
	hw, _ := net.ParseMAC(macStr)
	buf := make([]byte, 240, 280)
	buf[0] = 1
	buf[1] = 1
	buf[2] = 6
	copy(buf[4:8], []byte{0x12, 0x34, 0x56, 0x78})
	binary.BigEndian.PutUint16(buf[10:12], flags)
	copy(buf[28:34], hw)
	copy(buf[236:240], dhcpMagicCookie[:])
	buf = append(buf, dhcpOptMsgType, 1, msgType)
	if reqIP != nil {
		buf = append(buf, dhcpOptRequestedIP, 4)
		buf = append(buf, reqIP.To4()...)
	}
	buf = append(buf, dhcpOptEnd)
	return buf
}

func extractDHCPMsgType(reply []byte) (byte, net.IP) {
	yiaddr := net.IPv4(reply[16], reply[17], reply[18], reply[19]).To4()
	idx := 240
	for idx < len(reply) {
		code := reply[idx]
		idx++
		if code == 0 {
			continue
		}
		if code == dhcpOptEnd || idx >= len(reply) {
			break
		}
		l := int(reply[idx])
		idx++
		if idx+l > len(reply) {
			break
		}
		if code == dhcpOptMsgType && l == 1 {
			return reply[idx], yiaddr
		}
		idx += l
	}
	return 0, yiaddr
}

func TestNormalizeDHCPConfig(t *testing.T) {
	cfg, err := normalizeDHCPConfig(DHCPConfig{
		Enabled:      true,
		Mode:         "full",
		CustomSubnet: "192.168.50.1/24",
		PoolStart:    "192.168.50.100",
		PoolEnd:      "192.168.50.200",
		LeaseSeconds: 60, // clamped to 300
		DNSServer:    "1.1.1.1",
		Reservations: []DHCPReservation{
			{MAC: "AA:BB:CC:DD:EE:01", IPv4: "192.168.50.10", Hostname: "nas box!"},
		},
	})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if cfg.LeaseSeconds != minDHCPLeaseSec {
		t.Fatalf("expected lease clamped to %d, got %d", minDHCPLeaseSec, cfg.LeaseSeconds)
	}
	if cfg.Reservations[0].MAC != "aa:bb:cc:dd:ee:01" || cfg.Reservations[0].Hostname != "nas-box" {
		t.Fatalf("unexpected normalized reservation: %#v", cfg.Reservations[0])
	}
	if _, err := normalizeDHCPConfig(DHCPConfig{CustomSubnet: "192.168.50.0/24"}); err == nil {
		t.Fatalf("expected error for network address as customSubnet")
	}
	if _, err := normalizeDHCPConfig(DHCPConfig{PoolStart: "10.0.0.50", PoolEnd: "10.0.0.10"}); err == nil {
		t.Fatalf("expected error for inverted pool range")
	}
	if _, err := normalizeDHCPConfig(DHCPConfig{Reservations: []DHCPReservation{
		{MAC: "aa:bb:cc:dd:ee:01", IPv4: "10.0.0.10"},
		{MAC: "aa:bb:cc:dd:ee:02", IPv4: "10.0.0.10"},
	}}); err == nil {
		t.Fatalf("expected error for duplicate reservation IP")
	}
}

func TestDHCPServerReservationsAndFullPool(t *testing.T) {
	srv := newDHCPServer(t.TempDir())
	srv.nowFn = func() time.Time { return time.Unix(1700000000, 0) }
	_, subnet, _ := net.ParseCIDR("10.65.176.0/24")
	gw := net.ParseIP("10.65.176.16").To4()

	// 1) Reservations-only mode
	srv.configureStateLocked(DHCPConfig{
		Enabled:      true,
		Mode:         "reservations",
		LeaseSeconds: 3600,
		DNSServer:    "1.1.1.1",
		Reservations: []DHCPReservation{
			{MAC: "02:00:00:00:00:77", IPv4: "10.65.176.222", Hostname: "testbox"},
		},
	}, "ap0", gw, subnet)

	// Unreserved MAC ignored in reservations mode
	if _, _, _, _, ok := srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:88", dhcpMsgDiscover, nil, 0)); ok {
		t.Fatalf("unreserved MAC should be ignored in reservations mode")
	}

	// Reserved MAC DISCOVER -> OFFER 10.65.176.222
	reply, _, _, _, ok := srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:77", dhcpMsgDiscover, nil, 0x8000))
	if !ok {
		t.Fatalf("expected OFFER for reserved MAC")
	}
	mt, yi := extractDHCPMsgType(reply)
	if mt != dhcpMsgOffer || yi.String() != "10.65.176.222" {
		t.Fatalf("expected OFFER 10.65.176.222, got type=%d ip=%s", mt, yi)
	}

	// Reserved MAC requesting wrong IP -> NAK
	reply, _, _, _, ok = srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:77", dhcpMsgRequest, net.ParseIP("10.65.176.50"), 0))
	if !ok {
		t.Fatalf("expected NAK for wrong requested IP")
	}
	mt, _ = extractDHCPMsgType(reply)
	if mt != dhcpMsgNak {
		t.Fatalf("expected DHCPNAK, got %d", mt)
	}

	// Reserved MAC requesting right IP -> ACK
	reply, _, _, _, ok = srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:77", dhcpMsgRequest, net.ParseIP("10.65.176.222"), 0))
	if !ok {
		t.Fatalf("expected ACK")
	}
	mt, yi = extractDHCPMsgType(reply)
	if mt != dhcpMsgAck || yi.String() != "10.65.176.222" {
		t.Fatalf("expected ACK 10.65.176.222, got type=%d ip=%s", mt, yi)
	}

	// 2) Full mode dynamic pool skips reserved IP
	srv.configureStateLocked(DHCPConfig{
		Enabled:      true,
		Mode:         "full",
		PoolStart:    "10.65.176.222",
		PoolEnd:      "10.65.176.224",
		LeaseSeconds: 3600,
		Reservations: []DHCPReservation{
			{MAC: "02:00:00:00:00:77", IPv4: "10.65.176.222"},
		},
	}, "ap0", gw, subnet)

	reply, _, _, _, ok = srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:91", dhcpMsgDiscover, nil, 0))
	if !ok {
		t.Fatalf("expected dynamic OFFER")
	}
	mt, yi = extractDHCPMsgType(reply)
	if mt != dhcpMsgOffer || yi.String() != "10.65.176.223" {
		t.Fatalf("expected dynamic IP to skip reserved .222 and offer .223, got type=%d ip=%s", mt, yi)
	}
	_, _, _, _, ok = srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:91", dhcpMsgRequest, yi, 0))
	if !ok {
		t.Fatalf("expected dynamic ACK")
	}
	if len(srv.ActiveLeases()) != 2 {
		t.Fatalf("expected 2 active leases, got %d", len(srv.ActiveLeases()))
	}
	// Release dynamic lease
	srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:91", dhcpMsgRelease, yi, 0))
	if len(srv.ActiveLeases()) != 1 {
		t.Fatalf("expected 1 lease after release, got %d", len(srv.ActiveLeases()))
	}
}
