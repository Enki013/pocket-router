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
	"time"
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
		"||conditional.example^$third-party",
		"||scoped.example^$domain=site.test",
		"||disabled.example^$badfilter",
		"@@||allow.exception.example^",
		"example.com##.ad-banner",
		"||path.rule.example/ads.js^",
		"singlelabel",
		"ads.plain.example", // duplicate
	}, "\n")
	got, err := parseBlocklistReader(strings.NewReader(raw), 100)
	if err != nil {
		t.Fatalf("unexpected parse error: %v", err)
	}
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

func TestParseBlocklistReaderScannerError(t *testing.T) {
	raw := "valid.example\n" + strings.Repeat("a", 300*1024) + "\n"
	if _, err := parseBlocklistReader(strings.NewReader(raw), 100); err == nil {
		t.Fatal("expected scanner error on oversized line")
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
		"https://198.18.0.1/list.txt",
		"https://198.19.255.254/list.txt",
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
	changed, statuses, errs := refreshBlocklists(context.Background(), base, client, sources, true, nil, nil)
	if len(errs) != 0 || !changed || len(statuses) != 1 || statuses[0].DomainCount != 2 {
		t.Fatalf("unexpected refresh result: changed=%v statuses=%+v errs=%v", changed, statuses, errs)
	}
	domains, _ := loadCachedBlocklists(base, sources)
	if domains["blocked-ext.example"] != "list:testlist" || domains["tracker-ext.example"] != "list:testlist" {
		t.Fatalf("unexpected cached domains: %v", domains)
	}

	// Force re-sync with ETag disabled vs non-force (no refresh because fresh).
	changed, _, errs = refreshBlocklists(context.Background(), base, client, sources, false, nil, nil)
	if len(errs) != 0 || changed || calls != 1 {
		t.Fatalf("expected no refresh while cache fresh: changed=%v calls=%d errs=%v", changed, calls, errs)
	}

	// Remove subscription -> cache file must be pruned.
	oldMeta := readBlocklistMeta(base)["testlist"]
	changed, _, errs = refreshBlocklists(context.Background(), base, client, nil, true, nil, nil)
	if !changed || len(errs) != 0 {
		t.Fatalf("expected prune change, got changed=%v errs=%v", changed, errs)
	}
	if _, err := os.Stat(filepath.Join(blocklistsDir(base), metaCacheFilename("testlist", oldMeta))); !os.IsNotExist(err) {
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
			Members:         []string{"aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:02", "aa:bb:cc:dd:ee:03", "aa:bb:cc:dd:ee:04"},
			ForceSafeSearch: true,
			ExtraCategories: []string{"adult", "social"},
		},
	}
	filter := DNSFilterConfig{
		ClientPolicies: []DNSClientFilterPolicy{
			{MAC: "aa:bb:cc:dd:ee:01", BypassAdBlock: true},
			{MAC: "aa:bb:cc:dd:ee:03", DisabledCategories: []string{"social"}, ExtraCategories: []string{"gambling"}},
			{MAC: "aa:bb:cc:dd:ee:04", BypassSafeSearch: true},
		},
	}
	merged := effectiveDNSFilterPolicies(filter, groups)
	if !merged["aa:bb:cc:dd:ee:01"].BypassAdBlock || !merged["aa:bb:cc:dd:ee:01"].ForceSafeSearch {
		t.Fatalf("expected AdBlock-only device policy to preserve group ForceSafeSearch, got %+v", merged["aa:bb:cc:dd:ee:01"])
	}
	if !reflect.DeepEqual(merged["aa:bb:cc:dd:ee:01"].ExtraCategories, []string{"adult", "social"}) {
		t.Fatalf("expected AdBlock-only device policy to preserve group ExtraCategories, got %+v", merged["aa:bb:cc:dd:ee:01"].ExtraCategories)
	}
	if !merged["aa:bb:cc:dd:ee:02"].ForceSafeSearch || len(merged["aa:bb:cc:dd:ee:02"].ExtraCategories) != 2 {
		t.Fatalf("expected group policy inherited by member 02, got %+v", merged["aa:bb:cc:dd:ee:02"])
	}
	if !merged["aa:bb:cc:dd:ee:03"].ForceSafeSearch || !reflect.DeepEqual(merged["aa:bb:cc:dd:ee:03"].ExtraCategories, []string{"adult", "gambling"}) || !reflect.DeepEqual(merged["aa:bb:cc:dd:ee:03"].DisabledCategories, []string{"social"}) {
		t.Fatalf("expected merged categories for member 03, got %+v", merged["aa:bb:cc:dd:ee:03"])
	}
	if !merged["aa:bb:cc:dd:ee:04"].ForceSafeSearch || merged["aa:bb:cc:dd:ee:04"].BypassSafeSearch {
		t.Fatalf("expected group ForceSafeSearch to hold even against unvalidated BypassSafeSearch, got %+v", merged["aa:bb:cc:dd:ee:04"])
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

func TestRefreshPreservesCachedURLOnFailure(t *testing.T) {
	base := t.TempDir()
	client := &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			if r.URL.Host == "old.example" {
				h := http.Header{}
				h.Set("ETag", `"old-v1"`)
				return &http.Response{
					StatusCode: http.StatusOK,
					Header:     h,
					Body:       io.NopCloser(strings.NewReader("old-rule.example\n")),
				}, nil
			}
			return &http.Response{
				StatusCode: http.StatusInternalServerError,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("")),
			}, nil
		}),
	}
	oldSrc := []DNSBlocklistSource{{ID: "custom", Name: "Custom", URL: "https://old.example/list.txt", Enabled: true}}
	if _, _, errs := refreshBlocklists(context.Background(), base, client, oldSrc, true, nil, nil); len(errs) != 0 {
		t.Fatalf("expected initial success, got %v", errs)
	}
	newSrc := []DNSBlocklistSource{{ID: "custom", Name: "Custom", URL: "https://new.example/list.txt", Enabled: true}}
	_, statuses, errs := refreshBlocklists(context.Background(), base, client, newSrc, false, nil, nil)
	if len(errs) == 0 {
		t.Fatal("expected replacement download failure")
	}
	meta := readBlocklistMeta(base)["custom"]
	if meta.URL != "https://old.example/list.txt" || meta.ETag != `"old-v1"` {
		t.Fatalf("expected old cache provenance preserved, got %+v", meta)
	}
	if meta.AttemptedURL != "https://new.example/list.txt" || meta.LastError == "" {
		t.Fatalf("expected failed attempt recorded separately, got %+v", meta)
	}
	domains, _ := loadCachedBlocklists(base, newSrc)
	if len(domains) != 0 {
		t.Fatalf("expected old domains NOT served for replacement URL, got %v", domains)
	}
	if len(statuses) != 1 || statuses[0].DomainCount != 0 || statuses[0].LastError == "" {
		t.Fatalf("unexpected replacement status: %+v", statuses)
	}
	// Backoff prevents immediate retry on new.example.
	if blocklistNeedsRefresh(newSrc[0], meta, base, time.Now(), false) {
		t.Fatal("expected failed replacement URL to respect retry backoff")
	}
}

func TestRefreshETagOnlyWhenCacheUsable(t *testing.T) {
	base := t.TempDir()
	var seenIfNoneMatch []string
	client := &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			inm := r.Header.Get("If-None-Match")
			seenIfNoneMatch = append(seenIfNoneMatch, inm)
			if inm != "" {
				return &http.Response{
					StatusCode: http.StatusNotModified,
					Header:     http.Header{},
					Body:       io.NopCloser(strings.NewReader("")),
				}, nil
			}
			h := http.Header{}
			h.Set("ETag", `"etag-1"`)
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     h,
				Body:       io.NopCloser(strings.NewReader("recreated.example\n")),
			}, nil
		}),
	}
	src := []DNSBlocklistSource{{ID: "lst", Name: "List", URL: "https://example.org/a.txt", Enabled: true}}
	if _, _, errs := refreshBlocklists(context.Background(), base, client, src, true, nil, nil); len(errs) != 0 {
		t.Fatal(errs)
	}
	// Delete cache file while meta still has ETag.
	m := readBlocklistMeta(base)["lst"]
	_ = os.Remove(filepath.Join(blocklistsDir(base), metaCacheFilename("lst", m)))
	seenIfNoneMatch = nil
	if _, _, errs := refreshBlocklists(context.Background(), base, client, src, false, nil, nil); len(errs) != 0 {
		t.Fatalf("expected recovery refresh to succeed, got %v", errs)
	}
	if len(seenIfNoneMatch) != 1 || seenIfNoneMatch[0] != "" {
		t.Fatalf("expected unconditional request when cache missing, got %v", seenIfNoneMatch)
	}
	mAfter := readBlocklistMeta(base)["lst"]
	if !blocklistCacheUsable(base, "lst", mAfter) {
		t.Fatal("expected cache file to be recreated")
	}
}

func TestRefreshPropagatesMetadataWriteError(t *testing.T) {
	base := t.TempDir()
	dir := blocklistsDir(base)
	if err := os.MkdirAll(filepath.Join(dir, dnsBlocklistsMetaFile), 0700); err != nil {
		t.Fatal(err)
	}
	client := &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("ok.example\n")),
			}, nil
		}),
	}
	src := []DNSBlocklistSource{{ID: "lst", Name: "List", URL: "https://example.org/a.txt", Enabled: true}}
	_, _, errs := refreshBlocklists(context.Background(), base, client, src, true, nil, nil)
	if len(errs) == 0 || !strings.Contains(strings.Join(errs, " "), "metadata") {
		t.Fatalf("expected metadata write error to be reported, got %v", errs)
	}
}

func TestLoadExternalBlocklistsCachedIncludesName(t *testing.T) {
	base := t.TempDir()
	p := newDNSProxy(base)
	src1 := []DNSBlocklistSource{{ID: "s1", Name: "Old Name", URL: "https://example.org/a.txt", Enabled: true}}
	_, st1, _ := p.loadExternalBlocklistsCached(src1)
	if len(st1) != 1 || st1[0].Name != "Old Name" {
		t.Fatalf("unexpected initial status: %+v", st1)
	}
	src2 := []DNSBlocklistSource{{ID: "s1", Name: "New Name", URL: "https://example.org/a.txt", Enabled: true}}
	_, st2, _ := p.loadExternalBlocklistsCached(src2)
	if len(st2) != 1 || st2[0].Name != "New Name" {
		t.Fatalf("expected renamed status, got %+v", st2)
	}
}

func TestRefreshBlocklistsContextCancelWhileLocked(t *testing.T) {
	p := newDNSProxy(t.TempDir())
	sem := p.refreshSem()
	sem <- struct{}{}
	defer func() { <-sem }()

	ctx, cancel := context.WithTimeout(context.Background(), 40*time.Millisecond)
	defer cancel()
	start := time.Now()
	_, errs := p.RefreshBlocklists(ctx, DNSFilterConfig{}, true)
	if time.Since(start) > time.Second {
		t.Fatal("RefreshBlocklists did not respect ctx cancellation while waiting for lock")
	}
	if len(errs) == 0 {
		t.Fatal("expected context cancellation error")
	}
}

func TestRefreshDoesNotOverwriteRemovedSource(t *testing.T) {
	base := t.TempDir()
	p := newDNSProxy(base)
	started := make(chan struct{})
	release := make(chan struct{})
	p.blClient = &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			close(started)
			<-release
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("stale.example\n")),
			}, nil
		}),
	}
	cfgWithList := DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "a", Name: "A", URL: "https://example.org/a.txt", Enabled: true}},
	}
	_, _, _ = p.Sync(cfgWithList, "1.1.1.1", "", "", nil, nil, nil)

	done := make(chan struct{})
	var refreshErrs []string
	go func() {
		defer close(done)
		_, refreshErrs = p.RefreshBlocklists(context.Background(), cfgWithList, true)
	}()
	<-started

	// Admin removes source A while refresh is in flight.
	cfgEmpty := DNSFilterConfig{Enabled: true, Blocklists: nil}
	_, _, _ = p.Sync(cfgEmpty, "1.1.1.1", "", "", nil, nil, nil)
	close(release)
	<-done

	if len(refreshErrs) == 0 {
		t.Fatal("expected superseded forced refresh to return an explicit error")
	}

	p.mu.RLock()
	extCount := len(p.snap.externalBlockMap)
	stCount := len(p.snap.blocklistStatuses)
	p.mu.RUnlock()
	if extCount != 0 || stCount != 0 {
		t.Fatalf("stale refresh restored removed source: ext=%d statuses=%d", extCount, stCount)
	}
}

func TestSyncDoesNotReinstallPreRefreshDomains(t *testing.T) {
	base := t.TempDir()
	p := newDNSProxy(base)
	p.blClient = &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("fresh.example\n")),
			}, nil
		}),
	}
	cfg := DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "a", Name: "A", URL: "https://example.org/a.txt", Enabled: true}},
	}
	p.SetActiveBlocklists(cfg.Blocklists)
	staleDomains, staleStatuses, staleGen := p.loadExternalBlocklistsCached(cfg.Blocklists)

	// Refresh completes and publishes a newer generation.
	if _, errs := p.RefreshBlocklists(context.Background(), cfg, true); len(errs) != 0 {
		t.Fatalf("unexpected refresh error: %v", errs)
	}

	// Exercise the production guarded publication helper directly.
	snap := compileDNSSnapshotFull(cfg, "1.1.1.1", "", nil, nil, nil, staleDomains, staleStatuses)
	p.mu.Lock()
	p.installSnapshotLocked(snap, cfg.Blocklists, staleGen)
	p.mu.Unlock()

	if p.snap.externalBlockMap["fresh.example"] != "list:a" {
		t.Fatalf("expected fresh.example preserved across Sync, got %v", p.snap.externalBlockMap)
	}
}

func TestAutoDhcpLanReservedBeatsDynamicAndSkipsCollisions(t *testing.T) {
	cfg := DNSFilterConfig{Enabled: true, AutoRouterLan: true, AutoDhcpLan: true}
	leases := []DHCPLeaseInfo{
		{MAC: "aa:bb:cc:dd:ee:01", IPv4: "192.168.1.50", Hostname: "nas", Reserved: false},
		{MAC: "aa:bb:cc:dd:ee:02", IPv4: "192.168.1.10", Hostname: "client-nas", Reserved: true, ReservedHostname: "nas"},
		{MAC: "aa:bb:cc:dd:ee:03", IPv4: "192.168.1.60", Hostname: "dup", Reserved: false},
		{MAC: "aa:bb:cc:dd:ee:04", IPv4: "192.168.1.61", Hostname: "dup", Reserved: false},
		// Reserved lease WITHOUT configured ReservedHostname enters Pass 2 as client-supplied.
		{MAC: "aa:bb:cc:dd:ee:05", IPv4: "192.168.1.70", Hostname: "shared", Reserved: true},
		{MAC: "aa:bb:cc:dd:ee:06", IPv4: "192.168.1.71", Hostname: "shared", Reserved: false},
		// Conflicting configured reservation hostnames are also skipped, and a dynamic peer
		// must NOT reclaim that reserved label in Pass 2.
		{MAC: "aa:bb:cc:dd:ee:07", IPv4: "192.168.1.80", Reserved: true, ReservedHostname: "ambig"},
		{MAC: "aa:bb:cc:dd:ee:08", IPv4: "192.168.1.81", Reserved: true, ReservedHostname: "ambig"},
		{MAC: "aa:bb:cc:dd:ee:09", IPv4: "192.168.1.90", Hostname: "ambig", Reserved: false},
	}
	snap := compileDNSSnapshotFull(cfg, "1.1.1.1", "192.168.1.1", nil, leases, nil, nil, nil)
	if got := snap.localMap["nas.lan"]; got == nil || got.String() != "192.168.1.10" {
		t.Fatalf("expected reserved nas.lan -> 192.168.1.10, got %v", got)
	}
	if got := snap.localMap["dup.lan"]; got != nil {
		t.Fatalf("expected colliding dynamic dup.lan omitted, got %v", got)
	}
	if got := snap.localMap["shared.lan"]; got != nil {
		t.Fatalf("expected reserved-without-configured-name collision omitted, got %v", got)
	}
	if got := snap.localMap["ambig.lan"]; got != nil {
		t.Fatalf("expected colliding reserved ambig.lan omitted, got %v", got)
	}
}

func TestGroupForceSafeSearchRequiresInheritDNS(t *testing.T) {
	for _, mode := range []string{"custom", "bypass"} {
		_, err := normalizeDeviceGroups([]DeviceGroup{
			{ID: "kids", Name: "Kids", DNSMode: mode, DNSServer: "1.1.1.1", ForceSafeSearch: true},
		})
		if err == nil {
			t.Fatalf("expected ForceSafeSearch + dnsMode=%s to be rejected", mode)
		}
	}
	if _, err := normalizeDeviceGroups([]DeviceGroup{
		{ID: "kids", Name: "Kids", DNSMode: "inherit", ForceSafeSearch: true},
	}); err != nil {
		t.Fatalf("expected ForceSafeSearch + inherit to succeed, got %v", err)
	}
}

type noopCmdRunner struct{}

func (noopCmdRunner) Run(context.Context, string, ...string) (string, error) { return "", nil }

func TestHandleNetworkUpdateClientPoliciesNoIndexReuse(t *testing.T) {
	base := t.TempDir()
	cfg := defaultNetworkConfig()
	cfg.DNS.Filter.Enabled = true
	cfg.DNS.Filter.ClientPolicies = []DNSClientFilterPolicy{
		{MAC: "aa:bb:cc:dd:ee:01", DisabledCategories: []string{"ads"}},
		{MAC: "aa:bb:cc:dd:ee:02"},
	}
	if err := writeNetworkConfig(base, cfg); err != nil {
		t.Fatal(err)
	}
	eng := newEngine(base, t.TempDir())
	eng.runner = noopCmdRunner{}
	defer eng.bgTasks.Wait()
	defer eng.stopL2Guard()
	wm := &WebPanelManager{engine: eng}
	payload := `{"dns":{"filter":{"enabled":true,"clientPolicies":[{"mac":"aa:bb:cc:dd:ee:02"},{"mac":"aa:bb:cc:dd:ee:01","forceSafeSearch":true,"disabledCategories":["ads"]}]}}}`
	req := httptest.NewRequest(http.MethodPost, "/api/network", strings.NewReader(payload))
	req.Header.Set("Content-Type", "application/json")
	rr := httptest.NewRecorder()
	wm.handleNetworkUpdate(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("unexpected status %d: %s", rr.Code, rr.Body.String())
	}
	after, err := loadNetworkConfig(base)
	if err != nil {
		t.Fatal(err)
	}
	byMAC := map[string]DNSClientFilterPolicy{}
	for _, p := range after.DNS.Filter.ClientPolicies {
		byMAC[p.MAC] = p
	}
	if len(byMAC["aa:bb:cc:dd:ee:02"].DisabledCategories) != 0 {
		t.Fatalf("device 02 inherited stale disabledCategories: %+v", byMAC["aa:bb:cc:dd:ee:02"])
	}
	if !byMAC["aa:bb:cc:dd:ee:01"].ForceSafeSearch || len(byMAC["aa:bb:cc:dd:ee:01"].DisabledCategories) != 1 {
		t.Fatalf("device 01 lost fields: %+v", byMAC["aa:bb:cc:dd:ee:01"])
	}
}

func TestPruneRemovedBlocklistsDeletesLastCache(t *testing.T) {
	base := t.TempDir()
	dir := blocklistsDir(base)
	if err := os.MkdirAll(dir, 0700); err != nil {
		t.Fatal(err)
	}
	_ = atomicWrite(filepath.Join(dir, "last.txt"), "ad.example\n", 0600)
	_ = writeBlocklistMeta(base, map[string]blocklistMetaEntry{"last": {URL: "https://example.org/a.txt", DomainCount: 1}})

	changed, errs := pruneRemovedBlocklists(base, nil)
	if !changed || len(errs) != 0 {
		t.Fatalf("expected clean prune, got changed=%v errs=%v", changed, errs)
	}
	if _, err := os.Stat(filepath.Join(dir, "last.txt")); !os.IsNotExist(err) {
		t.Fatalf("expected last.txt removed, err=%v", err)
	}
	if _, err := os.Stat(filepath.Join(dir, dnsBlocklistsMetaFile)); !os.IsNotExist(err) {
		t.Fatalf("expected meta.json removed, err=%v", err)
	}
}

func TestGroupForceSafeSearchRejectsCustomDNSClientMember(t *testing.T) {
	cfg := defaultNetworkConfig()
	cfg.Groups = []DeviceGroup{
		{ID: "kids", Name: "Kids", Members: []string{"aa:bb:cc:dd:ee:01"}, DNSMode: "inherit", ForceSafeSearch: true},
	}
	cfg.DNS.Clients = []DNSClientRule{
		{MAC: "aa:bb:cc:dd:ee:01", Mode: "custom", Server: "1.1.1.1"},
	}
	if _, err := normalizeNetworkConfig(cfg); err == nil {
		t.Fatal("expected ForceSafeSearch group with custom-DNS member to be rejected")
	}
	cfg.DNS.Clients = []DNSClientRule{
		{MAC: "aa:bb:cc:dd:ee:01", Mode: "bypass"},
	}
	if _, err := normalizeNetworkConfig(cfg); err == nil {
		t.Fatal("expected ForceSafeSearch group with bypass-DNS member to be rejected")
	}
	cfg.DNS.Clients = nil
	cfg.DNS.Filter.ClientPolicies = []DNSClientFilterPolicy{
		{MAC: "aa:bb:cc:dd:ee:01", BypassSafeSearch: true},
	}
	if _, err := normalizeNetworkConfig(cfg); err == nil {
		t.Fatal("expected ForceSafeSearch group with BypassSafeSearch member to be rejected")
	}
}

func TestDHCPServerReconcilesRemovedReservationFlag(t *testing.T) {
	base := t.TempDir()
	srv := newDHCPServer(base)
	now := time.Now().Unix()
	srv.nowFn = func() time.Time { return time.Unix(now, 0) }
	_, gw, sub, _ := validHostIPv4CIDR("192.168.50.1/24")
	srv.leasesByMAC["aa:bb:cc:dd:ee:01"] = DHCPManagedLease{
		MAC:            "aa:bb:cc:dd:ee:01",
		IPv4:           "192.168.50.10",
		Hostname:       "nas",
		Reserved:       true,
		ExpiresAtEpoch: now - 10, // expired!
	}
	// With reservation removed, configureStateLocked clears Reserved and ActiveLeases omits expired lease.
	srv.configureStateLocked(DHCPConfig{Enabled: true, Mode: "full"}, "ap0", gw, sub)
	if leases := srv.ActiveLeases(); len(leases) != 0 {
		t.Fatalf("expected removed expired reservation omitted, got %+v", leases)
	}
	if srv.leasesByMAC["aa:bb:cc:dd:ee:01"].Reserved {
		t.Fatal("expected stored Reserved flag cleared after reservation removal")
	}
}

func TestRefreshSameIDURLReplacementRollbackOnMetaWriteError(t *testing.T) {
	base := t.TempDir()
	failMetaCommit := false
	dir := blocklistsDir(base)
	client := &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			body := "old-only.example\n"
			if r.URL.Host == "new.example" {
				body = "new-only.example\n"
				if failMetaCommit {
					// Replace meta.json with a directory AFTER readBlocklistMeta ran so
					// atomicWrite's rename onto meta.json fails cleanly.
					_ = os.Remove(filepath.Join(dir, dnsBlocklistsMetaFile))
					if err := os.MkdirAll(filepath.Join(dir, dnsBlocklistsMetaFile), 0700); err != nil {
						t.Fatal(err)
					}
				}
			}
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader(body)),
			}, nil
		}),
	}
	oldSrc := []DNSBlocklistSource{{ID: "s1", Name: "S1", URL: "https://old.example/list.txt", Enabled: true}}
	if _, _, errs := refreshBlocklists(context.Background(), base, client, oldSrc, true, nil, nil); len(errs) != 0 {
		t.Fatal(errs)
	}
	oldMeta := readBlocklistMeta(base)["s1"]
	metaPath := filepath.Join(dir, dnsBlocklistsMetaFile)
	oldMetaBytes, err := os.ReadFile(metaPath)
	if err != nil {
		t.Fatal(err)
	}
	oldFile := filepath.Join(dir, metaCacheFilename("s1", oldMeta))

	failMetaCommit = true
	newSrc := []DNSBlocklistSource{{ID: "s1", Name: "S1", URL: "https://new.example/list.txt", Enabled: true}}
	changed, _, errs := refreshBlocklists(context.Background(), base, client, newSrc, true, nil, nil)
	if changed || len(errs) == 0 {
		t.Fatalf("expected rollback failure on meta commit error, got changed=%v errs=%v", changed, errs)
	}
	// Restore original meta.json (simulating atomic rename failure leaving old meta.json intact).
	_ = os.RemoveAll(metaPath)
	if err := os.WriteFile(metaPath, oldMetaBytes, 0600); err != nil {
		t.Fatal(err)
	}
	// Old provider file MUST still be intact and usable when reverting to oldSrc.
	if _, err := os.Stat(oldFile); err != nil {
		t.Fatalf("expected old cache file intact after failed replacement commit: %v", err)
	}
	domains, _ := loadCachedBlocklists(base, oldSrc)
	if domains["old-only.example"] != "list:s1" {
		t.Fatalf("expected old-only.example preserved on rollback, got %v", domains)
	}
	newFile := filepath.Join(dir, blocklistCacheFilename("s1", newSrc[0].URL, "new-only.example\n"))
	if _, err := os.Stat(newFile); !os.IsNotExist(err) {
		t.Fatalf("expected uncommitted replacement file cleaned up, err=%v", err)
	}
}

func TestRefreshSameURLReplacementRollbackOnMetaWriteError(t *testing.T) {
	base := t.TempDir()
	dir := blocklistsDir(base)
	failMetaCommit := false
	client := &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			body := "v1.example\n"
			if failMetaCommit {
				body = "v2.example\n"
				_ = os.Remove(filepath.Join(dir, dnsBlocklistsMetaFile))
				if err := os.MkdirAll(filepath.Join(dir, dnsBlocklistsMetaFile), 0700); err != nil {
					t.Fatal(err)
				}
			}
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{"ETag": []string{`"v1"`}},
				Body:       io.NopCloser(strings.NewReader(body)),
			}, nil
		}),
	}
	src := []DNSBlocklistSource{{ID: "s1", Name: "S1", URL: "https://same.example/list.txt", Enabled: true}}
	if _, _, errs := refreshBlocklists(context.Background(), base, client, src, true, nil, nil); len(errs) != 0 {
		t.Fatal(errs)
	}
	metaPath := filepath.Join(dir, dnsBlocklistsMetaFile)
	oldMetaBytes, err := os.ReadFile(metaPath)
	if err != nil {
		t.Fatal(err)
	}
	failMetaCommit = true
	changed, _, errs := refreshBlocklists(context.Background(), base, client, src, true, nil, nil)
	if changed || len(errs) == 0 {
		t.Fatalf("expected same-URL rollback error, got changed=%v errs=%v", changed, errs)
	}
	_ = os.RemoveAll(metaPath)
	if err := os.WriteFile(metaPath, oldMetaBytes, 0600); err != nil {
		t.Fatal(err)
	}
	domains, _ := loadCachedBlocklists(base, src)
	if domains["v1.example"] != "list:s1" || domains["v2.example"] != "" {
		t.Fatalf("expected v1.example retained and v2.example rolled back, got %v", domains)
	}
	v2File := filepath.Join(dir, blocklistCacheFilename("s1", src[0].URL, "v2.example\n"))
	if _, err := os.Stat(v2File); !os.IsNotExist(err) {
		t.Fatalf("expected uncommitted v2 file removed, err=%v", err)
	}
}

func TestManualRefreshBeforeSyncReconcilesFirst(t *testing.T) {
	base := t.TempDir()
	eng := newEngine(base, t.TempDir())
	eng.runner = noopCmdRunner{}
	defer eng.stopL2Guard()
	eng.dnsProxy.blClient = &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("manual.example\n")),
			}, nil
		}),
	}
	// Start with no active blocklists.
	_, _, _ = eng.dnsProxy.Sync(DNSFilterConfig{Enabled: true}, "1.1.1.1", "", "", nil, nil, nil)

	// User saves a new list to network.json.
	cfgNew := DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "m1", Name: "Manual", URL: "https://example.org/m.txt", Enabled: true}},
	}
	netCfg := defaultNetworkConfig()
	netCfg.DNS.Filter = cfgNew
	if err := writeNetworkConfig(base, netCfg); err != nil {
		t.Fatal(err)
	}
	// Direct RefreshBlocklists before reconcile must return retryable error without adopting cfgNew.
	if _, errs := eng.dnsProxy.RefreshBlocklists(context.Background(), cfgNew, true); len(errs) == 0 {
		t.Fatal("expected un-reconciled direct RefreshBlocklists to return retryable error")
	}
	if eng.dnsProxy.MatchesActiveBlocklists(cfgNew.Blocklists) {
		t.Fatal("expected RefreshBlocklists NOT to adopt un-reconciled sources")
	}

	// Control API handler reconciles first, then refreshes cleanly.
	token := "0123456789abcdef0123456789abcdef"
	h := newAPIHandler(eng, token)
	req := httptest.NewRequest(http.MethodPost, "/api/dns/blocklists/refresh", nil)
	req.Header.Set("X-Pocket-Token", token)
	rr := httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("expected HTTP 200, got %d: %s", rr.Code, rr.Body.String())
	}
	var resp struct {
		OK         bool                 `json:"ok"`
		Blocklists []DNSBlocklistStatus `json:"blocklists"`
		Error      string               `json:"error"`
	}
	if err := json.Unmarshal(rr.Body.Bytes(), &resp); err != nil {
		t.Fatal(err)
	}
	if !resp.OK || len(resp.Blocklists) != 1 || resp.Blocklists[0].DomainCount != 1 {
		t.Fatalf("expected reconciled API refresh to download 1 domain, got %+v", resp)
	}
	eng.dnsProxy.mu.RLock()
	dom := eng.dnsProxy.snap.externalBlockMap["manual.example"]
	eng.dnsProxy.mu.RUnlock()
	if dom != "list:m1" {
		t.Fatalf("expected manual.example published, got %q", dom)
	}
}

func TestManualRefreshPreflightDoesNotScheduleAutomaticDownload(t *testing.T) {
	eng := newEngine(t.TempDir(), t.TempDir())
	eng.runner = &fakeRunner{tetheringOutput: "ap0 - TetheredState\n"}
	defer eng.stopL2Guard()
	defer eng.dnsProxy.Stop()
	eng.dnsProxy.blClient = &http.Client{
		Transport: roundTripFunc(func(*http.Request) (*http.Response, error) {
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("manual.example\n")),
			}, nil
		}),
	}
	eng.dnsProxy.SetActiveBlocklists(nil)
	cfg := defaultNetworkConfig()
	cfg.DNS.Filter.Enabled = true
	cfg.DNS.Filter.Blocklists = []DNSBlocklistSource{{ID: "m1", Name: "Manual", URL: "https://example.org/m.txt", Enabled: true}}
	if err := writeNetworkConfig(eng.base, cfg); err != nil {
		t.Fatal(err)
	}

	eng.reconcileBeforeBlocklistRefresh(context.Background())

	if !eng.dnsProxy.MatchesActiveBlocklists(cfg.DNS.Filter.Blocklists) {
		t.Fatal("preflight did not reconcile the saved subscription")
	}
	eng.dnsProxy.blCacheMu.Lock()
	_, scheduled := eng.dnsProxy.blLastAttempt[blocklistAttemptKey(cfg.DNS.Filter.Blocklists[0])]
	eng.dnsProxy.blCacheMu.Unlock()
	if scheduled {
		t.Fatal("preflight scheduled an automatic download ahead of the manual refresh")
	}
}

func TestRefreshPreservesRulesAcrossNameOnlyChange(t *testing.T) {
	base := t.TempDir()
	p := newDNSProxy(base)
	started := make(chan struct{})
	release := make(chan struct{})
	p.blClient = &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			close(started)
			<-release
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("renamed.example\n")),
			}, nil
		}),
	}
	cfgOld := DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "a", Name: "Old Name", URL: "https://example.org/a.txt", Enabled: true}},
	}
	_, _, _ = p.Sync(cfgOld, "1.1.1.1", "", "", nil, nil, nil)

	done := make(chan struct{})
	go func() {
		defer close(done)
		p.RefreshBlocklists(context.Background(), cfgOld, true)
	}()
	<-started

	cfgRenamed := DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "a", Name: "New Name", URL: "https://example.org/a.txt", Enabled: true}},
	}
	_, _, _ = p.Sync(cfgRenamed, "1.1.1.1", "", "", nil, nil, nil)
	close(release)
	<-done

	p.mu.RLock()
	dom := p.snap.externalBlockMap["renamed.example"]
	stName := ""
	if len(p.snap.blocklistStatuses) == 1 {
		stName = p.snap.blocklistStatuses[0].Name
	}
	p.mu.RUnlock()
	if dom != "list:a" || stName != "New Name" {
		t.Fatalf("expected refreshed rules published with updated name, got dom=%q name=%q", dom, stName)
	}
}

func TestAsyncPrunePreservesReAddedSubscription(t *testing.T) {
	base := t.TempDir()
	p := newDNSProxy(base)
	src := []DNSBlocklistSource{{ID: "keep", Name: "Keep", URL: "https://example.org/k.txt", Enabled: true}}
	client := &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("keep.example\n")),
			}, nil
		}),
	}
	if _, _, errs := refreshBlocklists(context.Background(), base, client, src, true, nil, nil); len(errs) != 0 {
		t.Fatal(errs)
	}
	// Hold refresh slot while scheduling empty-list prune, then re-add source before slot releases.
	sem := p.refreshSem()
	sem <- struct{}{}
	p.MaybePruneBlocklists(nil)
	p.SetActiveBlocklists(src)
	<-sem

	// Wait explicitly for the scheduled prune goroutine to complete.
	p.waitPrune()
	domains, _ := loadCachedBlocklists(base, src)
	if domains["keep.example"] != "list:keep" {
		t.Fatalf("expected re-added subscription cache preserved, got %v", domains)
	}
}

func TestQueuedManualRefreshRejectsSupersededSavedConfig(t *testing.T) {
	base := t.TempDir()
	p := newDNSProxy(base)
	p.blClient = &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("resurrected.example\n")),
			}, nil
		}),
	}
	// Disk has empty blocklists, active state has empty blocklists.
	emptyCfg := defaultNetworkConfig()
	emptyCfg.DNS.Filter.Enabled = true
	if err := writeNetworkConfig(base, emptyCfg); err != nil {
		t.Fatal(err)
	}
	_, _, _ = p.Sync(emptyCfg.DNS.Filter, "1.1.1.1", "", "", nil, nil, nil)

	// Stale manual refresh request captured [A] before A was removed.
	staleCfg := DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "a", Name: "A", URL: "https://example.org/a.txt", Enabled: true}},
	}
	_, errs := p.RefreshBlocklists(context.Background(), staleCfg, true)
	if len(errs) == 0 {
		t.Fatal("expected queued manual refresh with superseded saved config to return an error")
	}
	p.mu.RLock()
	extCount := len(p.snap.externalBlockMap)
	activeCount := len(p.activeBlocklists)
	p.mu.RUnlock()
	if extCount != 0 || activeCount != 0 {
		t.Fatalf("expected deleted subscription NOT resurrected, ext=%d active=%d", extCount, activeCount)
	}
}

func TestMaybePruneQueuesBehindInFlightRefresh(t *testing.T) {
	base := t.TempDir()
	p := newDNSProxy(base)
	started := make(chan struct{})
	release := make(chan struct{})
	p.blClient = &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			close(started)
			<-release
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("gone.example\n")),
			}, nil
		}),
	}
	cfgA := DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "a", Name: "A", URL: "https://example.org/a.txt", Enabled: true}},
	}
	_, _, _ = p.Sync(cfgA, "1.1.1.1", "", "", nil, nil, nil)

	done := make(chan struct{})
	go func() {
		defer close(done)
		p.RefreshBlocklists(context.Background(), cfgA, true)
	}()
	<-started

	// Seed a stale legacy file so MaybePruneBlocklists enters the queued-prune path.
	dir := blocklistsDir(base)
	if err := os.MkdirAll(dir, 0700); err != nil {
		t.Fatal(err)
	}
	if err := atomicWrite(filepath.Join(dir, "legacy.txt"), "legacy.example\n", 0600); err != nil {
		t.Fatal(err)
	}

	// While refresh is in flight (blRefreshing == true), remove A and schedule prune.
	p.SetActiveBlocklists(nil)
	p.MaybePruneBlocklists(nil)
	if !p.blPrunePending.Load() {
		t.Fatal("expected prune to be queued behind in-flight refresh (blPrunePending=true)")
	}

	close(release)
	<-done
	p.waitPrune()

	if hasStaleBlocklistFiles(base, nil) {
		t.Fatal("expected queued prune and post-refresh cancel to remove stale blocklist files")
	}
}

func TestDeviceForceSafeSearchRejectsEffectiveCustomOrBypassDNS(t *testing.T) {
	// 1. Device-level ForceSafeSearch + explicit custom DNS client route.
	cfg := defaultNetworkConfig()
	cfg.DNS.Filter.Enabled = true
	cfg.DNS.Filter.ClientPolicies = []DNSClientFilterPolicy{
		{MAC: "aa:bb:cc:dd:ee:01", ForceSafeSearch: true},
	}
	cfg.DNS.Clients = []DNSClientRule{
		{MAC: "aa:bb:cc:dd:ee:01", Mode: "custom", Server: "1.1.1.1"},
	}
	if _, err := normalizeNetworkConfig(cfg); err == nil {
		t.Fatal("expected device-level ForceSafeSearch + custom DNS to be rejected")
	}

	// 2. Device-level ForceSafeSearch + explicit bypass DNS client route.
	cfg.DNS.Clients = []DNSClientRule{
		{MAC: "aa:bb:cc:dd:ee:01", Mode: "bypass"},
	}
	if _, err := normalizeNetworkConfig(cfg); err == nil {
		t.Fatal("expected device-level ForceSafeSearch + bypass DNS to be rejected")
	}

	// 3. Device-level ForceSafeSearch + group-inherited custom DNS route.
	cfg.DNS.Clients = nil
	cfg.Groups = []DeviceGroup{
		{ID: "work", Name: "Work", Members: []string{"aa:bb:cc:dd:ee:01"}, DNSMode: "custom", DNSServer: "8.8.8.8"},
	}
	if _, err := normalizeNetworkConfig(cfg); err == nil {
		t.Fatal("expected device-level ForceSafeSearch + group custom DNS to be rejected")
	}
}

func TestEffectiveDNSFilterPoliciesPreservesGroupBypassesAndSupportsForceAdBlock(t *testing.T) {
	groups := []DeviceGroup{
		{
			ID:               "trusted",
			Name:             "Trusted",
			Members:          []string{"aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:02", "aa:bb:cc:dd:ee:03"},
			BypassAdBlock:    true,
			BypassSafeSearch: true,
		},
	}
	filter := DNSFilterConfig{
		ClientPolicies: []DNSClientFilterPolicy{
			{MAC: "aa:bb:cc:dd:ee:01", ExtraCategories: []string{"social"}}, // omits both bypasses -> keep both
			{MAC: "aa:bb:cc:dd:ee:02", ForceAdBlock: true},                   // overrides BypassAdBlock, keeps BypassSafeSearch
			{MAC: "aa:bb:cc:dd:ee:03", ForceSafeSearch: true},                // overrides BypassSafeSearch, keeps BypassAdBlock
		},
	}
	merged := effectiveDNSFilterPolicies(filter, groups)
	if !merged["aa:bb:cc:dd:ee:01"].BypassAdBlock || !merged["aa:bb:cc:dd:ee:01"].BypassSafeSearch {
		t.Fatalf("expected both group bypasses preserved, got %+v", merged["aa:bb:cc:dd:ee:01"])
	}
	if merged["aa:bb:cc:dd:ee:02"].BypassAdBlock || !merged["aa:bb:cc:dd:ee:02"].ForceAdBlock || !merged["aa:bb:cc:dd:ee:02"].BypassSafeSearch {
		t.Fatalf("expected ForceAdBlock to override group BypassAdBlock while keeping BypassSafeSearch, got %+v", merged["aa:bb:cc:dd:ee:02"])
	}
	if !merged["aa:bb:cc:dd:ee:03"].BypassAdBlock || merged["aa:bb:cc:dd:ee:03"].BypassSafeSearch || !merged["aa:bb:cc:dd:ee:03"].ForceSafeSearch {
		t.Fatalf("expected ForceSafeSearch to override group BypassSafeSearch while keeping BypassAdBlock, got %+v", merged["aa:bb:cc:dd:ee:03"])
	}
}

func TestManualRefreshBeforeFirstActiveIdentityRejected(t *testing.T) {
	base := t.TempDir()
	eng := newEngine(base, t.TempDir())
	eng.runner = noopCmdRunner{}
	defer eng.stopL2Guard()

	var fetchCalls int
	eng.dnsProxy.blClient = &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			fetchCalls++
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("unadopted.example\n")),
			}, nil
		}),
	}
	// Block clients directory creation with a regular file so preflight reconcile exits early
	// before Core establishes its first active blocklist identity.
	if err := os.WriteFile(filepath.Join(base, "clients"), []byte("blocker"), 0600); err != nil {
		t.Fatal(err)
	}
	netCfg := defaultNetworkConfig()
	netCfg.DNS.Filter = DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "m1", Name: "Manual", URL: "https://example.org/m.txt", Enabled: true}},
	}
	if err := writeNetworkConfig(base, netCfg); err != nil {
		t.Fatal(err)
	}

	token := "0123456789abcdef0123456789abcdef"
	h := newAPIHandler(eng, token)
	req := httptest.NewRequest(http.MethodPost, "/api/dns/blocklists/refresh", nil)
	req.Header.Set("X-Pocket-Token", token)
	rr := httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("expected HTTP 200, got %d: %s", rr.Code, rr.Body.String())
	}
	var resp struct {
		OK         bool                 `json:"ok"`
		Blocklists []DNSBlocklistStatus `json:"blocklists"`
		Error      string               `json:"error"`
	}
	if err := json.Unmarshal(rr.Body.Bytes(), &resp); err != nil {
		t.Fatal(err)
	}
	if resp.OK || resp.Error == "" {
		t.Fatalf("expected refresh to fail before initial policy adoption, got %+v", resp)
	}
	if fetchCalls != 0 {
		t.Fatalf("expected 0 fetches before initial policy adoption, got %d", fetchCalls)
	}
	if len(eng.dnsProxy.BlocklistStatuses()) != 0 {
		t.Fatalf("expected no blocklist statuses published before initial policy adoption")
	}
}

func TestSupersededManualRefreshReportsFailureOnAPI(t *testing.T) {
	base := t.TempDir()
	eng := newEngine(base, t.TempDir())
	eng.runner = noopCmdRunner{}
	defer eng.stopL2Guard()

	started := make(chan struct{})
	release := make(chan struct{})
	eng.dnsProxy.blClient = &http.Client{
		Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
			close(started)
			<-release
			return &http.Response{
				StatusCode: http.StatusOK,
				Header:     http.Header{},
				Body:       io.NopCloser(strings.NewReader("superseded.example\n")),
			}, nil
		}),
	}

	cfgOld := defaultNetworkConfig()
	cfgOld.DNS.Filter = DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "s1", Name: "S1", URL: "https://old.example/v1.txt", Enabled: true}},
	}
	if err := writeNetworkConfig(base, cfgOld); err != nil {
		t.Fatal(err)
	}
	_, _, _ = eng.dnsProxy.Sync(cfgOld.DNS.Filter, "1.1.1.1", "", "", nil, nil, nil)

	token := "0123456789abcdef0123456789abcdef"
	h := newAPIHandler(eng, token)
	rr := httptest.NewRecorder()
	done := make(chan struct{})
	go func() {
		defer close(done)
		req := httptest.NewRequest(http.MethodPost, "/api/dns/blocklists/refresh", nil)
		req.Header.Set("X-Pocket-Token", token)
		h.ServeHTTP(rr, req)
	}()
	<-started

	// Successor policy takes over with same ID and different URL while old fetch is in flight.
	cfgNew := defaultNetworkConfig()
	cfgNew.DNS.Filter = DNSFilterConfig{
		Enabled:    true,
		Blocklists: []DNSBlocklistSource{{ID: "s1", Name: "S1", URL: "https://new.example/v2.txt", Enabled: true}},
	}
	if err := writeNetworkConfig(base, cfgNew); err != nil {
		t.Fatal(err)
	}
	_, _, _ = eng.dnsProxy.Sync(cfgNew.DNS.Filter, "1.1.1.1", "", "", nil, nil, nil)

	close(release)
	<-done

	var resp struct {
		OK    bool   `json:"ok"`
		Error string `json:"error"`
	}
	if err := json.Unmarshal(rr.Body.Bytes(), &resp); err != nil {
		t.Fatal(err)
	}
	if resp.OK || !strings.Contains(resp.Error, "changed during refresh") {
		t.Fatalf("expected explicit superseded error instead of success, got %+v", resp)
	}
	eng.dnsProxy.mu.RLock()
	dom := eng.dnsProxy.snap.externalBlockMap["superseded.example"]
	eng.dnsProxy.mu.RUnlock()
	if dom != "" {
		t.Fatalf("expected discarded refresh not published, got %q", dom)
	}
}

func TestOfflineReservationHostnameProtectedFromDynamicHijack(t *testing.T) {
	reservations := []DHCPReservation{
		{MAC: "aa:bb:cc:dd:ee:10", IPv4: "192.168.1.10", Hostname: "nas"},
	}
	activeDynamicOnly := []DHCPLeaseInfo{
		{MAC: "aa:bb:cc:dd:ee:20", IPv4: "192.168.1.20", Hostname: "nas", Reserved: false},
	}
	cfg := DNSFilterConfig{Enabled: true, AutoRouterLan: true, AutoDhcpLan: true}
	dnsLeases := buildDNSLeases(activeDynamicOnly, reservations)
	snap := compileDNSSnapshotFull(cfg, "1.1.1.1", "192.168.1.1", nil, dnsLeases, nil, nil, nil)
	if got := snap.localMap["nas.lan"]; got != nil {
		t.Fatalf("expected offline reservation nas.lan protected from dynamic hijack, got %v", got)
	}

	// Manual local record still wins even while owner is offline.
	cfg.LocalRecords = []LocalDNSRecord{{Domain: "nas.lan", IPv4: "192.168.1.99"}}
	snapManual := compileDNSSnapshotFull(cfg, "1.1.1.1", "192.168.1.1", nil, dnsLeases, nil, nil, nil)
	if got := snapManual.localMap["nas.lan"]; got == nil || got.String() != "192.168.1.99" {
		t.Fatalf("expected manual nas.lan -> 192.168.1.99, got %v", got)
	}

	// Once owner comes online, reserved IP wins over dynamic claimant.
	cfg.LocalRecords = nil
	activeBoth := []DHCPLeaseInfo{
		{MAC: "aa:bb:cc:dd:ee:20", IPv4: "192.168.1.20", Hostname: "nas", Reserved: false},
		{MAC: "aa:bb:cc:dd:ee:10", IPv4: "192.168.1.10", Hostname: "client-nas", Reserved: true, ReservedHostname: "nas"},
	}
	snapOnline := compileDNSSnapshotFull(cfg, "1.1.1.1", "192.168.1.1", nil, buildDNSLeases(activeBoth, reservations), nil, nil, nil)
	if got := snapOnline.localMap["nas.lan"]; got == nil || got.String() != "192.168.1.10" {
		t.Fatalf("expected online reserved nas.lan -> 192.168.1.10, got %v", got)
	}
}
