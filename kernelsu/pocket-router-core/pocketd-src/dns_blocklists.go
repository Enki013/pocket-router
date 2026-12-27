package main

import (
	"bufio"
	"context"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"time"
)

const (
	dnsBlocklistsDir         = "dns_blocklists"
	dnsBlocklistsMetaFile    = "meta.json"
	maxDNSBlocklists         = 8
	maxDomainsPerBlocklist   = 100_000
	maxTotalBlocklistDomains = 150_000
	maxBlocklistDownloadBytes = 8 * 1024 * 1024
	maxBlocklistURLLen       = 512
	blocklistRefreshInterval = 24 * time.Hour
	blocklistAttemptBackoff  = 5 * time.Minute
	blocklistHTTPTimeout     = 20 * time.Second
)

var (
	blocklistIDPattern = regexp.MustCompile(`^[a-z0-9_-]{1,32}$`)

	ignoredHostsNames = map[string]struct{}{
		"localhost":             {},
		"localhost.localdomain": {},
		"local":                 {},
		"broadcasthost":         {},
		"ip6-localhost":         {},
		"ip6-loopback":          {},
		"ip6-localnet":          {},
		"ip6-mcastprefix":       {},
		"ip6-allnodes":          {},
		"ip6-allrouters":        {},
		"ip6-allhosts":          {},
		"0.0.0.0":               {},
	}
)

// DNSBlocklistSource configures an external HTTPS blocklist subscription.
type DNSBlocklistSource struct {
	ID      string `json:"id"`
	Name    string `json:"name"`
	URL     string `json:"url"`
	Enabled bool   `json:"enabled"`
}

// DNSBlocklistStatus describes the cached runtime state of a blocklist source.
type DNSBlocklistStatus struct {
	ID                string `json:"id"`
	Name              string `json:"name"`
	URL               string `json:"url"`
	Enabled           bool   `json:"enabled"`
	DomainCount       int    `json:"domainCount"`
	LastUpdatedMillis int64  `json:"lastUpdatedMillis"`
	LastError         string `json:"lastError,omitempty"`
}

type blocklistMetaEntry struct {
	URL               string `json:"url"`
	File              string `json:"file,omitempty"`
	DomainCount       int    `json:"domainCount"`
	LastUpdatedMillis int64  `json:"lastUpdatedMillis"`
	LastError         string `json:"lastError,omitempty"`
	ETag              string `json:"etag,omitempty"`
	AttemptedURL      string `json:"attemptedUrl,omitempty"`
	LastAttemptMillis int64  `json:"lastAttemptMillis,omitempty"`
}

func blocklistCacheFilename(id, rawURL, body string) string {
	sum := sha256.Sum256([]byte(rawURL + "\x00" + body))
	return fmt.Sprintf("%s-%s.txt", id, hex.EncodeToString(sum[:6]))
}

func metaCacheFilename(id string, m blocklistMetaEntry) string {
	if m.File != "" && filepath.Base(m.File) == m.File && strings.HasSuffix(m.File, ".txt") {
		return m.File
	}
	return id + ".txt"
}

func isPublicUnicastIP(ip net.IP) bool {
	if ip == nil {
		return false
	}
	if ip.IsLoopback() || ip.IsPrivate() || ip.IsLinkLocalUnicast() ||
		ip.IsLinkLocalMulticast() || ip.IsMulticast() || ip.IsUnspecified() {
		return false
	}
	if v4 := ip.To4(); v4 != nil {
		// Reject CGNAT 100.64.0.0/10, benchmarking 198.18.0.0/15, TEST-NETs, and 0.0.0.0/8.
		if v4[0] == 0 {
			return false
		}
		if v4[0] == 100 && v4[1] >= 64 && v4[1] <= 127 {
			return false
		}
		if v4[0] == 192 && v4[1] == 0 && v4[2] == 2 {
			return false
		}
		if v4[0] == 198 && (v4[1] == 18 || v4[1] == 19) {
			return false
		}
		if v4[0] == 198 && v4[1] == 51 && v4[2] == 100 {
			return false
		}
		if v4[0] == 203 && v4[1] == 0 && v4[2] == 113 {
			return false
		}
		if v4[0] >= 240 {
			return false
		}
	}
	return true
}

func validateBlocklistURL(raw string) (string, error) {
	trimmed := strings.TrimSpace(raw)
	if trimmed == "" || len(trimmed) > maxBlocklistURLLen {
		return "", fmt.Errorf("invalid blocklist URL length")
	}
	u, err := url.Parse(trimmed)
	if err != nil {
		return "", fmt.Errorf("invalid blocklist URL: %w", err)
	}
	if !strings.EqualFold(u.Scheme, "https") {
		return "", fmt.Errorf("blocklist URL must use https://")
	}
	if u.User != nil {
		return "", fmt.Errorf("blocklist URL must not contain credentials")
	}
	host := strings.TrimSpace(u.Hostname())
	if host == "" {
		return "", fmt.Errorf("blocklist URL missing host")
	}
	if strings.EqualFold(host, "localhost") || strings.HasSuffix(strings.ToLower(host), ".local") || strings.HasSuffix(strings.ToLower(host), ".lan") {
		return "", fmt.Errorf("blocklist host %q is not allowed", host)
	}
	if ip := net.ParseIP(host); ip != nil && !isPublicUnicastIP(ip) {
		return "", fmt.Errorf("blocklist IP %q is not a public address", host)
	}
	return u.String(), nil
}

func newBlocklistHTTPClient(rootCAs *x509.CertPool) *http.Client {
	dialer := &net.Dialer{Timeout: 8 * time.Second, KeepAlive: 15 * time.Second}
	tr := &http.Transport{
		TLSClientConfig: &tls.Config{
			RootCAs:    rootCAs,
			MinVersion: tls.VersionTLS12,
		},
		MaxIdleConns:        4,
		MaxIdleConnsPerHost: 2,
		IdleConnTimeout:     30 * time.Second,
		DialContext: func(ctx context.Context, network, addr string) (net.Conn, error) {
			host, port, err := net.SplitHostPort(addr)
			if err != nil {
				return nil, err
			}
			ips, err := net.DefaultResolver.LookupIPAddr(ctx, host)
			if err != nil {
				return nil, err
			}
			var allowed net.IP
			for _, entry := range ips {
				if isPublicUnicastIP(entry.IP) {
					allowed = entry.IP
					break
				}
			}
			if allowed == nil {
				return nil, fmt.Errorf("blocked non-public IP for host %q", host)
			}
			return dialer.DialContext(ctx, network, net.JoinHostPort(allowed.String(), port))
		},
	}
	return &http.Client{
		Timeout:   blocklistHTTPTimeout,
		Transport: tr,
		CheckRedirect: func(req *http.Request, via []*http.Request) error {
			if len(via) >= 3 {
				return fmt.Errorf("too many redirects")
			}
			if _, err := validateBlocklistURL(req.URL.String()); err != nil {
				return err
			}
			return nil
		},
	}
}

func normalizeBlocklistSources(sources []DNSBlocklistSource) ([]DNSBlocklistSource, error) {
	if len(sources) == 0 {
		return nil, nil
	}
	if len(sources) > maxDNSBlocklists {
		sources = sources[:maxDNSBlocklists]
	}
	seenID := map[string]struct{}{}
	seenURL := map[string]struct{}{}
	out := make([]DNSBlocklistSource, 0, len(sources))
	for _, src := range sources {
		id := strings.ToLower(strings.TrimSpace(src.ID))
		if !blocklistIDPattern.MatchString(id) {
			return nil, fmt.Errorf("invalid blocklist id %q", src.ID)
		}
		if _, dup := seenID[id]; dup {
			continue
		}
		validURL, err := validateBlocklistURL(src.URL)
		if err != nil {
			return nil, fmt.Errorf("blocklist %s: %w", id, err)
		}
		if _, dup := seenURL[validURL]; dup {
			continue
		}
		seenID[id] = struct{}{}
		seenURL[validURL] = struct{}{}
		name := strings.TrimSpace(src.Name)
		if name == "" {
			name = id
		}
		name = truncateRunes(name, 40)
		out = append(out, DNSBlocklistSource{
			ID:      id,
			Name:    name,
			URL:     validURL,
			Enabled: src.Enabled,
		})
	}
	return out, nil
}

// parseBlocklistReader parses plain domain lists, wildcard lists, hosts files,
// and Adblock/AdGuard host-blocking rules (`||domain^`) into deduplicated domains.
func parseBlocklistReader(r io.Reader, maxDomains int) ([]string, error) {
	if maxDomains <= 0 {
		maxDomains = maxDomainsPerBlocklist
	}
	seen := make(map[string]struct{}, 1024)
	var out []string
	scanner := bufio.NewScanner(r)
	scanner.Buffer(make([]byte, 16*1024), 256*1024)
	hitLimit := false

	for scanner.Scan() {
		line := strings.TrimSpace(scanner.Text())
		if line == "" {
			continue
		}
		// Skip comments and Adblock exception/cosmetic lines.
		if strings.HasPrefix(line, "#") || strings.HasPrefix(line, "!") ||
			strings.HasPrefix(line, "@@") || strings.HasPrefix(line, "[") ||
			strings.Contains(line, "##") || strings.Contains(line, "#@#") ||
			strings.Contains(line, "#?#") {
			continue
		}
		// Strip inline comments.
		if idx := strings.IndexByte(line, '#'); idx >= 0 {
			line = strings.TrimSpace(line[:idx])
			if line == "" {
				continue
			}
		}

		var candidate string
		if strings.HasPrefix(line, "||") {
			rule := strings.TrimPrefix(line, "||")
			// Skip rules with modifiers other than empty or $important.
			if dollar := strings.IndexByte(rule, '$'); dollar >= 0 {
				if opts := strings.TrimSpace(rule[dollar+1:]); opts != "" && opts != "important" {
					continue
				}
				rule = rule[:dollar]
			}
			if sep := strings.IndexByte(rule, '^'); sep >= 0 {
				rule = rule[:sep]
			}
			if strings.ContainsAny(rule, "/*?|") {
				continue
			}
			candidate = rule
		} else {
			fields := strings.Fields(line)
			if len(fields) == 0 {
				continue
			}
			if net.ParseIP(fields[0]) != nil {
				if len(fields) < 2 {
					continue
				}
				candidate = fields[1]
			} else {
				if strings.ContainsAny(fields[0], "/$?|") {
					continue
				}
				candidate = fields[0]
			}
		}

		d, ok := normalizeDomain(candidate)
		if !ok {
			continue
		}
		if _, skip := ignoredHostsNames[d]; skip {
			continue
		}
		if !strings.ContainsRune(d, '.') {
			continue
		}
		if _, dup := seen[d]; dup {
			continue
		}
		seen[d] = struct{}{}
		out = append(out, d)
		if len(out) >= maxDomains {
			hitLimit = true
			break
		}
	}
	if !hitLimit {
		if err := scanner.Err(); err != nil {
			return nil, err
		}
	}
	sort.Strings(out)
	return out, nil
}

func blocklistsDir(base string) string {
	return filepath.Join(base, dnsBlocklistsDir)
}

func readBlocklistMeta(base string) map[string]blocklistMetaEntry {
	meta := map[string]blocklistMetaEntry{}
	if base == "" {
		return meta
	}
	data, err := os.ReadFile(filepath.Join(blocklistsDir(base), dnsBlocklistsMetaFile))
	if err != nil {
		return meta
	}
	_ = json.Unmarshal(data, &meta)
	return meta
}

func writeBlocklistMeta(base string, meta map[string]blocklistMetaEntry) error {
	if base == "" {
		return nil
	}
	dir := blocklistsDir(base)
	if err := os.MkdirAll(dir, 0700); err != nil {
		return err
	}
	data, err := json.MarshalIndent(meta, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(filepath.Join(dir, dnsBlocklistsMetaFile), string(data)+"\n", 0600)
}

func blocklistCacheUsable(base, id string, m blocklistMetaEntry) bool {
	if base == "" || !blocklistIDPattern.MatchString(id) {
		return false
	}
	fi, err := os.Stat(filepath.Join(blocklistsDir(base), metaCacheFilename(id, m)))
	return err == nil && !fi.IsDir() && fi.Size() > 0
}

func loadCachedBlocklists(base string, sources []DNSBlocklistSource) (map[string]string, []DNSBlocklistStatus) {
	domains := map[string]string{}
	statuses := make([]DNSBlocklistStatus, 0, len(sources))
	if len(sources) == 0 {
		return domains, statuses
	}
	meta := readBlocklistMeta(base)
	dir := blocklistsDir(base)

	for _, src := range sources {
		if !blocklistIDPattern.MatchString(src.ID) {
			continue
		}
		m := meta[src.ID]
		lastErr := ""
		if m.AttemptedURL == src.URL || (m.AttemptedURL == "" && m.URL == src.URL) {
			lastErr = m.LastError
		}
		st := DNSBlocklistStatus{
			ID:                src.ID,
			Name:              src.Name,
			URL:               src.URL,
			Enabled:           src.Enabled,
			DomainCount:       m.DomainCount,
			LastUpdatedMillis: m.LastUpdatedMillis,
			LastError:         lastErr,
		}
		if m.URL != src.URL {
			st.DomainCount = 0
			st.LastUpdatedMillis = 0
			statuses = append(statuses, st)
			continue
		}
		if src.Enabled && base != "" && len(domains) < maxTotalBlocklistDomains {
			filePath := filepath.Join(dir, metaCacheFilename(src.ID, m))
			if f, err := os.Open(filePath); err == nil {
				scanner := bufio.NewScanner(f)
				count := 0
				for scanner.Scan() {
					d := strings.TrimSpace(scanner.Text())
					if d == "" {
						continue
					}
					count++
					if _, exists := domains[d]; !exists && len(domains) < maxTotalBlocklistDomains {
						domains[d] = "list:" + src.ID
					}
				}
				_ = f.Close()
				st.DomainCount = count
			} else if st.DomainCount > 0 {
				st.DomainCount = 0
			}
		}
		statuses = append(statuses, st)
	}
	return domains, statuses
}

func blocklistNeedsRefresh(src DNSBlocklistSource, m blocklistMetaEntry, base string, now time.Time, force bool) bool {
	if !src.Enabled {
		return false
	}
	if force {
		return true
	}
	if m.AttemptedURL == src.URL && m.LastAttemptMillis > 0 && m.LastError != "" &&
		now.Sub(time.UnixMilli(m.LastAttemptMillis)) < blocklistAttemptBackoff {
		return false
	}
	if m.URL != src.URL || m.LastUpdatedMillis <= 0 {
		return true
	}
	if base != "" && !blocklistCacheUsable(base, src.ID, m) {
		return true
	}
	last := time.UnixMilli(m.LastUpdatedMillis)
	return now.Sub(last) >= blocklistRefreshInterval
}

func hasStaleBlocklistFiles(base string, sources []DNSBlocklistSource) bool {
	if base == "" {
		return false
	}
	dir := blocklistsDir(base)
	activeIDs := map[string]struct{}{}
	for _, src := range sources {
		if blocklistIDPattern.MatchString(src.ID) {
			activeIDs[src.ID] = struct{}{}
		}
	}
	if len(activeIDs) == 0 {
		if _, err := os.Stat(filepath.Join(dir, dnsBlocklistsMetaFile)); err == nil {
			return true
		}
	}
	meta := readBlocklistMeta(base)
	keepFiles := map[string]struct{}{}
	for id, m := range meta {
		if _, keep := activeIDs[id]; !keep {
			return true
		}
		keepFiles[metaCacheFilename(id, m)] = struct{}{}
	}
	entries, err := os.ReadDir(dir)
	if err != nil {
		return false
	}
	for _, entry := range entries {
		if entry.IsDir() || !strings.HasSuffix(entry.Name(), ".txt") {
			continue
		}
		if _, keep := keepFiles[entry.Name()]; !keep {
			return true
		}
	}
	return false
}

func pruneBlocklistEntries(base string, meta map[string]blocklistMetaEntry, activeIDs map[string]struct{}) (changed bool, metaDirty bool, errs []string) {
	dir := blocklistsDir(base)
	keepFiles := map[string]struct{}{}
	for id, m := range meta {
		if _, keep := activeIDs[id]; !keep {
			fname := metaCacheFilename(id, m)
			if remErr := os.Remove(filepath.Join(dir, fname)); remErr != nil && !os.IsNotExist(remErr) {
				errs = append(errs, id+": remove cache: "+remErr.Error())
				keepFiles[fname] = struct{}{}
				continue
			}
			delete(meta, id)
			metaDirty = true
			changed = true
			continue
		}
		keepFiles[metaCacheFilename(id, m)] = struct{}{}
	}
	if entries, err := os.ReadDir(dir); err == nil {
		for _, entry := range entries {
			if entry.IsDir() || !strings.HasSuffix(entry.Name(), ".txt") {
				continue
			}
			if _, keep := keepFiles[entry.Name()]; !keep {
				if remErr := os.Remove(filepath.Join(dir, entry.Name())); remErr != nil && !os.IsNotExist(remErr) {
					errs = append(errs, entry.Name()+": remove cache: "+remErr.Error())
				} else if remErr == nil {
					changed = true
				}
			}
		}
	} else if !os.IsNotExist(err) {
		errs = append(errs, "blocklist dir: "+err.Error())
	}
	return changed, metaDirty, errs
}

func pruneRemovedBlocklists(base string, sources []DNSBlocklistSource) (changed bool, errs []string) {
	if base == "" {
		return false, nil
	}
	dir := blocklistsDir(base)
	meta := readBlocklistMeta(base)
	activeIDs := map[string]struct{}{}
	for _, src := range sources {
		if blocklistIDPattern.MatchString(src.ID) {
			activeIDs[src.ID] = struct{}{}
		}
	}
	changed, metaDirty, errs := pruneBlocklistEntries(base, meta, activeIDs)
	if len(activeIDs) == 0 && len(meta) == 0 {
		if remErr := os.Remove(filepath.Join(dir, dnsBlocklistsMetaFile)); remErr != nil && !os.IsNotExist(remErr) {
			errs = append(errs, "metadata: "+remErr.Error())
		} else if remErr == nil {
			changed = true
		}
		return changed, errs
	}
	if metaDirty {
		if wErr := writeBlocklistMeta(base, meta); wErr != nil {
			errs = append(errs, "metadata: "+wErr.Error())
		}
	}
	return changed, errs
}

func refreshBlocklists(ctx context.Context, base string, client *http.Client, sources []DNSBlocklistSource, force bool, activeSourcesFn func() ([]DNSBlocklistSource, bool), pruneLockFn func(func())) (changed bool, statuses []DNSBlocklistStatus, errs []string) {
	if base == "" {
		_, st := loadCachedBlocklists(base, sources)
		return false, st, nil
	}
	dir := blocklistsDir(base)
	meta := readBlocklistMeta(base)
	origFiles := map[string]struct{}{}
	for id, m := range meta {
		if blocklistCacheUsable(base, id, m) {
			origFiles[metaCacheFilename(id, m)] = struct{}{}
		}
	}
	if len(sources) == 0 && len(meta) == 0 && !hasStaleBlocklistFiles(base, sources) {
		return false, nil, nil
	}
	if err := os.MkdirAll(dir, 0700); err != nil {
		return false, nil, []string{err.Error()}
	}
	now := time.Now()
	metaDirty := false
	var writtenNewFiles []string
	var obsoleteOldFiles []string

	recordFailure := func(id, attemptedURL, msg string) {
		entry := meta[id]
		entry.AttemptedURL = attemptedURL
		entry.LastAttemptMillis = now.UnixMilli()
		entry.LastError = msg
		meta[id] = entry
		metaDirty = true
	}

	doFetch := func(urlStr, ifNoneMatch string) (*http.Response, error) {
		req, reqErr := http.NewRequestWithContext(ctx, http.MethodGet, urlStr, nil)
		if reqErr != nil {
			return nil, reqErr
		}
		req.Header.Set("User-Agent", "PocketRouter/0.8 (+https://github.com/Enki013/pocket-router)")
		if ifNoneMatch != "" {
			req.Header.Set("If-None-Match", ifNoneMatch)
		}
		return client.Do(req)
	}

	for _, src := range sources {
		if !blocklistIDPattern.MatchString(src.ID) {
			continue
		}
		m := meta[src.ID]
		if !blocklistNeedsRefresh(src, m, base, now, force) {
			continue
		}
		if _, vErr := validateBlocklistURL(src.URL); vErr != nil {
			recordFailure(src.ID, src.URL, vErr.Error())
			errs = append(errs, src.Name+": "+vErr.Error())
			continue
		}

		cacheUsable := blocklistCacheUsable(base, src.ID, m)
		etag := ""
		if !force && m.URL == src.URL && m.ETag != "" && cacheUsable {
			etag = m.ETag
		}

		resp, doErr := doFetch(src.URL, etag)
		if doErr != nil {
			recordFailure(src.ID, src.URL, doErr.Error())
			errs = append(errs, src.Name+": "+doErr.Error())
			continue
		}
		if resp.StatusCode == http.StatusNotModified {
			_ = resp.Body.Close()
			if m.URL == src.URL && cacheUsable {
				m.LastUpdatedMillis = now.UnixMilli()
				m.AttemptedURL = src.URL
				m.LastAttemptMillis = now.UnixMilli()
				m.LastError = ""
				meta[src.ID] = m
				metaDirty = true
				continue
			}
			// Cache is missing/unusable despite 304; retry once unconditionally.
			resp, doErr = doFetch(src.URL, "")
			if doErr != nil {
				recordFailure(src.ID, src.URL, doErr.Error())
				errs = append(errs, src.Name+": "+doErr.Error())
				continue
			}
		}
		if resp.StatusCode != http.StatusOK {
			_ = resp.Body.Close()
			msg := fmt.Sprintf("HTTP %d", resp.StatusCode)
			recordFailure(src.ID, src.URL, msg)
			errs = append(errs, src.Name+": "+msg)
			continue
		}

		limited := io.LimitReader(resp.Body, maxBlocklistDownloadBytes+1)
		data, readErr := io.ReadAll(limited)
		_ = resp.Body.Close()
		if readErr != nil {
			recordFailure(src.ID, src.URL, readErr.Error())
			errs = append(errs, src.Name+": "+readErr.Error())
			continue
		}
		if len(data) > maxBlocklistDownloadBytes {
			msg := "blocklist exceeds 8 MiB limit"
			recordFailure(src.ID, src.URL, msg)
			errs = append(errs, src.Name+": "+msg)
			continue
		}

		parsed, parseErr := parseBlocklistReader(strings.NewReader(string(data)), maxDomainsPerBlocklist)
		if parseErr != nil {
			msg := "failed to parse list: " + parseErr.Error()
			recordFailure(src.ID, src.URL, msg)
			errs = append(errs, src.Name+": "+msg)
			continue
		}
		if len(parsed) == 0 {
			msg := "no valid domains found in list"
			recordFailure(src.ID, src.URL, msg)
			errs = append(errs, src.Name+": "+msg)
			continue
		}
		body := strings.Join(parsed, "\n") + "\n"
		newFile := blocklistCacheFilename(src.ID, src.URL, body)
		oldFile := metaCacheFilename(src.ID, m)
		wasUsable := blocklistCacheUsable(base, src.ID, m)
		if newFile != oldFile || !wasUsable {
			if err := atomicWrite(filepath.Join(dir, newFile), body, 0600); err != nil {
				recordFailure(src.ID, src.URL, err.Error())
				errs = append(errs, src.Name+": "+err.Error())
				continue
			}
			writtenNewFiles = append(writtenNewFiles, newFile)
		}
		if newFile != oldFile && m.URL != "" {
			obsoleteOldFiles = append(obsoleteOldFiles, oldFile)
		}
		meta[src.ID] = blocklistMetaEntry{
			URL:               src.URL,
			File:              newFile,
			DomainCount:       len(parsed),
			LastUpdatedMillis: now.UnixMilli(),
			LastError:         "",
			ETag:              strings.TrimSpace(resp.Header.Get("ETag")),
			AttemptedURL:      src.URL,
			LastAttemptMillis: now.UnixMilli(),
		}
		metaDirty = true
		changed = true
	}

	// Commit metadata and prune superseded/removed cache files under pruneLockFn
	// so Sync and cache loading cannot observe a half-pruned cache.
	runFinalize := func() {
		pruneSources := sources
		if activeSourcesFn != nil {
			active, ok := activeSourcesFn()
			if !ok || blocklistIdentitySig(active) != blocklistIdentitySig(sources) {
				for _, f := range writtenNewFiles {
					if _, existed := origFiles[f]; !existed {
						_ = os.Remove(filepath.Join(dir, f))
					}
				}
				changed = false
				if ok {
					_, _ = pruneRemovedBlocklists(base, active)
					_, statuses = loadCachedBlocklists(base, active)
				} else {
					statuses = nil
				}
				return
			}
			pruneSources = active
		}
		pruneActiveIDs := map[string]struct{}{}
		for _, src := range pruneSources {
			if blocklistIDPattern.MatchString(src.ID) {
				pruneActiveIDs[src.ID] = struct{}{}
			}
		}
		metaCommitted := true
		if len(pruneActiveIDs) == 0 && len(meta) == 0 {
			if remErr := os.Remove(filepath.Join(dir, dnsBlocklistsMetaFile)); remErr != nil && !os.IsNotExist(remErr) {
				errs = append(errs, "metadata: "+remErr.Error())
				metaCommitted = false
			}
		} else if metaDirty {
			if wErr := writeBlocklistMeta(base, meta); wErr != nil {
				errs = append(errs, "metadata: "+wErr.Error())
				metaCommitted = false
			}
		}

		if !metaCommitted {
			// Roll back newly written content-addressed replacement files so the previously
			// committed cache file and metadata stay consistent on disk.
			for _, f := range writtenNewFiles {
				if _, existed := origFiles[f]; !existed {
					_ = os.Remove(filepath.Join(dir, f))
				}
			}
			changed = false
			_, statuses = loadCachedBlocklists(base, sources)
			return
		}

		// Delete superseded cache files only after metadata has been committed cleanly.
		for _, f := range obsoleteOldFiles {
			_ = os.Remove(filepath.Join(dir, f))
		}
		pruneChanged, pruneDirty, pruneErrs := pruneBlocklistEntries(base, meta, pruneActiveIDs)
		if pruneChanged {
			changed = true
		}
		errs = append(errs, pruneErrs...)
		if len(pruneActiveIDs) == 0 && len(meta) == 0 {
			if remErr := os.Remove(filepath.Join(dir, dnsBlocklistsMetaFile)); remErr != nil && !os.IsNotExist(remErr) {
				errs = append(errs, "metadata: "+remErr.Error())
			}
		} else if pruneDirty {
			if wErr := writeBlocklistMeta(base, meta); wErr != nil {
				errs = append(errs, "metadata: "+wErr.Error())
			}
		}
		_, statuses = loadCachedBlocklists(base, sources)
	}
	if pruneLockFn != nil {
		pruneLockFn(runFinalize)
	} else {
		runFinalize()
	}
	return changed, statuses, errs
}
