package main

import (
	"net"
	"strings"
)

// DNSSafeSearchConfig enforces provider-level SafeSearch VIPs via DNS rewriting.
type DNSSafeSearchConfig struct {
	Enabled     bool   `json:"enabled"`
	Google      bool   `json:"google"`
	YouTube     bool   `json:"youtube"`
	Bing        bool   `json:"bing"`
	YouTubeMode string `json:"youtubeMode,omitempty"` // "strict" | "moderate"
}

type safeSearchTarget struct {
	v4     net.IP
	v6     net.IP
	reason string
}

var (
	googleSafeSearchV4   = net.ParseIP("216.239.38.120").To4()
	googleSafeSearchV6   = net.ParseIP("2001:4860:4802:32::78").To16()
	youtubeModerateV4    = net.ParseIP("216.239.38.119").To4()
	youtubeModerateV6    = net.ParseIP("2001:4860:4802:32::77").To16()
	bingSafeSearchV4     = net.ParseIP("204.79.197.220").To4()

	safeSearchGoogleDomains = []string{
		"google.com", "www.google.com",
		"google.com.tr", "www.google.com.tr",
		"google.co.uk", "www.google.co.uk",
		"google.de", "www.google.de",
		"google.fr", "www.google.fr",
		"google.es", "www.google.es",
		"google.it", "www.google.it",
		"google.ca", "www.google.ca",
		"google.com.au", "www.google.com.au",
		"google.co.jp", "www.google.co.jp",
		"google.com.br", "www.google.com.br",
		"google.nl", "www.google.nl",
		"google.pl", "www.google.pl",
		"google.ru", "www.google.ru",
		"google.co.in", "www.google.co.in",
	}

	safeSearchYouTubeDomains = []string{
		"www.youtube.com",
		"m.youtube.com",
		"youtubei.googleapis.com",
		"youtube.googleapis.com",
		"www.youtube-nocookie.com",
	}

	safeSearchBingDomains = []string{
		"www.bing.com",
		"bing.com",
	}
)

func normalizeSafeSearchConfig(cfg DNSSafeSearchConfig) DNSSafeSearchConfig {
	mode := strings.ToLower(strings.TrimSpace(cfg.YouTubeMode))
	if mode != "moderate" {
		mode = "strict"
	}
	out := DNSSafeSearchConfig{
		Enabled:     cfg.Enabled,
		Google:      cfg.Google,
		YouTube:     cfg.YouTube,
		Bing:        cfg.Bing,
		YouTubeMode: mode,
	}
	if out.Enabled && !out.Google && !out.YouTube && !out.Bing {
		out.Google = true
		out.YouTube = true
		out.Bing = true
	}
	return out
}

func buildSafeSearchMap(cfg DNSSafeSearchConfig, forceAll bool) map[string]safeSearchTarget {
	out := make(map[string]safeSearchTarget, len(safeSearchGoogleDomains)+len(safeSearchYouTubeDomains)+len(safeSearchBingDomains))
	useGoogle := forceAll || cfg.Google
	useYouTube := forceAll || cfg.YouTube
	useBing := forceAll || cfg.Bing
	if !useGoogle && !useYouTube && !useBing {
		return out
	}
	if useGoogle {
		t := safeSearchTarget{v4: googleSafeSearchV4, v6: googleSafeSearchV6, reason: "safesearch:google"}
		for _, d := range safeSearchGoogleDomains {
			out[d] = t
		}
	}
	if useYouTube {
		t := safeSearchTarget{v4: googleSafeSearchV4, v6: googleSafeSearchV6, reason: "safesearch:youtube"}
		if cfg.YouTubeMode == "moderate" {
			t.v4 = youtubeModerateV4
			t.v6 = youtubeModerateV6
		}
		for _, d := range safeSearchYouTubeDomains {
			out[d] = t
		}
	}
	if useBing {
		t := safeSearchTarget{v4: bingSafeSearchV4, v6: nil, reason: "safesearch:bing"}
		for _, d := range safeSearchBingDomains {
			out[d] = t
		}
	}
	return out
}
