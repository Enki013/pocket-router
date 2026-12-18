#!/system/bin/sh
# Kullanım: open.sh app | web
PKG=dev.pocketrouter

open_app() {
  if am start -n "$PKG/.MainActivity" 2>&1 | grep -q '^Error'; then
    echo "Pocket Router uygulaması açılamadı. Kurulu mu?"; return 1
  fi
  echo "Uygulama açılıyor…"
}

open_web() {
  IP=
  for IFACE in ap0 wlan1 wlan2 swlan0 softap0; do
    IP=$(ip -o -4 addr show dev "$IFACE" 2>/dev/null | awk '{split($4,a,"/"); print a[1]; exit}')
    [ -n "$IP" ] && break
  done
  [ -n "$IP" ] || { echo "Önce hotspot'u aç."; return 1; }
  PORT=$(sed -n 's/.*name="listen_port" value="\([0-9]*\)".*/\1/p' \
    "/data/data/$PKG/shared_prefs/pocket_router_web_panel.xml" 2>/dev/null)
  PORT=${PORT:-8080}
  if ! netstat -ltn 2>/dev/null | grep -Fq "$IP:$PORT "; then
    echo "Web paneli kapalı. Önce uygulamadan başlat."; return 1
  fi
  am start -a android.intent.action.VIEW -d "http://$IP:$PORT" >/dev/null 2>&1 || { echo "Tarayıcı açılamadı."; return 1; }
  echo "http://$IP:$PORT açılıyor…"
}

case "$1" in
  app) open_app ;;
  web) open_web ;;
  *) echo "Kullanım: $0 app|web"; exit 2 ;;
esac
