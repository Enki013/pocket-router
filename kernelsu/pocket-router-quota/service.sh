#!/system/bin/sh
# Per-client MAC policies: iface|ipv4|mac|down_mbps|up_mbps|quota_bytes|tc_pref|blocked|period|quota_action
MODDIR=${0%/*}
BASE=/data/adb/pocket-router
CLIENTS=$BASE/clients
PIDFILE=$BASE/quota.pid
TC=/system/bin/tc
IPBIN=/system/bin/ip
mkdir -p "$CLIENTS"
chmod 700 "$BASE" "$CLIENTS"
if [ -r "$PIDFILE" ]; then
  RUN_PID=$(cat "$PIDFILE" 2>/dev/null)
  if case "$RUN_PID" in ''|*[!0-9]*) false;; *) [ -r "/proc/$RUN_PID/cmdline" ] && tr '\000' ' ' < "/proc/$RUN_PID/cmdline" | grep -Fq "$MODDIR/service.sh";; esac; then exit 0; fi
fi
echo $$ > "$PIDFILE"
chmod 600 "$PIDFILE"
trap 'rm -f "$PIDFILE"' EXIT

filter_matches() {
  echo "$1" | grep -Fq "$2" || return 1
  [ -z "$3" ] || echo "$1" | grep -Fq "$3"
}

install_drop_filter() {
  DIR=$1; IFACE=$2; PREF=$3; MAC=$4
  if [ "$DIR" = "ingress" ]; then
    MATCH_KIND="src"
  else
    MATCH_KIND="dst"
  fi
  "$TC" filter del dev "$IFACE" "$DIR" pref "$PREF" 2>/dev/null
  "$TC" filter add dev "$IFACE" "$DIR" protocol ip pref "$PREF" handle 0x5052 u32 match ether "$MATCH_KIND" "$MAC" action police rate 1kbit burst 1 conform-exceed drop/drop >/dev/null 2>&1
}

valid_mac() {
  case "$1" in
    [0-9a-fA-F][0-9a-fA-F]:[0-9a-fA-F][0-9a-fA-F]:[0-9a-fA-F][0-9a-fA-F]:[0-9a-fA-F][0-9a-fA-F]:[0-9a-fA-F][0-9a-fA-F]:[0-9a-fA-F][0-9a-fA-F]) return 0;;
    *) return 1;;
  esac
}

process_profile() {
  CONF=$1
  IFACE=$2; IP=$3; MAC=$4; DOWN=$5; UP=$6; QUOTA=$7; PREF=$8; BLOCKED=${9:-0}; PERIOD=${10:-total}; QACTION=${11:-block}
  case "$IFACE" in ''|*[!a-zA-Z0-9_.-]*) return;; esac
  case "$IP" in *.*.*.*) ;; *) return;; esac
  valid_mac "$MAC" || return
  case "$DOWN:$UP:$QUOTA:$PREF:$BLOCKED" in *[!0-9:]*|::*|:*|*:) return;; esac
  case "$BLOCKED" in 0|1) ;; *) return;; esac
  case "$PERIOD" in total|daily|weekly|monthly) ;; *) PERIOD=total;; esac
  case "$QACTION" in block|warn) ;; *) QACTION=block;; esac
  case "$PERIOD" in
    daily) NOW_KEY=$(date +%Y-%m-%d) ;;
    weekly) NOW_KEY=$(date +%G-W%V) ;;
    monthly) NOW_KEY=$(date +%Y-%m) ;;
    *) NOW_KEY=total ;;
  esac
  [ "$DOWN" -ge 0 ] 2>/dev/null && [ "$UP" -ge 0 ] 2>/dev/null && [ "$PREF" -ge 1000 ] 2>/dev/null && [ "$PREF" -le 60000 ] 2>/dev/null || return
  [ "$DOWN" -le 1000 ] 2>/dev/null && [ "$UP" -le 1000 ] 2>/dev/null || return
  MAC=$(echo "$MAC" | tr 'A-F' 'a-f')
  [ -n "$IP" ] && "$IPBIN" link show dev "$IFACE" >/dev/null 2>&1 || return
  "$TC" qdisc show dev "$IFACE" | grep -q clsact || return

  UP_FIRST=$(echo "$MAC" | awk -F: '{printf "%s%s%s%s",$1,$2,$3,$4}')
  UP_LAST=$(echo "$MAC" | awk -F: '{printf "%s%s0000",$5,$6}')
  DOWN_FIRST=$(echo "$MAC" | awk -F: '{printf "0000%s%s",$1,$2}')
  DOWN_LAST=$(echo "$MAC" | awk -F: '{printf "%s%s%s%s",$3,$4,$5,$6}')
  UP_MATCH1="match ${UP_FIRST}/ffffffff at -8"; UP_MATCH2="match ${UP_LAST}/ffff0000 at -4"
  DOWN_MATCH1="match ${DOWN_FIRST}/0000ffff at -16"; DOWN_MATCH2="match ${DOWN_LAST}/ffffffff at -12"
  STATE=${CONF%.conf}.state
  [ -r "$STATE" ] || echo "0 0 0 0 active 0 $NOW_KEY" > "$STATE"
  read -r TOTAL_DOWN TOTAL_UP PREV_DOWN PREV_UP STATUS PERIOD_BASE PERIOD_KEY < "$STATE"
  TOTAL_DOWN=${TOTAL_DOWN:-0}; TOTAL_UP=${TOTAL_UP:-0}; PREV_DOWN=${PREV_DOWN:-0}; PREV_UP=${PREV_UP:-0}; STATUS=${STATUS:-active}
  [ -n "$PERIOD_KEY" ] || PERIOD_KEY="$NOW_KEY"
  read -r TOTAL_DOWN TOTAL_UP PREV_DOWN PREV_UP PERIOD_BASE UNDER_QUOTA <<EOF
$(awk -v td="$TOTAL_DOWN" -v tu="$TOTAL_UP" -v pd="$PREV_DOWN" -v pu="$PREV_UP" -v pb="${PERIOD_BASE:-0}" -v q="$QUOTA" '
function fix32(v) {
  v = v + 0
  if (v < 0 && v >= -2147483648) return v + 4294967296
  if (v < 0) return 0
  return v
}
BEGIN {
  td = fix32(td); tu = fix32(tu); pd = fix32(pd); pu = fix32(pu); pb = fix32(pb); q = q + 0
  used = td + tu - pb
  if (used < 0) used = 0
  under = (q == 0 || used < q) ? 1 : 0
  printf "%.0f %.0f %.0f %.0f %.0f %d\n", td, tu, pd, pu, pb, under
}')
EOF
  if [ "$PERIOD" != "total" ] && [ "$PERIOD_KEY" != "$NOW_KEY" ]; then
    PERIOD_BASE=$(awk -v td="$TOTAL_DOWN" -v tu="$TOTAL_UP" 'BEGIN { printf "%.0f", td + tu }')
    PERIOD_KEY="$NOW_KEY"
    STATUS=active
    UNDER_QUOTA=1
    "$TC" filter del dev "$IFACE" ingress pref "$PREF" 2>/dev/null
    "$TC" filter del dev "$IFACE" egress pref "$PREF" 2>/dev/null
    TMP=$STATE.tmp
    echo "$TOTAL_DOWN $TOTAL_UP $PREV_DOWN $PREV_UP $STATUS $PERIOD_BASE $PERIOD_KEY" > "$TMP"
    chmod 600 "$TMP"
    mv "$TMP" "$STATE"
  fi
  INGRESS=$("$TC" filter show dev "$IFACE" ingress pref "$PREF" protocol ip 2>/dev/null)
  EGRESS=$("$TC" filter show dev "$IFACE" egress pref "$PREF" protocol ip 2>/dev/null)

  if [ "$BLOCKED" = "1" ] || { [ "$STATUS" = "exhausted" ] && [ "$QACTION" = "block" ]; }; then
    if [ "$BLOCKED" = "0" ] && [ "$STATUS" = "exhausted" ] && [ "$UNDER_QUOTA" = "1" ]; then
      STATUS=active
      "$TC" filter del dev "$IFACE" ingress pref "$PREF" 2>/dev/null
      "$TC" filter del dev "$IFACE" egress pref "$PREF" 2>/dev/null
      INGRESS=""
      EGRESS=""
    else
      if ! filter_matches "$INGRESS" "$UP_MATCH1" "$UP_MATCH2" || ! echo "$INGRESS" | grep -Fq "drop/drop"; then
        install_drop_filter ingress "$IFACE" "$PREF" "$MAC"
      fi
      if ! filter_matches "$EGRESS" "$DOWN_MATCH1" "$DOWN_MATCH2" || ! echo "$EGRESS" | grep -Fq "drop/drop"; then
        install_drop_filter egress "$IFACE" "$PREF" "$MAC"
      fi
      return
    fi
  fi

  if echo "$INGRESS" | grep -Fq "drop/drop" || echo "$EGRESS" | grep -Fq "drop/drop"; then
    "$TC" filter del dev "$IFACE" ingress pref "$PREF" 2>/dev/null
    "$TC" filter del dev "$IFACE" egress pref "$PREF" 2>/dev/null
    INGRESS=""
    EGRESS=""
  fi

  if [ -z "$INGRESS" ] && [ -z "$EGRESS" ]; then
    if [ "$UP" -gt 0 ]; then
      "$TC" filter add dev "$IFACE" ingress protocol ip pref "$PREF" handle 0x5052 u32 match ether src "$MAC" action police rate "${UP}mbit" burst 128kb drop >/dev/null 2>&1 || return
    else
      "$TC" filter add dev "$IFACE" ingress protocol ip pref "$PREF" handle 0x5052 u32 match ether src "$MAC" action police rate 1mbit burst 128kb conform-exceed ok/ok >/dev/null 2>&1 || return
    fi
    if [ "$DOWN" -gt 0 ]; then
      "$TC" filter add dev "$IFACE" egress protocol ip pref "$PREF" handle 0x5052 u32 match ether dst "$MAC" action police rate "${DOWN}mbit" burst 128kb drop >/dev/null 2>&1 || { "$TC" filter del dev "$IFACE" ingress pref "$PREF" 2>/dev/null; return; }
    else
      "$TC" filter add dev "$IFACE" egress protocol ip pref "$PREF" handle 0x5052 u32 match ether dst "$MAC" action police rate 1mbit burst 128kb conform-exceed ok/ok >/dev/null 2>&1 || { "$TC" filter del dev "$IFACE" ingress pref "$PREF" 2>/dev/null; return; }
    fi
  elif ! filter_matches "$INGRESS" "$UP_MATCH1" "$UP_MATCH2" || ! filter_matches "$EGRESS" "$DOWN_MATCH1" "$DOWN_MATCH2"; then
    INGRESS_OURS=0; EGRESS_OURS=0
    echo "$INGRESS" | grep -Eq '::52([[:space:]]|$)' && INGRESS_OURS=1
    echo "$EGRESS" | grep -Eq '::52([[:space:]]|$)' && EGRESS_OURS=1
    if { [ -z "$INGRESS" ] || [ "$INGRESS_OURS" = "1" ]; } && { [ -z "$EGRESS" ] || [ "$EGRESS_OURS" = "1" ]; }; then
      [ -z "$INGRESS" ] || "$TC" filter del dev "$IFACE" ingress pref "$PREF" 2>/dev/null
      [ -z "$EGRESS" ] || "$TC" filter del dev "$IFACE" egress pref "$PREF" 2>/dev/null
    fi
    return
  fi

  IN_NOW=$("$TC" -s filter show dev "$IFACE" ingress pref "$PREF" protocol ip 2>/dev/null | awk -v m="$UP_MATCH1" 'index($0,m){found=1} found && /Sent [0-9]+ bytes/{if(match($0,/Sent [0-9]+ bytes/)){s=substr($0,RSTART+5,RLENGTH-11); print s; exit}}')
  OUT_NOW=$("$TC" -s filter show dev "$IFACE" egress pref "$PREF" protocol ip 2>/dev/null | awk -v m="$DOWN_MATCH1" 'index($0,m){found=1} found && /Sent [0-9]+ bytes/{if(match($0,/Sent [0-9]+ bytes/)){s=substr($0,RSTART+5,RLENGTH-11); print s; exit}}')
  case "$IN_NOW:$OUT_NOW" in *[!0-9:]*|:*) return;; esac
  IN_NOW=${IN_NOW:-0}; OUT_NOW=${OUT_NOW:-0}
  read -r TOTAL_DOWN TOTAL_UP PREV_DOWN PREV_UP STATUS <<EOF
$(awk -v td="$TOTAL_DOWN" -v tu="$TOTAL_UP" -v pd="$PREV_DOWN" -v pu="$PREV_UP" -v in_now="$IN_NOW" -v out_now="$OUT_NOW" -v pb="$PERIOD_BASE" -v q="$QUOTA" '
BEGIN {
  td = td + 0; tu = tu + 0; pd = pd + 0; pu = pu + 0
  in_now = in_now + 0; out_now = out_now + 0; pb = pb + 0; q = q + 0
  tu = tu + (in_now >= pu ? (in_now - pu) : in_now)
  td = td + (out_now >= pd ? (out_now - pd) : out_now)
  used = td + tu - pb
  if (used < 0) used = 0
  st = (q > 0 && used >= q) ? "exhausted" : "active"
  printf "%.0f %.0f %.0f %.0f %s\n", td, tu, out_now, in_now, st
}')
EOF
  if [ "$STATUS" = "exhausted" ] && [ "$QACTION" = "block" ]; then
    install_drop_filter ingress "$IFACE" "$PREF" "$MAC"
    install_drop_filter egress "$IFACE" "$PREF" "$MAC"
  fi
  TMP=$STATE.tmp
  echo "$TOTAL_DOWN $TOTAL_UP $PREV_DOWN $PREV_UP $STATUS $PERIOD_BASE $PERIOD_KEY" > "$TMP"
  chmod 600 "$TMP"
  mv "$TMP" "$STATE"
}

TTL_PROBED=0
V4_BACKEND=none
V6_BACKEND=none
V4_MATCH=0
V6_MATCH=0
HELPER_BIN=$BASE/bin/pocket_ttl
TTL_PID=$BASE/ttl.pid

probe_ttl_caps() {
  [ "$TTL_PROBED" = "1" ] && return
  TTL_PROBED=1
  iptables -t mangle -F PR_TTL_PROBE 2>/dev/null || true
  iptables -t mangle -X PR_TTL_PROBE 2>/dev/null || true
  if iptables -t mangle -N PR_TTL_PROBE 2>/dev/null; then
    if iptables -t mangle -A PR_TTL_PROBE -j TTL --ttl-set 65 2>/dev/null; then
      V4_BACKEND=native
    elif iptables -t mangle -A PR_TTL_PROBE -j NFQUEUE --queue-num 60065 --queue-bypass 2>/dev/null; then
      V4_BACKEND=nfqueue
    fi
    iptables -t mangle -F PR_TTL_PROBE 2>/dev/null || true
    iptables -t mangle -A PR_TTL_PROBE -m ttl ! --ttl-eq 65 -j ACCEPT 2>/dev/null && V4_MATCH=1
    iptables -t mangle -F PR_TTL_PROBE 2>/dev/null || true
    iptables -t mangle -X PR_TTL_PROBE 2>/dev/null || true
  fi
  ip6tables -t mangle -F PR_HL_PROBE 2>/dev/null || true
  ip6tables -t mangle -X PR_HL_PROBE 2>/dev/null || true
  if ip6tables -t mangle -N PR_HL_PROBE 2>/dev/null; then
    if ip6tables -t mangle -A PR_HL_PROBE -j HL --hl-set 65 2>/dev/null; then
      V6_BACKEND=native
    elif ip6tables -t mangle -A PR_HL_PROBE -j NFQUEUE --queue-num 60065 --queue-bypass 2>/dev/null; then
      V6_BACKEND=nfqueue
    fi
    ip6tables -t mangle -F PR_HL_PROBE 2>/dev/null || true
    ip6tables -t mangle -A PR_HL_PROBE -m hl ! --hl-eq 65 -j ACCEPT 2>/dev/null && V6_MATCH=1
    ip6tables -t mangle -F PR_HL_PROBE 2>/dev/null || true
    ip6tables -t mangle -X PR_HL_PROBE 2>/dev/null || true
  fi
}

sync_ttl() {
  TTL_CONF=$BASE/ttl.conf
  TTL_CLIENTS=$BASE/ttl_clients.conf
  [ -r "$TTL_CONF" ] || [ -r "$TTL_CLIENTS" ] || return
  V4_EN=0; V4_TTL=65; V6_EN=0; V6_HL=65; TTL_IFACE=""
  [ -r "$TTL_CONF" ] && IFS='|' read -r V4_EN V4_TTL V6_EN V6_HL TTL_IFACE < "$TTL_CONF"
  case "$TTL_IFACE" in ''|*[!a-zA-Z0-9_.-]*) return;; esac
  "$IPBIN" link show dev "$TTL_IFACE" >/dev/null 2>&1 || return
  probe_ttl_caps

  NEED_V4=0; NEED_V6=0; QUEUES=""
  if [ "$V4_EN" = "1" ] && [ "$V4_BACKEND" != "none" ]; then
    NEED_V4=1
    [ "$V4_BACKEND" = "nfqueue" ] && QUEUES="$QUEUES $((60000 + V4_TTL))"
  fi
  if [ "$V6_EN" = "1" ] && [ "$V6_BACKEND" != "none" ]; then
    NEED_V6=1
    [ "$V6_BACKEND" = "nfqueue" ] && QUEUES="$QUEUES $((60000 + V6_HL))"
  fi
  if [ -r "$TTL_CLIENTS" ]; then
    while IFS='|' read -r CMAC C4M C4V C6M C6V; do
      valid_mac "$CMAC" || continue
      if [ "$C4M" = "custom" ] && [ "$V4_BACKEND" != "none" ]; then
        NEED_V4=1
        [ "$V4_BACKEND" = "nfqueue" ] && QUEUES="$QUEUES $((60000 + C4V))"
      fi
      if [ "$C6M" = "custom" ] && [ "$V6_BACKEND" != "none" ]; then
        NEED_V6=1
        [ "$V6_BACKEND" = "nfqueue" ] && QUEUES="$QUEUES $((60000 + C6V))"
      fi
    done < "$TTL_CLIENTS"
  fi

  [ "$NEED_V4" = "1" ] || [ "$NEED_V6" = "1" ] || return
  QUEUES=$(echo "$QUEUES" | tr ' ' '\n' | grep -E '^[0-9]+$' | sort -u | tr '\n' ' ')

  HELPER_OK=1
  if [ -n "$QUEUES" ]; then
    [ -x "$HELPER_BIN" ] || return
    TPID=""
    [ -r "$TTL_PID" ] && TPID=$(cat "$TTL_PID" 2>/dev/null)
    if [ -z "$TPID" ] || [ ! -r "/proc/$TPID/cmdline" ] || ! tr '\000' ' ' < "/proc/$TPID/cmdline" | grep -Fq 'pocket_ttl'; then
      HELPER_OK=0
    fi
  fi

  V4_OK=1; V6_OK=1
  [ "$NEED_V4" = "1" ] && ! iptables -t mangle -S FORWARD 2>/dev/null | grep -Fq -- "-j PR_TTL_FWD" && V4_OK=0
  [ "$NEED_V6" = "1" ] && ! ip6tables -t mangle -S FORWARD 2>/dev/null | grep -Fq -- "-j PR_HL_FWD" && V6_OK=0
  [ "$HELPER_OK" = "1" ] && [ "$V4_OK" = "1" ] && [ "$V6_OK" = "1" ] && return

  if [ -n "$QUEUES" ] && [ "$HELPER_OK" = "0" ]; then
    "$HELPER_BIN" --pid "$TTL_PID" $QUEUES >/dev/null 2>&1 </dev/null &
    sleep 0.2
  fi

  if [ "$NEED_V4" = "1" ] && [ "$V4_OK" = "0" ]; then
    iptables -t mangle -N PR_TTL_FWD 2>/dev/null || true
    iptables -t mangle -F PR_TTL_FWD 2>/dev/null
    if [ -r "$TTL_CLIENTS" ]; then
      while IFS='|' read -r CMAC C4M C4V C6M C6V; do
        valid_mac "$CMAC" || continue
        if [ "$C4M" = "custom" ]; then
          if [ "$V4_BACKEND" = "native" ]; then
            [ "$V4_MATCH" = "1" ] && iptables -t mangle -A PR_TTL_FWD -m mac --mac-source "$CMAC" -m ttl ! --ttl-eq "$C4V" -j TTL --ttl-set "$C4V" 2>/dev/null || iptables -t mangle -A PR_TTL_FWD -m mac --mac-source "$CMAC" -j TTL --ttl-set "$C4V" 2>/dev/null
          else
            [ "$V4_MATCH" = "1" ] && iptables -t mangle -A PR_TTL_FWD -m mac --mac-source "$CMAC" -m ttl ! --ttl-eq "$C4V" -j NFQUEUE --queue-num $((60000 + C4V)) --queue-bypass 2>/dev/null || iptables -t mangle -A PR_TTL_FWD -m mac --mac-source "$CMAC" -j NFQUEUE --queue-num $((60000 + C4V)) --queue-bypass 2>/dev/null
          fi
          iptables -t mangle -A PR_TTL_FWD -m mac --mac-source "$CMAC" -j RETURN 2>/dev/null
        elif [ "$C4M" = "bypass" ]; then
          iptables -t mangle -A PR_TTL_FWD -m mac --mac-source "$CMAC" -j RETURN 2>/dev/null
        fi
      done < "$TTL_CLIENTS"
    fi
    if [ "$V4_EN" = "1" ]; then
      if [ "$V4_BACKEND" = "native" ]; then
        [ "$V4_MATCH" = "1" ] && iptables -t mangle -A PR_TTL_FWD -m ttl ! --ttl-eq "$V4_TTL" -j TTL --ttl-set "$V4_TTL" 2>/dev/null || iptables -t mangle -A PR_TTL_FWD -j TTL --ttl-set "$V4_TTL" 2>/dev/null
      else
        [ "$V4_MATCH" = "1" ] && iptables -t mangle -A PR_TTL_FWD -m ttl ! --ttl-eq "$V4_TTL" -j NFQUEUE --queue-num $((60000 + V4_TTL)) --queue-bypass 2>/dev/null || iptables -t mangle -A PR_TTL_FWD -j NFQUEUE --queue-num $((60000 + V4_TTL)) --queue-bypass 2>/dev/null
      fi
    fi
    iptables -t mangle -A FORWARD -i "$TTL_IFACE" -j PR_TTL_FWD 2>/dev/null
  fi

  if [ "$NEED_V6" = "1" ] && [ "$V6_OK" = "0" ]; then
    ip6tables -t mangle -N PR_HL_FWD 2>/dev/null || true
    ip6tables -t mangle -F PR_HL_FWD 2>/dev/null
    if [ -r "$TTL_CLIENTS" ]; then
      while IFS='|' read -r CMAC C4M C4V C6M C6V; do
        valid_mac "$CMAC" || continue
        if [ "$C6M" = "custom" ]; then
          if [ "$V6_BACKEND" = "native" ]; then
            [ "$V6_MATCH" = "1" ] && ip6tables -t mangle -A PR_HL_FWD -m mac --mac-source "$CMAC" -m hl ! --hl-eq "$C6V" -j HL --hl-set "$C6V" 2>/dev/null || ip6tables -t mangle -A PR_HL_FWD -m mac --mac-source "$CMAC" -j HL --hl-set "$C6V" 2>/dev/null
          else
            [ "$V6_MATCH" = "1" ] && ip6tables -t mangle -A PR_HL_FWD -m mac --mac-source "$CMAC" -m hl ! --hl-eq "$C6V" -j NFQUEUE --queue-num $((60000 + C6V)) --queue-bypass 2>/dev/null || ip6tables -t mangle -A PR_HL_FWD -m mac --mac-source "$CMAC" -j NFQUEUE --queue-num $((60000 + C6V)) --queue-bypass 2>/dev/null
          fi
          ip6tables -t mangle -A PR_HL_FWD -m mac --mac-source "$CMAC" -j RETURN 2>/dev/null
        elif [ "$C6M" = "bypass" ]; then
          ip6tables -t mangle -A PR_HL_FWD -m mac --mac-source "$CMAC" -j RETURN 2>/dev/null
        fi
      done < "$TTL_CLIENTS"
    fi
    if [ "$V6_EN" = "1" ]; then
      if [ "$V6_BACKEND" = "native" ]; then
        [ "$V6_MATCH" = "1" ] && ip6tables -t mangle -A PR_HL_FWD -m hl ! --hl-eq "$V6_HL" -j HL --hl-set "$V6_HL" 2>/dev/null || ip6tables -t mangle -A PR_HL_FWD -j HL --hl-set "$V6_HL" 2>/dev/null
      else
        [ "$V6_MATCH" = "1" ] && ip6tables -t mangle -A PR_HL_FWD -m hl ! --hl-eq "$V6_HL" -j NFQUEUE --queue-num $((60000 + V6_HL)) --queue-bypass 2>/dev/null || ip6tables -t mangle -A PR_HL_FWD -j NFQUEUE --queue-num $((60000 + V6_HL)) --queue-bypass 2>/dev/null
      fi
    fi
    ip6tables -t mangle -A FORWARD -i "$TTL_IFACE" -j PR_HL_FWD 2>/dev/null
  fi
}

while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done
while true; do
  sync_ttl
  for CONF in "$CLIENTS"/*.conf; do
    [ -r "$CONF" ] || continue
    LOCK=${CONF%.conf}.lock
    WAIT=0
    while ! mkdir "$LOCK" 2>/dev/null; do
      WAIT=$((WAIT + 1))
      if [ "$WAIT" -ge 20 ]; then
        rmdir "$LOCK" 2>/dev/null
        break
      fi
      sleep 0.1
    done
    IFS='|' read -r IFACE IP MAC DOWN UP QUOTA PREF BLOCKED PERIOD QACTION < "$CONF"
    process_profile "$CONF" "$IFACE" "$IP" "$MAC" "$DOWN" "$UP" "$QUOTA" "$PREF" "$BLOCKED" "$PERIOD" "$QACTION"
    rmdir "$LOCK" 2>/dev/null
  done
  sleep 2
done
