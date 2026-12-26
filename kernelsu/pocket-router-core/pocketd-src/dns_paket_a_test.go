package main

import (
	"context"
	"encoding/binary"
	"encoding/json"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"reflect"
	"strings"
	"testing"
)

func extractDNSAnswerIP(resp []byte, qtype uint16) (net.IP, uint8, uint16) {
	if len(resp) < 12 {
		return nil, 255, 0
	}
	rcode := resp[3] & 0x0F
	ancount := binary.BigEndian.Uint16(resp[6:8])
	if ancount == 0 {
		return nil, rcode, 0
	}
	// Skip question
	off := 12
	for off < len(resp) && resp[off] != 0 {
		off += int(resp[off]) + 1
	}
	off += 5 // null + qtype + qclass
	if off+12 > len(resp) {
		return nil, rcode, ancount
	}
	rdlen := int(binary.BigEndian.Uint16(resp[off+10 : off+12]))
	off += 12
	if off+rdlen > len(resp) {
		return nil, rcode, ancount
	}
	if qtype == 1 && rdlen == 4 {
		return net.IP(append([]byte(nil), resp[off:off+4]...)), rcode, ancount
	}
	if qtype == 28 && rdlen == 16 {
		return net.IP(append([]byte(nil), resp[off:off+16]...)), rcode, ancount
	}
	return nil, rcode, ancount
}

func TestParseBlocklistReaderMultiFormat(t *testing.T) {
	raw := strings.Join([]string{
		"# comment line",
		"! Adblock comment",
		"[Adblock Plus 2.0]",
		"ads.plain.example",
		"*.wild.example # inline comment",
		"0.0.0.0 tracker.hosts.example",
		"127.0.0.1 localhost",
		"127.0.0.1 banner.hosts.example",
		"||metrics.adguard.example^",
		"||pixel.adguard.example^$important",
		"@@||allow.exception.example^",
		"example.com##.ad-banner",
		"||path.rule.example/ads.js^",
		"singlelabel",
		"ads.plain.example", // duplicate
	}, "\n")
	got := parseBlocklistReader(strings.NewReader(raw), 100)
	want := []string{
		"ads.plain.example",
		"banner.hosts.example",
		"metrics.adguard.example",
		"pixel.adguard.example",
		"tracker.hosts.example",
		"wild.example",
	}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("parsed mismatch:\ngot:  %v\nwant: %v", got, want)
	}
}

func TestValidateBlocklistURLSSRF(t *testing.T) {
	bad := []string{
		"http://example.com/list.txt",
		"https://user:pass@example.com/list.txt",
		"https://localhost/list.txt",
		"https://router.lan/list.txt",
		"https://127.0.0.1/list.txt",
		"https://192.168.1.1/list.txt",
		"https://10.0.0.5/list.txt",
		"https://100.64.0.1/list.txt",
		"https://169.254.169.254/latest/meta-data",
	}
	for _, u := range bad {
		if _, err := validateBlocklistURL(u); err == nil {
			t.Errorf("expected URL %q to be rejected", u)
		}
	}
	good := []string{
		"https://small.oisd.nl",
		"https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/light-onlydomains.txt",
		"https://1.1.1.1/list.txt",
	}
	for _, u := range good {
		if _, err := validateBlocklistURL(u); err != nil {
			t.Errorf("expected URL %q to be accepted, got: %v", u, err)
		}
	}
}

type roundTripFunc func(*http.Request) (*http.Response, error)

func (f roundTripFunc) RoundTrip(r *http.Request) (*http.Response, error) { return f(r) }

func TestRefreshAndLoadCachedBlocklists(t *testing.T) {
	base := t.TempDir()
	calls := 0
	client := &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			calls++
			if r.Header.Get("If-None-Match") == `"v1"` {
				return &http.Response{
					StatusCode: http.StatusNotModified,
					Header:     http.Header{},
					Body:       io.NopCloser(strings.NewReader("")),
				}, nil
			}
			h := http.Header{}
			h.Set("ETag", `"v1"`)
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     h,
				Body:       io.NopCloser(strings.NewReader("||blocked-ext.example^\n0.0.0.0 tracker-ext.example\n")),
			}, nil
		}),
	}
	sources := []DNSBlocklistSource{
		{ID: "testlist", Name: "Test List", URL: "https://example.org/list.txt", Enabled: true},
	}
	changed, statuses, errs := refreshBlocklists(context.Background(), base, client, sources, true)
	if len(errs) != 0 || !changed || len(statuses) != 1 || statuses[0].DomainCount != 2 {
		t.Fatalf("unexpected refresh result: changed=%v statuses=%+v errs=%v", changed, statuses, errs)
	}
	domains, _ := loadCachedBlocklists(base, sources)
	if domains["blocked-ext.example"] != "list:testlist" || domains["tracker-ext.example"] != "list:testlist" {
		t.Fatalf("unexpected cached domains: %v", domains)
	}

	// Force re-sync with ETag disabled vs non-force (no refresh because fresh).
	changed, _, errs = refreshBlocklists(context.Background(), base, client, sources, false)
	if len(errs) != 0 || changed || calls != 1 {
		t.Fatalf("expected no refresh while cache fresh: changed=%v calls=%d errs=%v", changed, calls, errs)
	}

	// Remove subscription -> cache file must be pruned.
	changed, _, errs = refreshBlocklists(context.Background(), base, client, nil, true)
	if !changed || len(errs) != 0 {
		t.Fatalf("expected prune change, got changed=%v errs=%v", changed, errs)
	}
	if _, err := os.Stat(filepath.Join(blocklistsDir(base), "testlist.txt")); !os.IsNotExist(err) {
		t.Fatalf("expected removed blocklist cache file to be deleted, err=%v", err)
	}
}

func TestAutoDhcpLanPrecedenceAndSanitization(t *testing.T) {
	cfg := DNSFilterConfig{
		Enabled:       true,
		AutoRouterLan: true,
		AutoDhcpLan:   true,
		LocalRecords: []LocalDNSRecord{
			{Domain: "macbook.lan", IPv4: "192.168.1.99"}, // manual wins over DHCP
		},
	}
	leases := []DHCPLeaseInfo{
		{MAC: "aa:bb:cc:dd:ee:01", IPv4: "192.168.1.20", Hostname: "Enes MacBook_Pro!"},
		{MAC: "aa:bb:cc:dd:ee:02", IPv4: "192.168.1.21", Hostname: "macbook"}, // overridden by manual
		{MAC: "aa:bb:cc:dd:ee:03", IPv4: "192.168.1.22", Hostname: "router"},  // reserved
	}
	snap := compileDNSSnapshotFull(cfg, "1.1.1.1", "192.168.1.1", nil, leases, nil, nil, nil)
	if got := snap.localMap["enes-macbook-pro.lan"]; got == nil || got.String() != "192.168.1.20" {
		t.Fatalf("expected enes-macbook-pro.lan -> 192.168.1.20, got %v", got)
	}
	if got := snap.localMap["macbook.lan"]; got == nil || got.String() != "192.168.1.99" {
		t.Fatalf("expected manual macbook.lan -> 192.168.1.99 to win, got %v", got)
	}
	if got := snap.localMap["router.lan"]; got == nil || got.String() != "192.168.1.1" {
		t.Fatalf("expected router.lan -> 192.168.1.1, got %v", got)
	}
	if snap.dhcpLanCount != 1 {
		t.Fatalf("expected dhcpLanCount=1 (only new non-colliding lease), got %d", snap.dhcpLanCount)
	}
}

func TestSafeSearchRewritesAndClientOverridesNoCachePoisoning(t *testing.T) {
	// Fake HTTPS DoH upstream returning 93.184.216.34 for any query.
	upstream := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		_, _, _, qEnd, err := parseDNSQuestion(body)
		if err != nil {
			w.WriteHeader(http.StatusBadRequest)
			return
		}
		w.Header().Set("Content-Type", "application/dns-message")
		_, _ = w.Write(buildDNSAResponse(body, qEnd, net.ParseIP("93.184.216.34"), 60))
	}))
	defer upstream.Close()

	p := newDNSProxy(t.TempDir())
	p.httpCli = upstream.Client()

	rawFilter := DNSFilterConfig{
		Enabled:       true,
		UpstreamMode:  "doh",
		UpstreamURL:   upstream.URL,
		Categories:    []string{"ads"},
		AutoRouterLan: true,
		SafeSearch: DNSSafeSearchConfig{
			Enabled:     true,
			Google:      true,
			YouTube:     true,
			Bing:        true,
			YouTubeMode: "moderate",
		},
		ClientPolicies: []DNSClientFilterPolicy{
			{MAC: "aa:aa:aa:aa:aa:02", BypassAdBlock: true, BypassSafeSearch: true},
			{MAC: "aa:aa:aa:aa:aa:03", ExtraCategories: []string{"social"}},
			{MAC: "aa:aa:aa:aa:aa:04", DisabledCategories: []string{"ads"}},
		},
	}
	cfg, err := normalizeDNSFilterConfig(rawFilter)
	if err != nil {
		t.Fatal(err)
	}
	ipToMAC := map[string]string{
		"192.168.1.10": "aa:aa:aa:aa:aa:01", // default
		"192.168.1.20": "aa:aa:aa:aa:aa:02", // bypass
		"192.168.1.30": "aa:aa:aa:aa:aa:03", // kids (+social)
		"192.168.1.40": "aa:aa:aa:aa:aa:04", // ads disabled
	}
	p.snap = compileDNSSnapshotFull(cfg, "1.1.1.1", "192.168.1.1", ipToMAC, nil, nil, map[string]string{"ext-ad.example": "list:test"}, nil)

	// 1. Bypass client queries ad domain FIRST -> gets upstream IP and populates shared cache.
	qAd := buildTestDNSQuery(1, "doubleclick.net", 1)
	ip, _, _ := extractDNSAnswerIP(p.handleQuery(qAd, "192.168.1.20"), 1)
	if ip == nil || ip.String() != "93.184.216.34" {
		t.Fatalf("bypass client expected upstream 93.184.216.34, got %v", ip)
	}
	// 2. Default client queries same ad domain -> MUST still be blocked (no cache poisoning!).
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(qAd, "192.168.1.10"), 1)
	if ip == nil || ip.String() != "0.0.0.0" {
		t.Fatalf("default client expected blocked 0.0.0.0, got %v", ip)
	}
	// 3. Client with ads category disabled -> allowed (upstream/cache).
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(qAd, "192.168.1.40"), 1)
	if ip == nil || ip.String() != "93.184.216.34" {
		t.Fatalf("ads-disabled client expected 93.184.216.34, got %v", ip)
	}
	// 4. Kids client blocks social category while default client allows it.
	qSocial := buildTestDNSQuery(2, "tiktok.com", 1)
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(qSocial, "192.168.1.30"), 1)
	if ip == nil || ip.String() != "0.0.0.0" {
		t.Fatalf("kids client expected tiktok.com blocked, got %v", ip)
	}
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(qSocial, "192.168.1.10"), 1)
	if ip == nil || ip.String() != "93.184.216.34" {
		t.Fatalf("default client expected tiktok.com allowed, got %v", ip)
	}
	// 5. External blocklist blocks ext-ad.example for default client.
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(buildTestDNSQuery(3, "sub.ext-ad.example", 1), "192.168.1.10"), 1)
	if ip == nil || ip.String() != "0.0.0.0" {
		t.Fatalf("expected external blocklist subdomain blocked, got %v", ip)
	}
	// 6. SafeSearch Google A/AAAA/HTTPS and YouTube moderate.
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(buildTestDNSQuery(4, "www.google.com", 1), "192.168.1.10"), 1)
	if ip == nil || ip.String() != "216.239.38.120" {
		t.Fatalf("expected Google SafeSearch IPv4, got %v", ip)
	}
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(buildTestDNSQuery(5, "www.google.com", 28), "192.168.1.10"), 28)
	if ip == nil || ip.String() != "2001:4860:4802:32::78" {
		t.Fatalf("expected Google SafeSearch IPv6, got %v", ip)
	}
	_, rcode, ancount := extractDNSAnswerIP(p.handleQuery(buildTestDNSQuery(6, "www.google.com", 65), "192.168.1.10"), 65)
	if rcode != 0 || ancount != 0 {
		t.Fatalf("expected empty NOERROR for SafeSearch HTTPS query, got rcode=%d ancount=%d", rcode, ancount)
	}
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(buildTestDNSQuery(7, "www.youtube.com", 1), "192.168.1.10"), 1)
	if ip == nil || ip.String() != "216.239.38.119" {
		t.Fatalf("expected YouTube moderate SafeSearch IPv4, got %v", ip)
	}
	// 7. Bing SafeSearch returns IPv4 and empty NOERROR for AAAA.
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(buildTestDNSQuery(8, "www.bing.com", 1), "192.168.1.10"), 1)
	if ip == nil || ip.String() != "204.79.197.220" {
		t.Fatalf("expected Bing SafeSearch IPv4, got %v", ip)
	}
	_, rcode, ancount = extractDNSAnswerIP(p.handleQuery(buildTestDNSQuery(9, "www.bing.com", 28), "192.168.1.10"), 28)
	if rcode != 0 || ancount != 0 {
		t.Fatalf("expected empty NOERROR for Bing SafeSearch AAAA, got rcode=%d ancount=%d", rcode, ancount)
	}
	// 8. Bypass SafeSearch client gets upstream Google IP.
	ip, _, _ = extractDNSAnswerIP(p.handleQuery(buildTestDNSQuery(10, "www.google.com", 1), "192.168.1.20"), 1)
	if ip == nil || ip.String() != "93.184.216.34" {
		t.Fatalf("expected SafeSearch-bypassed client to get upstream IP, got %v", ip)
	}
	if p.SnapshotQueries().RewrittenQueries == 0 {
		t.Fatal("expected RewrittenQueries counter > 0")
	}
}

func TestEffectiveDNSFilterPoliciesDeviceOverridesGroup(t *testing.T) {
	groups := []DeviceGroup{
		{
			ID:              "kids",
			Name:            "Kids",
			Members:         []string{"aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:02"},
			ForceSafeSearch: true,
			ExtraCategories: []string{"adult", "social"},
		},
	}
	filter := DNSFilterConfig{
		ClientPolicies: []DNSClientFilterPolicy{
			{MAC: "aa:bb:cc:dd:ee:01", BypassAdBlock: true},
		},
	}
	merged := effectiveDNSFilterPolicies(filter, groups)
	if !merged["aa:bb:cc:dd:ee:01"].BypassAdBlock || merged["aa:bb:cc:dd:ee:01"].ForceSafeSearch {
		t.Fatalf("expected explicit device policy to override group, got %+v", merged["aa:bb:cc:dd:ee:01"])
	}
	if !merged["aa:bb:cc:dd:ee:02"].ForceSafeSearch || len(merged["aa:bb:cc:dd:ee:02"].ExtraCategories) != 2 {
		t.Fatalf("expected group policy inherited by member 02, got %+v", merged["aa:bb:cc:dd:ee:02"])
	}
}

func TestDNSFilterBackwardCompatibleJSON(t *testing.T) {
	oldJSON := `{"enabled":true,"upstreamMode":"udp","categories":["ads"],"autoRouterLan":true}`
	var parsed DNSFilterConfig
	if err := json.Unmarshal([]byte(oldJSON), &parsed); err != nil {
		t.Fatal(err)
	}
	norm, err := normalizeDNSFilterConfig(parsed)
	if err != nil {
		t.Fatal(err)
	}
	if !norm.Enabled || !norm.AutoRouterLan || norm.AutoDhcpLan || norm.SafeSearch.Enabled || len(norm.Blocklists) != 0 {
		t.Fatalf("unexpected backward-compat normalized config: %+v", norm)
	}
}
