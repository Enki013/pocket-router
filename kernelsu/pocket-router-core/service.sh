#!/system/bin/sh
umask 077
MODDIR=${0%/*}
BASE=/data/adb/pocket-router
PATH="/data/adb/ksu/bin:/data/adb/ap/bin:/data/adb/magisk:$PATH"
export PATH

[ -e "$MODDIR/disable" ] && exit 0
[ -e "$MODDIR/remove" ] && exit 0

WAIT_COUNT=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$WAIT_COUNT" -lt 30 ]; do
  sleep 2
  WAIT_COUNT=$((WAIT_COUNT + 1))
done

mkdir -p "$BASE"
chmod 700 "$BASE"

/system/bin/sh "$MODDIR/pocketd.sh" </dev/null >/dev/null 2>&1 &
