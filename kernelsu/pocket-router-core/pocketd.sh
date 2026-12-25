#!/system/bin/sh
# Runs pocketd and restarts it if it exits. Safe to invoke multiple times.
umask 077
MODDIR=${0%/*}
BASE=/data/adb/pocket-router
PIDFILE=$BASE/pocketd.supervisor.pid
mkdir -p "$BASE"
chmod 700 "$BASE"
if [ -r "$PIDFILE" ]; then
  OLD=$(cat "$PIDFILE" 2>/dev/null)
  case "$OLD" in
    ''|*[!0-9]*) ;;
    *) [ -r "/proc/$OLD/cmdline" ] && tr '\000' ' ' < "/proc/$OLD/cmdline" | grep -Fq "$MODDIR/pocketd.sh" && exit 0 ;;
  esac
fi
echo $$ > "$PIDFILE"
chmod 600 "$PIDFILE" 2>/dev/null || true
CHILD=
trap 'rm -f "$PIDFILE"' EXIT
trap '[ -n "$CHILD" ] && kill "$CHILD" 2>/dev/null; exit 0' INT TERM
DELAY=2
while [ ! -e "$MODDIR/disable" ] && [ ! -e "$MODDIR/remove" ]; do
  START=$(date +%s)
  "$MODDIR/bin/pocketd" -base "$BASE" -module "$MODDIR" </dev/null >/dev/null 2>"$BASE/pocketd.err" &
  CHILD=$!
  chmod 600 "$BASE/pocketd.err" 2>/dev/null || true
  wait "$CHILD"
  # Back off when crashing immediately; reset delay if it ran for over a minute.
  if [ $(($(date +%s) - START)) -gt 60 ]; then DELAY=2; fi
  sleep "$DELAY"
  [ "$DELAY" -lt 60 ] && DELAY=$((DELAY * 2))
done
