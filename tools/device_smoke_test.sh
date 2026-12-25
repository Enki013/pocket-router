#!/bin/sh
# Read-only on-device smoke test for Pocket Router over USB ADB.
# Performs zero configuration mutations on the connected phone.
set -eu

PASS=0
WARN=0
FAIL=0
FWD_CREATED=""
TMPDIR_SMOKE=$(mktemp -d)
chmod 700 "$TMPDIR_SMOKE"
API_BODY="$TMPDIR_SMOKE/api_body"
WP_BODY="$TMPDIR_SMOKE/wp_body"

pass() { PASS=$((PASS + 1)); printf '  [PASS] %s\n' "$1"; }
warn() { WARN=$((WARN + 1)); printf '  [WARN] %s\n' "$1"; }
fail() { FAIL=$((FAIL + 1)); printf '  [FAIL] %s\n' "$1"; }
section() { printf '\n=== %s ===\n' "$1"; }

cleanup() {
  PORTS="$FWD_CREATED"
  FWD_CREATED=""
  for p in $PORTS; do
    adb forward --remove "tcp:$p" >/dev/null 2>&1 || true
  done
  rm -rf "$TMPDIR_SMOKE"
}
trap cleanup EXIT
trap 'cleanup; exit 130' INT
trap 'cleanup; exit 143' TERM

for tool in adb curl python3; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "Missing required host tool: $tool" >&2
    exit 2
  fi
done

if ! adb get-state >/dev/null 2>&1; then
  echo "No Android device connected via adb." >&2
  exit 2
fi

section "1. Device & Root"
DEV_INFO=$(adb shell 'printf "%s|%s|%s|%s\n" "$(getprop ro.product.model)" "$(getprop ro.build.version.release)" "$(getprop ro.build.version.sdk)" "$(uname -r)"' | tr -d '\r')
printf '  Device: %s\n' "$DEV_INFO"
ROOT_ID=$(adb shell 'su -c "id -u"' 2>/dev/null | tr -d '\r' || true)
if [ "$ROOT_ID" = "0" ]; then
  pass "su root access available (uid=0)"
else
  fail "su root access unavailable (got: ${ROOT_ID:-none})"
  printf '\nSummary: PASS=%d WARN=%d FAIL=%d\n' "$PASS" "$WARN" "$FAIL"
  exit 1
fi

section "2. Installed Versions"
MOD_PROP=$(adb shell 'su -c "cat /data/adb/modules/pocket_router_core/module.prop 2>/dev/null"' | tr -d '\r' || true)
MOD_VER=$(printf '%s\n' "$MOD_PROP" | sed -n 's/^version=//p' | head -n 1)
MOD_CODE=$(printf '%s\n' "$MOD_PROP" | sed -n 's/^versionCode=//p' | head -n 1)
APP_VER=$(adb shell 'dumpsys package dev.pocketrouter 2>/dev/null | grep -E "versionName=|versionCode=" | head -n 2' | tr -d '\r' | tr '\n' ' ' || true)
if [ -n "$MOD_VER" ]; then
  pass "Core module installed: v$MOD_VER (code=$MOD_CODE)"
else
  fail "Core module not found at /data/adb/modules/pocket_router_core"
fi
if [ -n "$APP_VER" ]; then
  pass "Android app installed: $(printf '%s' "$APP_VER" | sed 's/^ *//; s/  */ /g')"
else
  warn "Android app dev.pocketrouter not installed"
fi

section "3. Kernel Capabilities (/proc/config.gz)"
KCFG=$(adb shell 'su -c "zcat /proc/config.gz 2>/dev/null"' | tr -d '\r' || true)
if [ -z "$KCFG" ]; then
  warn "/proc/config.gz unreadable; skipping kernel config checks"
else
  for opt in CONFIG_NET_SCH_HTB CONFIG_NET_SCH_CAKE CONFIG_NET_SCH_FQ_CODEL CONFIG_NET_CLS_ACT CONFIG_NETFILTER_XT_TARGET_DSCP CONFIG_NETFILTER_XT_TARGET_NFQUEUE CONFIG_WIREGUARD CONFIG_NETFILTER_XT_TARGET_HL; do
    LINE=$(printf '%s\n' "$KCFG" | grep -E "^${opt}=" | head -n 1 || true)
    if [ -n "$LINE" ]; then
      pass "$LINE"
    else
      warn "$opt not enabled in kernel config"
    fi
  done
fi

section "4. Daemon & Security Posture"
PIDS=$(adb shell 'su -c "pgrep -f \"[p]ocket_router_core/bin/pocketd\""' 2>/dev/null | tr -d '\r' || true)
if [ -n "$PIDS" ]; then
  pass "pocketd running (pid: $(printf '%s' "$PIDS" | tr '\n' ' '))"
else
  fail "pocketd is not running"
fi

DIR_MODE=$(adb shell 'su -c "stat -c %a /data/adb/pocket-router"' 2>/dev/null | tr -d '\r' || true)
if [ "$DIR_MODE" = "700" ]; then
  pass "/data/adb/pocket-router mode is 700"
else
  warn "/data/adb/pocket-router mode is ${DIR_MODE:-unknown} (expected 700)"
fi

TOK_MODE=$(adb shell 'su -c "stat -c %a /data/adb/pocket-router/api.token"' 2>/dev/null | tr -d '\r' || true)
if [ "$TOK_MODE" = "600" ]; then
  pass "api.token mode is 600"
else
  fail "api.token mode is ${TOK_MODE:-unknown} (expected 600)"
fi

if WORLD_WRITABLE=$(adb shell 'su -c "find /data/adb/pocket-router -maxdepth 2 -type f -perm -002"' 2>/dev/null); then
  WORLD_WRITABLE=$(printf '%s' "$WORLD_WRITABLE" | tr -d '\r')
  if [ -z "$WORLD_WRITABLE" ]; then
    pass "No world-writable files in /data/adb/pocket-router"
  else
    warn "World-writable files found: $(printf '%s' "$WORLD_WRITABLE" | tr '\n' ' ')"
  fi
else
  warn "Could not inspect file permissions in /data/adb/pocket-router"
fi

SOCKS=$(adb shell 'su -c "ss -tlnp 2>/dev/null || netstat -tlnp 2>/dev/null"' | tr -d '\r' || true)
API_LINE=$(printf '%s\n' "$SOCKS" | grep ':47800 ' || true)
if printf '%s\n' "$API_LINE" | grep -q '127\.0\.0\.1:47800'; then
  pass "Control API bound strictly to 127.0.0.1:47800"
elif [ -n "$API_LINE" ]; then
  fail "Control API not loopback-only: $API_LINE"
else
  fail "Control API port 47800 not listening"
fi

WP_JSON=$(adb shell 'su -c "cat /data/adb/pocket-router/webpanel.json 2>/dev/null"' | tr -d '\r' || true)
WP_PORT=$(printf '%s' "$WP_JSON" | python3 -c 'import json,sys
try:
 d=json.loads(sys.stdin.read() or "{}")
 print(d.get("port",8080))
except Exception:
 print(8080)' 2>/dev/null)
WP_TLS=$(printf '%s' "$WP_JSON" | python3 -c 'import json,sys
try:
 d=json.loads(sys.stdin.read() or "{}")
 print("1" if d.get("tlsEnabled") else "0")
except Exception:
 print("0")' 2>/dev/null)
WP_LINES=$(printf '%s\n' "$SOCKS" | grep ":${WP_PORT} " || true)
if [ -z "$WP_LINES" ]; then
  warn "Web Panel port $WP_PORT not currently listening"
elif printf '%s\n' "$WP_LINES" | grep -qE '(0\.0\.0\.0|\*|\[::\]):'"$WP_PORT"; then
  fail "Web Panel bound to wildcard interface: $WP_LINES"
else
  pass "Web Panel ($WP_PORT) bound to specific address(es)"
fi

PORTAL_LINES=$(printf '%s\n' "$SOCKS" | grep ':8088 ' || true)
if [ -z "$PORTAL_LINES" ]; then
  pass "Captive Portal (:8088) not listening (inactive)"
elif printf '%s\n' "$PORTAL_LINES" | grep -qE '(0\.0\.0\.0|\*|\[::\]):8088'; then
  warn "Captive Portal (:8088) bound to wildcard interface (*:8088 / 0.0.0.0:8088)"
else
  pass "Captive Portal (:8088) bound strictly to hotspot IP"
fi

section "5. Loopback Control API Checks"
API_AUTH_CFG="$TMPDIR_SMOKE/api_auth.cfg"
TOKEN=$(adb shell 'su -c "cat /data/adb/pocket-router/api.token"' 2>/dev/null | tr -d '\r\n ' || true)
(
  umask 077
  printf 'header = "X-Pocket-Token: %s"\n' "$TOKEN" > "$API_AUTH_CFG"
)
chmod 600 "$API_AUTH_CFG"
if FWD_API_LOCAL=$(adb forward tcp:0 tcp:47800 2>/dev/null | tr -d '\r\n') && [ -n "$FWD_API_LOCAL" ]; then
  FWD_CREATED="$FWD_CREATED $FWD_API_LOCAL"
  BASE_API="http://127.0.0.1:$FWD_API_LOCAL"

  CODE=$(curl -q --noproxy '*' -sS -o "$API_BODY" -w '%{http_code}' "$BASE_API/api/health" 2>/dev/null || echo "000")
  if [ "$CODE" = "200" ] && grep -q '"ok"' "$API_BODY"; then
    pass "GET /api/health -> 200 ok"
  else
    fail "GET /api/health -> HTTP $CODE"
  fi

  CODE=$(curl -q --noproxy '*' -sS -o /dev/null -w '%{http_code}' "$BASE_API/api/alerts" 2>/dev/null || echo "000")
  if [ "$CODE" = "401" ]; then
    pass "GET /api/alerts without token -> 401"
  else
    fail "GET /api/alerts without token -> HTTP $CODE (expected 401)"
  fi

  for lang in en tr zh; do
    CODE=$(curl -q --noproxy '*' -sS -K "$API_AUTH_CFG" -H "X-Lang: $lang" -o "$API_BODY" -w '%{http_code}' "$BASE_API/api/alerts" 2>/dev/null || echo "000")
    if [ "$CODE" = "200" ] && python3 -c 'import json,sys; d=json.load(open(sys.argv[1])); assert d.get("ok") is True and isinstance(d.get("entries"), list)' "$API_BODY" 2>/dev/null; then
      pass "GET /api/alerts (X-Lang: $lang) -> 200 valid JSON"
    else
      fail "GET /api/alerts (X-Lang: $lang) -> HTTP $CODE"
    fi
  done

  for ep in /api/conntrack /api/dns/queries /api/clients/kicks; do
    CODE=$(curl -q --noproxy '*' -sS -K "$API_AUTH_CFG" -o "$API_BODY" -w '%{http_code}' "$BASE_API$ep" 2>/dev/null || echo "000")
    if [ "$CODE" = "200" ] && python3 -c 'import json,sys; json.load(open(sys.argv[1]))' "$API_BODY" 2>/dev/null; then
      pass "GET $ep -> 200 valid JSON"
    else
      fail "GET $ep -> HTTP $CODE"
    fi
  done
else
  fail "Could not set up adb forward for control API"
fi

section "6. Web Admin Panel Checks"
if [ -n "$WP_LINES" ] && FWD_WP_LOCAL=$(adb forward tcp:0 "tcp:$WP_PORT" 2>/dev/null | tr -d '\r\n') && [ -n "$FWD_WP_LOCAL" ]; then
  FWD_CREATED="$FWD_CREATED $FWD_WP_LOCAL"
  SCHEME="http"
  CURL_EXTRA=""
  if [ "$WP_TLS" = "1" ]; then
    SCHEME="https"
    CURL_EXTRA="-k"
  fi
  BASE_WP="$SCHEME://127.0.0.1:$FWD_WP_LOCAL"

  CODE=$(curl -q --noproxy '*' -sS $CURL_EXTRA -o "$WP_BODY" -w '%{http_code}' "$BASE_WP/" 2>/dev/null || echo "000")
  if [ "$CODE" = "200" ] && grep -qi '<!doctype html' "$WP_BODY"; then
    pass "GET / ($SCHEME) -> 200 HTML"
  else
    fail "GET / ($SCHEME) -> HTTP $CODE"
  fi

  CODE=$(curl -q --noproxy '*' -sS $CURL_EXTRA -o "$WP_BODY" -w '%{http_code}' "$BASE_WP/api/auth" 2>/dev/null || echo "000")
  if [ "$CODE" = "200" ] && python3 -c 'import json,sys; json.load(open(sys.argv[1]))' "$WP_BODY" 2>/dev/null; then
    pass "GET /api/auth -> 200 valid JSON"
  else
    fail "GET /api/auth -> HTTP $CODE"
  fi

  CODE=$(curl -q --noproxy '*' -sS $CURL_EXTRA -o /dev/null -w '%{http_code}' "$BASE_WP/api/state" 2>/dev/null || echo "000")
  if [ "$CODE" = "401" ]; then
    pass "GET /api/state without session -> 401"
  else
    fail "GET /api/state without session -> HTTP $CODE (expected 401)"
  fi
else
  warn "Skipping Web Panel HTTP checks (port $WP_PORT not listening)"
fi

section "7. Hotspot Status, Kernel Rules & pocketd.err"
NET_STATUS=$(adb shell 'su -c "cat /data/adb/pocket-router/network.status.json"' 2>/dev/null | tr -d '\r' || true)
if [ -n "$NET_STATUS" ]; then
  printf '%s' "$NET_STATUS" | python3 -c '
import json, sys
d = json.load(sys.stdin)
iface = d.get("interface") or "(inactive)"
print("  Hotspot iface: %s | Shaper: %s (htb=%s, cake=%s)" % (iface, d.get("shaperBackend"), d.get("shaperHtbSupported"), d.get("shaperCakeSupported")))
print("  DNS applied=%s enforce=%s filter=%s | QoS=%s fq=%s | Portal=%s (:%s)" % (d.get("dnsApplied"), d.get("dnsEnforceApplied"), d.get("dnsFilterActive"), d.get("qosApplied"), d.get("qosFairQueueApplied"), d.get("portalActive"), d.get("portalPort")))
print("  WAN: mode=%s iface=%s default=%s | WG kernel=%s active=%s" % (d.get("wanMode"), d.get("wanInterface"), d.get("wanDefaultInterface"), d.get("wgKernelSupported"), d.get("wgActive")))
' 2>/dev/null || warn "Could not parse network.status.json"
  IFACE=$(printf '%s' "$NET_STATUS" | python3 -c 'import json,sys; print(json.loads(sys.stdin.read()).get("interface",""))' 2>/dev/null || true)
  if [ -n "$IFACE" ]; then
    if QDISC_RAW=$(adb shell "su -c '/system/bin/tc qdisc show dev $IFACE'" 2>/dev/null); then
      QDISC=$(printf '%s\n' "$QDISC_RAW" | tr -d '\r' | head -n 1)
      if [ -n "$QDISC" ]; then
        pass "Root qdisc on $IFACE: $QDISC"
      else
        warn "Empty tc qdisc output on $IFACE"
      fi
    else
      warn "Could not read tc qdisc on $IFACE"
    fi
  fi
fi

if adb shell 'su -c "[ -f /data/adb/pocket-router/pocketd.err ]"' >/dev/null 2>&1; then
  if ERR_RAW=$(adb shell 'su -c "cat /data/adb/pocket-router/pocketd.err"' 2>/dev/null); then
    ERR_LOG=$(printf '%s' "$ERR_RAW" | tr -d '\r')
    if [ -z "$ERR_LOG" ]; then
      pass "pocketd.err is empty"
    else
      ERR_LINES=$(printf '%s\n' "$ERR_LOG" | grep -v 'disabled Android BPF tether offload filter' | sed '/^$/d' || true)
      if [ -z "$ERR_LINES" ]; then
        pass "pocketd.err contains only expected BPF offload notices"
      else
        warn "pocketd.err has unexpected entries:"
        printf '%s\n' "$ERR_LINES" | sed 's/^/    /'
      fi
    fi
  else
    warn "Could not read /data/adb/pocket-router/pocketd.err"
  fi
else
  warn "/data/adb/pocket-router/pocketd.err does not exist"
fi

printf '\nSummary: PASS=%d WARN=%d FAIL=%d\n' "$PASS" "$WARN" "$FAIL"
if [ "$FAIL" -gt 0 ]; then
  exit 1
fi
exit 0
