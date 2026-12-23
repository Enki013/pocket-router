package main

import (
	"net/http"
	"strings"
)

// reqLang resolves the preferred UI language ("en", "tr", or "zh") from an HTTP request.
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
	lang := strings.ToLower(strings.TrimSpace(raw))
	if strings.HasPrefix(lang, "zh") {
		return "zh"
	}
	if strings.HasPrefix(lang, "tr") {
		return "tr"
	}
	return "en"
}

// trMsg returns the localized string for lang ("zh", "tr", otherwise English).
func trMsg(lang, en, tr, zh string) string {
	switch lang {
	case "zh":
		return zh
	case "tr":
		return tr
	default:
		return en
	}
}
