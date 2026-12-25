#!/system/bin/sh
# Usage: open.sh status | app | web-on | web-off | web-open | web | hotspot-autostart-on | hotspot-autostart-off | hotspot-on | hotspot-off | logs | logs-clear [err|audit|all]
MODDIR=${0%/*}
BASE=/data/adb/pocket-router
BIN="$MODDIR/bin/pocketd"
PKG=dev.pocketrouter
RELEASE_URL="https://github.com/Enki013/pocket-router/releases"

is_tr() {
  LOC=$(getprop persist.sys.locale 2>/dev/null || true)
  [ -z "$LOC" ] && LOC=$(getprop ro.product.locale 2>/dev/null || true)
  case "$LOC" in
    tr*|TR*) return 0 ;;
    *) return 1 ;;
  esac
}

msg() {
  if is_tr; then printf '%s\n' "$2"; else printf '%s\n' "$1"; fi
}

ensure_pocketd() {
  if "$BIN" -base "$BASE" -module "$MODDIR" -ctl health >/dev/null 2>&1; then
    return 0
  fi
  if [ -e "$MODDIR/disable" ] || [ -e "$MODDIR/remove" ]; then
    return 1
  fi
  if [ -z "$(pidof pocketd 2>/dev/null || true)" ]; then
    /system/bin/sh "$MODDIR/pocketd.sh" </dev/null >/dev/null 2>&1 &
  fi
  TRY=0
  while [ "$TRY" -lt 20 ]; do
    sleep 0.3
    "$BIN" -base "$BASE" -module "$MODDIR" -ctl health >/dev/null 2>&1 && return 0
    TRY=$((TRY + 1))
  done
  return 1
}

app_installed() {
  pm path "$PKG" >/dev/null 2>&1
}

app_version() {
  dumpsys package "$PKG" 2>/dev/null | sed -n 's/.*versionName=\([^ ]*\).*/\1/p' | head -n 1
}

cmd_status() {
  APP_OK=false
  APP_VER=""
  if app_installed; then
    APP_OK=true
    APP_VER=$(app_version | tr -d '"\r\n\\')
  fi
  MOD_VER=$(sed -n 's/^version=//p' "$MODDIR/module.prop" 2>/dev/null | head -n 1 | tr -d '"\r\n\\')
  POCKETD_PID=$(pidof pocketd 2>/dev/null | awk '{print $1}' || true)
  POCKETD_RUN=false
  [ -n "$POCKETD_PID" ] && POCKETD_RUN=true
  CTL_JSON=$("$BIN" -base "$BASE" -module "$MODDIR" -ctl status 2>/dev/null || true)
  case "$CTL_JSON" in
    \{*\})
      PREFIX=${CTL_JSON%\}}
      printf '%s,"appInstalled":%s,"appVersion":"%s","releaseUrl":"%s","coreVersion":"%s","pocketdRunning":%s,"pocketdPid":"%s"}\n' \
        "$PREFIX" "$APP_OK" "$APP_VER" "$RELEASE_URL" "$MOD_VER" "$POCKETD_RUN" "$POCKETD_PID"
      ;;
    *)
      if is_tr; then
        ERR_MSG="pocketd durumu okunamadı"
      else
        ERR_MSG="Could not read pocketd status"
      fi
      printf '{"ok":false,"running":false,"appInstalled":%s,"appVersion":"%s","releaseUrl":"%s","coreVersion":"%s","pocketdRunning":%s,"pocketdPid":"%s","error":"%s"}\n' \
        "$APP_OK" "$APP_VER" "$RELEASE_URL" "$MOD_VER" "$POCKETD_RUN" "$POCKETD_PID" "$ERR_MSG"
      ;;
  esac
}

cmd_app() {
  if app_installed; then
    if am start -n "$PKG/.MainActivity" 2>&1 | grep -q '^Error'; then
      msg "Failed to launch the Pocket Router app." "Pocket Router uygulaması açılamadı."; return 1
    fi
    msg "Opening app…" "Uygulama açılıyor…"
  else
    am start -a android.intent.action.VIEW -d "$RELEASE_URL" >/dev/null 2>&1 || {
      msg "Could not open browser: $RELEASE_URL" "Tarayıcı açılamadı: $RELEASE_URL"; return 1
    }
    msg "App is not installed. Opening the Releases page…" "Uygulama kurulu değil. İndirme sayfası (Releases) açılıyor…"
  fi
}

cmd_web_on() {
  if ! ensure_pocketd; then
    if is_tr; then
      echo '{"ok":false,"error":"pocketd başlatılamadı (modül devre dışı olabilir)."}'
    else
      echo '{"ok":false,"error":"Could not start pocketd (module may be disabled)."}'
    fi
    return 1
  fi
  "$BIN" -base "$BASE" -module "$MODDIR" -ctl web-on
}

cmd_web_off() {
  "$BIN" -base "$BASE" -module "$MODDIR" -ctl web-off
}

cmd_web_open() {
  if ! ensure_pocketd; then
    msg "Could not start pocketd. Is the module enabled?" "pocketd başlatılamadı. Modül etkin mi?"; return 1
  fi
  URL=$("$BIN" -base "$BASE" -module "$MODDIR" -ctl web-url 2>/dev/null || true)
  if [ -z "$URL" ]; then
    "$BIN" -base "$BASE" -module "$MODDIR" -ctl web-on >/dev/null 2>&1 || true
    sleep 0.5
    URL=$("$BIN" -base "$BASE" -module "$MODDIR" -ctl web-url 2>/dev/null || true)
  fi
  if [ -z "$URL" ]; then
    msg "Could not get web panel URL." "Web paneli adresi alınamadı."; return 1
  fi
  am start -a android.intent.action.VIEW -d "$URL" >/dev/null 2>&1 || {
    msg "Could not open browser: $URL" "Tarayıcı açılamadı: $URL"; return 1
  }
  msg "Opening $URL…" "$URL açılıyor…"
}

cmd_hotspot_autostart() {
  ACTION="$1"
  "$BIN" -base "$BASE" -module "$MODDIR" -ctl "hotspot-autostart-$ACTION"
}

cmd_hotspot_toggle() {
  ACTION="$1"
  if ! ensure_pocketd; then
    if is_tr; then
      echo '{"ok":false,"error":"pocketd başlatılamadı (modül devre dışı olabilir)."}'
    else
      echo '{"ok":false,"error":"Could not start pocketd (module may be disabled)."}'
    fi
    return 1
  fi
  "$BIN" -base "$BASE" -module "$MODDIR" -ctl "hotspot-$ACTION"
}

cmd_logs() {
  "$BIN" -base "$BASE" -module "$MODDIR" -ctl logs
}

cmd_logs_clear() {
  case "${1:-all}" in
    err) "$BIN" -base "$BASE" -module "$MODDIR" -ctl logs-clear-err ;;
    audit) "$BIN" -base "$BASE" -module "$MODDIR" -ctl logs-clear-audit ;;
    *) "$BIN" -base "$BASE" -module "$MODDIR" -ctl logs-clear-all ;;
  esac
}

case "${1:-status}" in
  status) cmd_status ;;
  app) cmd_app ;;
  web-on) cmd_web_on ;;
  web-off) cmd_web_off ;;
  web-open|web) cmd_web_open ;;
  hotspot-autostart-on) cmd_hotspot_autostart on ;;
  hotspot-autostart-off) cmd_hotspot_autostart off ;;
  hotspot-on) cmd_hotspot_toggle start ;;
  hotspot-off) cmd_hotspot_toggle stop ;;
  logs) cmd_logs ;;
  logs-clear) cmd_logs_clear "${2:-all}" ;;
  *) msg "Usage: $0 status|app|web-on|web-off|web-open|hotspot-autostart-on|hotspot-autostart-off|hotspot-on|hotspot-off|logs|logs-clear [err|audit|all]" "Kullanım: $0 status|app|web-on|web-off|web-open|hotspot-autostart-on|hotspot-autostart-off|hotspot-on|hotspot-off|logs|logs-clear [err|audit|all]"; exit 2 ;;
esac
