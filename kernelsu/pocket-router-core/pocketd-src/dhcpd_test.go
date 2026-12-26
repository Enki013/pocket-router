package main

import (
	"bytes"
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

func extractDHCPOption(reply []byte, target byte) ([]byte, bool) {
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
		if code == target {
			return reply[idx : idx+l], true
		}
		idx += l
	}
	return nil, false
}

func TestDHCPReplyRFC1542PaddingT1T2NAKAndForeignServerID(t *testing.T) {
	srv := newDHCPServer(t.TempDir())
	srv.nowFn = func() time.Time { return time.Unix(1700000000, 0) }
	_, subnet, _ := net.ParseCIDR("192.168.50.0/24")
	gw := net.ParseIP("192.168.50.1").To4()
	srv.configureStateLocked(DHCPConfig{
		Enabled:      true,
		Mode:         "full",
		LeaseSeconds: 3600,
	}, "ap0", gw, subnet)

	// OFFER >= 300 bytes with T1/T2
	offer, _, _, _, ok := srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:42", dhcpMsgDiscover, nil, 0))
	if !ok {
		t.Fatal("expected OFFER")
	}
	if len(offer) < minBOOTPMessageLen {
		t.Fatalf("expected OFFER >= %d bytes, got %d", minBOOTPMessageLen, len(offer))
	}
	t1, ok1 := extractDHCPOption(offer, dhcpOptRenewalTime)
	t2, ok2 := extractDHCPOption(offer, dhcpOptRebindingTime)
	if !ok1 || len(t1) != 4 || binary.BigEndian.Uint32(t1) != 1800 {
		t.Fatalf("expected T1=1800, got %v (ok=%v)", t1, ok1)
	}
	if !ok2 || len(t2) != 4 || binary.BigEndian.Uint32(t2) != 3150 {
		t.Fatalf("expected T2=3150, got %v (ok=%v)", t2, ok2)
	}

	// ACK >= 300 bytes with T1/T2
	ack, _, _, _, ok := srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:42", dhcpMsgRequest, net.ParseIP("192.168.50.20"), 0))
	if !ok {
		t.Fatal("expected ACK")
	}
	if len(ack) < minBOOTPMessageLen {
		t.Fatalf("expected ACK >= %d bytes, got %d", minBOOTPMessageLen, len(ack))
	}
	if _, ok := extractDHCPOption(ack, dhcpOptRenewalTime); !ok {
		t.Fatal("expected T1 in ACK")
	}
	if _, ok := extractDHCPOption(ack, dhcpOptRebindingTime); !ok {
		t.Fatal("expected T2 in ACK")
	}

	// NAK >= 300 bytes with siaddr == 0.0.0.0
	nak, _, _, _, ok := srv.handlePacket(buildTestDHCPRequest("02:00:00:00:00:42", dhcpMsgRequest, net.ParseIP("10.224.122.198"), 0))
	if !ok {
		t.Fatal("expected NAK for foreign subnet IP")
	}
	if len(nak) < minBOOTPMessageLen {
		t.Fatalf("expected NAK >= %d bytes, got %d", minBOOTPMessageLen, len(nak))
	}
	if !bytes.Equal(nak[20:24], []byte{0, 0, 0, 0}) {
		t.Fatalf("expected NAK siaddr=0.0.0.0, got %v", net.IP(nak[20:24]))
	}

	// REQUEST with foreign serverID must be ignored
	req := buildTestDHCPRequest("02:00:00:00:00:42", dhcpMsgRequest, net.ParseIP("192.168.50.20"), 0)
	req = append(req[:len(req)-1], dhcpOptServerID, 4, 10, 224, 122, 154, dhcpOptEnd)
	if _, _, _, _, ok := srv.handlePacket(req); ok {
		t.Fatal("expected REQUEST with foreign serverID to be ignored")
	}
}

func TestExtractDHCPPayloadFromIPv4AndUDPChecksum(t *testing.T) {
	dhcp := buildTestDHCPRequest("02:00:00:00:00:42", dhcpMsgDiscover, nil, 0)
	buildIPv4UDP := func(proto byte, frag uint16, dport uint16, payload []byte) []byte {
		udpLen := 8 + len(payload)
		pkt := make([]byte, 20+udpLen)
		pkt[0] = 0x45
		binary.BigEndian.PutUint16(pkt[2:4], uint16(len(pkt)))
		binary.BigEndian.PutUint16(pkt[6:8], frag)
		pkt[8] = 64
		pkt[9] = proto
		copy(pkt[12:16], []byte{0, 0, 0, 0})
		copy(pkt[16:20], []byte{255, 255, 255, 255})
		binary.BigEndian.PutUint16(pkt[20:22], 68)
		binary.BigEndian.PutUint16(pkt[22:24], dport)
		binary.BigEndian.PutUint16(pkt[24:26], uint16(udpLen))
		copy(pkt[28:], payload)
		return pkt
	}

	// Valid broadcast DHCPDISCOVER
	valid := buildIPv4UDP(17, 0, 67, dhcp)
	got, ok := extractDHCPPayloadFromIPv4(valid)
	if !ok || !bytes.Equal(got, dhcp) {
		t.Fatalf("expected valid DHCP payload extracted, ok=%v len=%d", ok, len(got))
	}

	// Fragmented packet rejected
	if _, ok := extractDHCPPayloadFromIPv4(buildIPv4UDP(17, 1, 67, dhcp)); ok {
		t.Fatal("fragmented IPv4 packet must be rejected")
	}
	// Wrong dst port rejected
	if _, ok := extractDHCPPayloadFromIPv4(buildIPv4UDP(17, 0, 68, dhcp)); ok {
		t.Fatal("non-67 dst port must be rejected")
	}
	// Non-UDP rejected
	if _, ok := extractDHCPPayloadFromIPv4(buildIPv4UDP(6, 0, 67, dhcp)); ok {
		t.Fatal("non-UDP packet must be rejected")
	}
	// Truncated packet rejected
	if _, ok := extractDHCPPayloadFromIPv4(valid[:24]); ok {
		t.Fatal("truncated packet must be rejected")
	}

	// Verify RFC 768 UDP checksum computes cleanly and validates to 0xFFFF.
	src := net.IPv4(192, 168, 50, 1).To4()
	dst := net.IPv4(255, 255, 255, 255).To4()
	udp := make([]byte, 8+len(dhcp))
	binary.BigEndian.PutUint16(udp[0:2], 67)
	binary.BigEndian.PutUint16(udp[2:4], 68)
	binary.BigEndian.PutUint16(udp[4:6], uint16(len(udp)))
	copy(udp[8:], dhcp)
	csum := udpIPv4Checksum(src, dst, udp)
	if csum == 0 {
		t.Fatal("expected non-zero RFC 768 UDP checksum")
	}
	binary.BigEndian.PutUint16(udp[6:8], csum)
	var verify uint32
	verify += uint32(binary.BigEndian.Uint16(src[0:2]))
	verify += uint32(binary.BigEndian.Uint16(src[2:4]))
	verify += uint32(binary.BigEndian.Uint16(dst[0:2]))
	verify += uint32(binary.BigEndian.Uint16(dst[2:4]))
	verify += 17 + uint32(len(udp))
	for i := 0; i < len(udp); i += 2 {
		if i+1 < len(udp) {
			verify += uint32(binary.BigEndian.Uint16(udp[i : i+2]))
		} else {
			verify += uint32(udp[i]) << 8
		}
	}
	for (verify >> 16) > 0 {
		verify = (verify & 0xFFFF) + (verify >> 16)
	}
	if uint16(verify) != 0xFFFF {
		t.Fatalf("expected UDP pseudo-header verification sum 0xFFFF, got 0x%04x", uint16(verify))
	}
}
