package main

import (
	"context"
	"encoding/json"
	"flag"
	"net"
	"net/http"
	"os"
	"os/signal"
	"path/filepath"
	"syscall"
	"time"
)

func main() {
	base := flag.String("base", "/data/adb/pocket-router", "persistent configuration directory")
	module := flag.String("module", ".", "KernelSU module directory")
	ctl := flag.String("ctl", "", "run a control CLI command against pocketd")
	flag.Parse()

	if *ctl != "" {
		os.Exit(runCtlCommand(*base, *module, *ctl))
	}

	if err := os.MkdirAll(filepath.Join(*base, "clients"), 0700); err != nil {
		logf("create data directory: %v", err)
		os.Exit(1)
	}
	_ = os.Chmod(*base, 0700)
	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()

	engine := newEngine(*base, *module)
	ensureConntrackAccounting()
	apiToken := readOrCreateAPIToken(*base)
	listener, err := net.Listen("tcp", "127.0.0.1:47800")
	if err != nil {
		logf("listen on 127.0.0.1:47800: %v", err)
		os.Exit(1)
	}
	server := &http.Server{
		Handler:           newAPIHandler(engine, apiToken),
		ReadHeaderTimeout: 3 * time.Second,
		IdleTimeout:       30 * time.Second,
	}
	go func() {
		if err := server.Serve(listener); err != nil && err != http.ErrServerClosed {
			logf("HTTP server stopped: %v", err)
			stop()
		}
	}()

	engine.runOnce(ctx)
	if engine.webPanel != nil && engine.webPanel.ShouldAutoStart() {
		hsIf, _ := engine.discoverHotspotState(ctx)
		if err := engine.webPanel.Start(hsIf); err != nil {
			logf("webpanel auto-start: %v", err)
		}
	}
	go engine.runBootHotspotAutoStart(ctx)
	ticker := time.NewTicker(2 * time.Second)
	defer ticker.Stop()
	for {
		select {
		case <-ctx.Done():
			engine.stopL2Guard()
			engine.stopOpenVPN()
			if engine.webPanel != nil {
				engine.webPanel.Stop()
			}
			if engine.portalServer != nil {
				engine.portalServer.Stop()
			}
			shutdownCtx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
			_ = server.Shutdown(shutdownCtx)
			cancel()
			return
		case <-ticker.C:
			engine.runOnce(ctx)
		}
	}
}

func newHealthHandler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("/api/health", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		_ = json.NewEncoder(w).Encode(map[string]string{"status": "ok"})
	})
	return mux
}
