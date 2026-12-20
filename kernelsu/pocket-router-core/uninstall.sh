#!/system/bin/sh
BASE=/data/adb/pocket-router
PATH="/data/adb/ksu/bin:/data/adb/ap/bin:/data/adb/magisk:$PATH"
export PATH

stop_by_pidfile() {
  PIDFILE=$1
  [ -r "$PIDFILE" ] || return 0
  PID=$(cat "$PIDFILE" 2>/dev/null | tr -d '[:space:]')
  case "$PID" in
    ''|*[!0-9]*) ;;
    *)
      if [ -r "/proc/$PID/cmdline" ] && tr '\000' ' ' < "/proc/$PID/cmdline" | grep -qi "pocket"; then
        kill "$PID" 2>/dev/null || true
      fi
      ;;
  esac
  rm -f "$PIDFILE"
}

stop_by_pidfile "$BASE/pocketd.supervisor.pid"
stop_by_pidfile "$BASE/quota.pid"
stop_by_pidfile "$BASE/ttl.pid"

for BIN in pocketd pocket_ttl; do
  for PID in $(pidof "$BIN" 2>/dev/null || true); do
    if [ -r "/proc/$PID/cmdline" ] && tr '\000' ' ' < "/proc/$PID/cmdline" | grep -qi "pocket"; then
      kill "$PID" 2>/dev/null || true
    fi
  done
done

cleanup_chain() {
  TOOL=$1
  TABLE=$2
  CHAIN=$3
  PARENT=$4
  if [ -n "$PARENT" ]; then
    while "$TOOL" -w 2 -t "$TABLE" -C "$PARENT" -j "$CHAIN" 2>/dev/null; do
      "$TOOL" -w 2 -t "$TABLE" -D "$PARENT" -j "$CHAIN" 2>/dev/null || break
    done
  fi
  "$TOOL" -w 2 -t "$TABLE" -F "$CHAIN" 2>/dev/null || true
  "$TOOL" -w 2 -t "$TABLE" -X "$CHAIN" 2>/dev/null || true
}

for TOOL in iptables ip6tables; do
  command -v "$TOOL" >/dev/null 2>&1 || continue
  cleanup_chain "$TOOL" nat PR_DNS PREROUTING
  cleanup_chain "$TOOL" filter PR_DNS_GUARD FORWARD
  cleanup_chain "$TOOL" filter PR_LAN_FWD FORWARD
  cleanup_chain "$TOOL" filter PR_LAN_INPUT INPUT
  cleanup_chain "$TOOL" filter PR_GLOBAL_QUOTA FORWARD
  cleanup_chain "$TOOL" filter PR_GLOBAL_QUOTA INPUT
  cleanup_chain "$TOOL" filter PR_GLOBAL_QUOTA OUTPUT
  cleanup_chain "$TOOL" filter PR_BLOCK_MAC FORWARD
  cleanup_chain "$TOOL" filter PR_BLOCK_MAC INPUT
  cleanup_chain "$TOOL" filter PR_BLOCK_MAC OUTPUT
  cleanup_chain "$TOOL" mangle PR_TTL_V4 POSTROUTING
  cleanup_chain "$TOOL" mangle PR_TTL_V6 POSTROUTING
  cleanup_chain "$TOOL" mangle PR_TTL_CLIENTS_V4 POSTROUTING
  cleanup_chain "$TOOL" mangle PR_TTL_CLIENTS_V6 POSTROUTING
  cleanup_chain "$TOOL" mangle PR_QOS FORWARD
  cleanup_chain "$TOOL" filter PR_VPN_FWD FORWARD
  cleanup_chain "$TOOL" nat PR_VPN_NAT POSTROUTING
  cleanup_chain "$TOOL" filter PR_WAN_FWD FORWARD
  cleanup_chain "$TOOL" nat PR_WAN_NAT POSTROUTING
  cleanup_chain "$TOOL" nat PR_PF_DNAT PREROUTING
  cleanup_chain "$TOOL" filter PR_PF_FWD FORWARD
done

if command -v ip >/dev/null 2>&1; then
  for PREF in 20400 20490 20500 20700; do
    I=0
    while [ "$I" -lt 16 ] && ip -4 rule show 2>/dev/null | grep -q "^${PREF}:"; do
      ip -4 rule del pref "$PREF" 2>/dev/null || break
      I=$((I + 1))
    done
  done
  ip -4 route flush table 190 2>/dev/null || true
  ip -4 route flush table 191 2>/dev/null || true
  ip -4 route flush table 192 2>/dev/null || true
fi

if command -v tc >/dev/null 2>&1; then
  for IFACE in ap0 wlan1 wlan2 swlan0 softap0; do
    if tc qdisc show dev "$IFACE" 2>/dev/null | grep -q "clsact"; then
      tc qdisc del dev "$IFACE" clsact 2>/dev/null || true
    fi
  done
fi
