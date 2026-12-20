if [ "$ARCH" != "arm64" ]; then
  abort "Pocket Router yalnızca arm64 cihazları destekler."
fi

if [ "$KSU" = "true" ]; then
  ROOT_MGR="KernelSU ${KSU_VER:-}"
elif [ "$APATCH" = "true" ]; then
  ROOT_MGR="APatch ${APATCH_VER:-}"
elif [ -n "$MAGISK_VER_CODE" ]; then
  ROOT_MGR="Magisk ${MAGISK_VER:-}"
else
  ROOT_MGR="Bilinmiyor"
fi
ui_print "- Root yöneticisi: $ROOT_MGR"

mkdir -p /data/adb/pocket-router
chmod 700 /data/adb/pocket-router

set_perm "$MODPATH/bin/pocketd" 0 0 0755
set_perm "$MODPATH/bin/pocket_ttl" 0 0 0755
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/pocketd.sh" 0 0 0755
set_perm "$MODPATH/action.sh" 0 0 0755
set_perm "$MODPATH/uninstall.sh" 0 0 0755
set_perm "$MODPATH/open.sh" 0 0 0755
