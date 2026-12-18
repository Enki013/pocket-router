set_perm "$MODPATH/bin/pocketd" 0 0 0755
set_perm "$MODPATH/bin/pocket_ttl" 0 0 0755
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/pocketd.sh" 0 0 0755
if [ "$ARCH" != "arm64" ]; then
  abort "Pocket Router yalnızca arm64 cihazları destekler."
fi
