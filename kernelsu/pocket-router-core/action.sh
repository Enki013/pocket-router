#!/system/bin/sh
MODDIR=${0%/*}
BASE=/data/adb/pocket-router
PKG=dev.pocketrouter
RELEASE_URL="https://github.com/Enki013/pocket-router/releases"
PATH="/data/adb/ksu/bin:/data/adb/ap/bin:/data/adb/magisk:$PATH"
export PATH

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

MOD_VER=$(sed -n 's/^version=//p' "$MODDIR/module.prop" 2>/dev/null | head -n 1)
MOD_CODE=$(sed -n 's/^versionCode=//p' "$MODDIR/module.prop" 2>/dev/null | head -n 1)

SU_VER=$(su -v 2>/dev/null || true)
KSU_VER=$(/data/adb/ksud -V 2>/dev/null || true)
AP_VER=$(/data/adb/apd -V 2>/dev/null || true)
MAGISK_VER=$(magisk -v 2>/dev/null || true)

if [ -n "$KSU_VER" ] || echo "$SU_VER" | grep -qi "KernelSU"; then
  ROOT_MGR="KernelSU (${KSU_VER:-$SU_VER})"
elif [ -n "$AP_VER" ] || echo "$SU_VER" | grep -qi "APatch"; then
  ROOT_MGR="APatch (${AP_VER:-$SU_VER})"
elif [ -n "$MAGISK_VER" ] || echo "$SU_VER" | grep -qi "MAGISK"; then
  ROOT_MGR="Magisk (${MAGISK_VER:-$SU_VER})"
else
  if is_tr; then ROOT_MGR="${SU_VER:-Bilinmiyor}"; else ROOT_MGR="${SU_VER:-Unknown}"; fi
fi

echo "Pocket Router Core v${MOD_VER:-?} (code ${MOD_CODE:-?})"
msg "Root manager: $ROOT_MGR" "Root yöneticisi: $ROOT_MGR"

if pm path "$PKG" >/dev/null 2>&1; then
  APP_VER=$(dumpsys package "$PKG" 2>/dev/null | sed -n 's/.*versionName=\([^ ]*\).*/\1/p' | head -n 1)
  msg "App: Installed (v${APP_VER:-?})" "Uygulama: Kurulu (v${APP_VER:-?})"
else
  msg "App: Not installed ($RELEASE_URL)" "Uygulama: Kurulu değil ($RELEASE_URL)"
fi

POCKETD_PID=$(pidof pocketd 2>/dev/null | awk '{print $1}' || true)
if [ -z "$POCKETD_PID" ]; then
  if [ -e "$MODDIR/disable" ] || [ -e "$MODDIR/remove" ]; then
    msg "pocketd: Module is disabled or pending removal." "pocketd: Modül devre dışı veya kaldırılmayı bekliyor."
  else
    msg "pocketd: Not running, starting..." "pocketd: Çalışmıyor, başlatılıyor..."
    /system/bin/sh "$MODDIR/pocketd.sh" </dev/null >/dev/null 2>&1 &
    sleep 2
    POCKETD_PID=$(pidof pocketd 2>/dev/null | awk '{print $1}' || true)
  fi
fi

if [ -n "$POCKETD_PID" ]; then
  msg "pocketd: Running (PID $POCKETD_PID)" "pocketd: Çalışıyor (PID $POCKETD_PID)"
else
  msg "pocketd: Not running!" "pocketd: Çalışmıyor!"
fi

TTL_PID=$(pidof pocket_ttl 2>/dev/null | awk '{print $1}' || true)
if [ -n "$TTL_PID" ]; then
  msg "pocket_ttl: Running (PID $TTL_PID)" "pocket_ttl: Çalışıyor (PID $TTL_PID)"
else
  msg "pocket_ttl: Inactive" "pocket_ttl: Pasif"
fi

WP_URL=$("$MODDIR/bin/pocketd" -base "$BASE" -module "$MODDIR" -ctl web-url 2>/dev/null || true)
if [ -n "$WP_URL" ]; then
  msg "Web Panel: On ($WP_URL)" "Web Panel: Açık ($WP_URL)"
else
  msg "Web Panel: Off" "Web Panel: Kapalı"
fi

IP=""
HOTSPOT_IF=""
for IFACE in ap0 wlan1 wlan2 swlan0 softap0; do
  CAND=$(ip -o -4 addr show dev "$IFACE" 2>/dev/null | awk '{split($4,a,"/"); print a[1]; exit}')
  if [ -n "$CAND" ]; then
    IP=$CAND
    HOTSPOT_IF=$IFACE
    break
  fi
done
if [ -n "$IP" ]; then
  echo "Hotspot: $HOTSPOT_IF ($IP)"
else
  msg "Hotspot: No active interface found" "Hotspot: Etkin arayüz bulunamadı"
fi

ERR_SIZE=0
if [ -r "$BASE/pocketd.err" ]; then
  ERR_SIZE=$(wc -c < "$BASE/pocketd.err" | tr -d ' ')
fi
msg "pocketd.err: ${ERR_SIZE:-0} bytes" "pocketd.err: ${ERR_SIZE:-0} bayt"
if [ "${ERR_SIZE:-0}" -gt 0 ]; then
  msg "--- Recent error lines ---" "--- Son hata satırları ---"
  tail -n 15 "$BASE/pocketd.err" 2>/dev/null || true
fi
