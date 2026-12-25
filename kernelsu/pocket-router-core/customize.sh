is_tr() {
  LOC=$(getprop persist.sys.locale 2>/dev/null || true)
  [ -z "$LOC" ] && LOC=$(getprop ro.product.locale 2>/dev/null || true)
  case "$LOC" in
    tr*|TR*) return 0 ;;
    *) return 1 ;;
  esac
}

if [ "$ARCH" != "arm64" ]; then
  if is_tr; then
    abort "Pocket Router yalnızca arm64 cihazları destekler."
  else
    abort "Pocket Router supports arm64 devices only."
  fi
fi

if [ "$KSU" = "true" ]; then
  ROOT_MGR="KernelSU ${KSU_VER:-}"
elif [ "$APATCH" = "true" ]; then
  ROOT_MGR="APatch ${APATCH_VER:-}"
elif [ -n "$MAGISK_VER_CODE" ]; then
  ROOT_MGR="Magisk ${MAGISK_VER:-}"
else
  if is_tr; then ROOT_MGR="Bilinmiyor"; else ROOT_MGR="Unknown"; fi
fi
if is_tr; then
  ui_print "- Root yöneticisi: $ROOT_MGR"
else
  ui_print "- Root manager: $ROOT_MGR"
fi

mkdir -p /data/adb/pocket-router
chmod 700 /data/adb/pocket-router

set_perm "$MODPATH/bin/pocketd" 0 0 0755
set_perm "$MODPATH/bin/pocket_ttl" 0 0 0755
set_perm "$MODPATH/bin/pocket_tether.dex" 0 0 0644
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/pocketd.sh" 0 0 0755
set_perm "$MODPATH/action.sh" 0 0 0755
set_perm "$MODPATH/uninstall.sh" 0 0 0755
set_perm "$MODPATH/open.sh" 0 0 0755
