#!/system/bin/sh
# Kullanım: open.sh status | app | web-on | web-off | web-open | web | logs | logs-clear [err|audit|all]
MODDIR=${0%/*}
BASE=/data/adb/pocket-router
BIN="$MODDIR/bin/pocketd"
PKG=dev.pocketrouter
RELEASE_URL="https://github.com/Enki013/pocket-router/releases"

ensure_pocketd() {
  if [ -n "$(pidof pocketd 2>/dev/null || true)" ]; then
    return 0
  fi
  if [ -e "$MODDIR/disable" ] || [ -e "$MODDIR/remove" ]; then
    return 1
  fi
  /system/bin/sh "$MODDIR/pocketd.sh" </dev/null >/dev/null 2>&1 &
  TRY=0
  while [ "$TRY" -lt 10 ]; do
    sleep 0.3
    [ -n "$(pidof pocketd 2>/dev/null || true)" ] && return 0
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
      printf '{"ok":false,"running":false,"appInstalled":%s,"appVersion":"%s","releaseUrl":"%s","coreVersion":"%s","pocketdRunning":%s,"pocketdPid":"%s","error":"pocketd durumu okunamadı"}\n' \
        "$APP_OK" "$APP_VER" "$RELEASE_URL" "$MOD_VER" "$POCKETD_RUN" "$POCKETD_PID"
      ;;
  esac
}

cmd_app() {
  if app_installed; then
    if am start -n "$PKG/.MainActivity" 2>&1 | grep -q '^Error'; then
      echo "Pocket Router uygulaması açılamadı."; return 1
    fi
    echo "Uygulama açılıyor…"
  else
    am start -a android.intent.action.VIEW -d "$RELEASE_URL" >/dev/null 2>&1 || {
      echo "Tarayıcı açılamadı: $RELEASE_URL"; return 1
    }
    echo "Uygulama kurulu değil. İndirme sayfası (Releases) açılıyor…"
  fi
}

cmd_web_on() {
  if ! ensure_pocketd; then
    echo '{"ok":false,"error":"pocketd başlatılamadı (modül devre dışı olabilir)."}'; return 1
  fi
  "$BIN" -base "$BASE" -module "$MODDIR" -ctl web-on
}

cmd_web_off() {
  "$BIN" -base "$BASE" -module "$MODDIR" -ctl web-off
}

cmd_web_open() {
  if ! ensure_pocketd; then
    echo "pocketd başlatılamadı. Modül etkin mi?"; return 1
  fi
  URL=$("$BIN" -base "$BASE" -module "$MODDIR" -ctl web-url 2>/dev/null || true)
  if [ -z "$URL" ]; then
    "$BIN" -base "$BASE" -module "$MODDIR" -ctl web-on >/dev/null 2>&1 || true
    sleep 0.5
    URL=$("$BIN" -base "$BASE" -module "$MODDIR" -ctl web-url 2>/dev/null || true)
  fi
  if [ -z "$URL" ]; then
    echo "Web paneli adresi alınamadı."; return 1
  fi
  am start -a android.intent.action.VIEW -d "$URL" >/dev/null 2>&1 || {
    echo "Tarayıcı açılamadı: $URL"; return 1
  }
  echo "$URL açılıyor…"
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
  logs) cmd_logs ;;
  logs-clear) cmd_logs_clear "${2:-all}" ;;
  *) echo "Kullanım: $0 status|app|web-on|web-off|web-open|logs|logs-clear [err|audit|all]"; exit 2 ;;
esac
