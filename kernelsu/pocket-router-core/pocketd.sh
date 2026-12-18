#!/system/bin/sh
# pocketd'yi çalıştırır, kapanırsa yeniden başlatır. Tekrar çağrılması güvenlidir.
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
CHILD=
trap 'rm -f "$PIDFILE"' EXIT
trap '[ -n "$CHILD" ] && kill "$CHILD" 2>/dev/null; exit 0' INT TERM
DELAY=2
while [ ! -e "$MODDIR/disable" ] && [ ! -e "$MODDIR/remove" ]; do
  START=$(date +%s)
  "$MODDIR/bin/pocketd" -base "$BASE" -module "$MODDIR" </dev/null >/dev/null 2>"$BASE/pocketd.err" &
  CHILD=$!
  wait "$CHILD"
  # Hemen çöküyorsa bekleme süresini artır; bir dakikadan uzun çalıştıysa sıfırla.
  if [ $(($(date +%s) - START)) -gt 60 ]; then DELAY=2; fi
  sleep "$DELAY"
  [ "$DELAY" -lt 60 ] && DELAY=$((DELAY * 2))
done
