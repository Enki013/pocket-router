package main

import (
	"encoding/binary"
	"net"
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestParseConntrackProcFiltersAndSorts(t *testing.T) {
	raw := stringsJoin(
		"ipv4     2 tcp      6 56 SYN_SENT src=10.205.64.149 dst=57.144.226.196 sport=40934 dport=443 [UNREPLIED] src=57.144.226.196 dst=10.205.64.149 sport=443 dport=40934 mark=262252 use=2",
		"ipv4     2 tcp      6 431996 ESTABLISHED src=10.65.176.121 dst=151.101.129.140 sport=50312 dport=443 packets=12 bytes=1800 src=151.101.129.140 dst=10.205.64.149 sport=443 dport=50312 packets=40 bytes=55000 [ASSURED] mark=0 use=2",
		"ipv4     2 udp      17 56 src=10.65.176.121 dst=172.224.38.5 sport=65399 dport=443 packets=5 bytes=600 src=172.224.38.5 dst=10.205.64.149 sport=443 dport=65399 packets=9 bytes=9000 [ASSURED] mark=0 use=2",
		"ipv4     2 tcp      6 120 ESTABLISHED src=10.65.176.236 dst=129.226.205.136 sport=60780 dport=5223 src=129.226.205.136 dst=10.205.64.149 sport=5223 dport=60780 [ASSURED] mark=0 use=2",
		"ipv6     10 tcp     6 100 ESTABLISHED src=fe80::1 dst=2001:4860:4860::8888 sport=1234 dport=443",
	)
	_, hotspotNet, _ := net.ParseCIDR("10.65.176.0/24")
	ipToMAC := map[string]string{
		"10.65.176.121": "e6:37:3f:3f:5b:83",
		"10.65.176.236": "02:a5:9e:c1:4d:99",
	}

	entries, total := parseConntrackProc(raw, hotspotNet, ipToMAC, "", "")
	if total != 3 || len(entries) != 3 {
		t.Fatalf("expected 3 hotspot IPv4 entries, got total=%d len=%d entries=%+v", total, len(entries), entries)
	}
	// ESTABLISHED with highest byte count should come first.
	first := entries[0]
	if first.DstIP != "151.101.129.140" || first.TxBytes != 1800 || first.RxBytes != 55000 || first.ClientMAC != "e6:37:3f:3f:5b:83" {
		t.Fatalf("unexpected first entry: %+v", first)
	}
	if entries[1].DstIP != "129.226.205.136" || entries[1].State != "ESTABLISHED" {
		t.Fatalf("expected second ESTABLISHED entry, got %+v", entries[1])
	}
	if entries[2].Protocol != "udp" || !entries[2].Assured || entries[2].State != "ASSURED" || entries[2].RxBytes != 9000 {
		t.Fatalf("unexpected UDP entry: %+v", entries[2])
	}

	filtered, fTotal := parseConntrackProc(raw, hotspotNet, ipToMAC, "e6:37:3f:3f:5b:83", "")
	if fTotal != 2 || len(filtered) != 2 {
		t.Fatalf("expected 2 MAC-filtered entries, got %+v", filtered)
	}
}

func TestBuildConntrackDeleteMsgLayout(t *testing.T) {
	msg, err := buildConntrackDeleteMsg(protoTCP, net.ParseIP("10.65.176.121"), net.ParseIP("1.1.1.1"), 50312, 443)
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(msg)%4 != 0 {
		t.Fatalf("message length %d must be 4-byte aligned", len(msg))
	}
	if got := binary.LittleEndian.Uint32(msg[0:4]); int(got) != len(msg) {
		t.Fatalf("nlmsg_len = %d, want %d", got, len(msg))
	}
	if got := binary.LittleEndian.Uint16(msg[4:6]); got != 0x0102 {
		t.Fatalf("nlmsg_type = 0x%x, want 0x0102", got)
	}
	if got := binary.LittleEndian.Uint16(msg[6:8]); got != (nlmsgFlagRequest | nlmsgFlagAck) {
		t.Fatalf("nlmsg_flags = 0x%x, want 0x%x", got, nlmsgFlagRequest|nlmsgFlagAck)
	}
	if msg[nlmsgHeaderLen] != afInet {
		t.Fatalf("nfgen_family = %d, want %d", msg[nlmsgHeaderLen], afInet)
	}
}

func TestAPIHandlerAuthEnforcement(t *testing.T) {
	handler := newAPIHandler(newEngine(t.TempDir(), t.TempDir()), "0123456789abcdef0123456789abcdef")

	reqHealth := httptest.NewRequest(http.MethodGet, "/api/health", nil)
	recHealth := httptest.NewRecorder()
	handler.ServeHTTP(recHealth, reqHealth)
	if recHealth.Code != http.StatusOK {
		t.Fatalf("/api/health status = %d, want 200", recHealth.Code)
	}

	reqUnauth := httptest.NewRequest(http.MethodGet, "/api/conntrack", nil)
	recUnauth := httptest.NewRecorder()
	handler.ServeHTTP(recUnauth, reqUnauth)
	if recUnauth.Code != http.StatusUnauthorized {
		t.Fatalf("/api/conntrack unauth status = %d, want 401", recUnauth.Code)
	}

	reqKillUnauth := httptest.NewRequest(http.MethodPost, "/api/conntrack/kill", nil)
	recKillUnauth := httptest.NewRecorder()
	handler.ServeHTTP(recKillUnauth, reqKillUnauth)
	if recKillUnauth.Code != http.StatusUnauthorized {
		t.Fatalf("/api/conntrack/kill unauth status = %d, want 401", recKillUnauth.Code)
	}
}

func stringsJoin(lines ...string) string {
	out := ""
	for i, l := range lines {
		if i > 0 {
			out += "\n"
		}
		out += l
	}
	return out
}
