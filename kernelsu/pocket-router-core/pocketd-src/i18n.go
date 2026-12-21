package main

import (
	"net/http"
	"strings"
)

// reqLang resolves the preferred UI language ("en" or "tr") from an HTTP request.
// Precedence: X-Lang header > ?lang= query param > Accept-Language header > "en".
func reqLang(r *http.Request) string {
	if r == nil {
		return "en"
	}
	if v := strings.TrimSpace(r.Header.Get("X-Lang")); v != "" {
		return normalizeLang(v)
	}
	if r.URL != nil {
		if v := strings.TrimSpace(r.URL.Query().Get("lang")); v != "" {
			return normalizeLang(v)
		}
	}
	if v := strings.TrimSpace(r.Header.Get("Accept-Language")); v != "" {
		return normalizeLang(v)
	}
	return "en"
}

func normalizeLang(raw string) string {
	if strings.HasPrefix(strings.ToLower(strings.TrimSpace(raw)), "tr") {
		return "tr"
	}
	return "en"
}

// trMsg returns the Turkish string when lang is "tr", otherwise the English string.
func trMsg(lang, en, tr string) string {
	if lang == "tr" {
		return tr
	}
	return en
}
