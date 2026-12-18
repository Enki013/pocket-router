#!/system/bin/sh
MODDIR=${0%/*}
BASE=/data/adb/pocket-router
PIDFILE=$BASE/quota.pid
mkdir -p "$BASE"
chmod 700 "$BASE"

if [ -r "$PIDFILE" ]; then
  RUN_PID=$(cat "$PIDFILE" 2>/dev/null)
  case "$RUN_PID" in
    ''|*[!0-9]*) ;;
    *)
      if [ -r "/proc/$RUN_PID/cmdline" ] && tr '\000' ' ' < "/proc/$RUN_PID/cmdline" | grep -Fq "$MODDIR/service.sh"; then
        exit 0
      fi
      ;;
  esac
fi

echo $$ > "$PIDFILE"
chmod 600 "$PIDFILE"
trap 'rm -f "$PIDFILE"' EXIT
/system/bin/sh "$MODDIR/pocketd.sh"