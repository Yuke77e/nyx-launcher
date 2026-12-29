#!/system/bin/sh
# Nyx draws the volume bar: the unit's own becomes invisible.  "off" gives the previous one back.
S=${0%/*}; D=/data/local/tmp/noir; A=$D/QF_Framework
[ "$(id -u)" = 0 ] || { echo "À lancer en root"; exit 1; }
[ "$1" = off ] || [ -f "$S/volume.apk" ] || { echo "volume.apk manque : à fabriquer depuis l'application du poste, voir docs/installer.md"; exit 1; }
mkdir -p $D
[ -f $A.avant.apk ] || cp $A.noir.apk $A.avant.apk 2>/dev/null || cp /system/priv-app/QF_Framework/QF_Framework.apk $A.avant.apk
# a new file each time: the old one is still open behind the mount
put() { cp "$1" "$2.tmp" && chmod 644 "$2.tmp" && mv -f "$2.tmp" "$2"; }
put "$S/noir-theme.sh" $D/noir-theme.sh || exit 1
if [ "$1" = off ]; then
  put $A.avant.apk $A.noir.apk; rm -f $D/nyx-volume
else
  put "$S/volume.apk" $A.noir.apk && touch $D/nyx-volume
  appops set dev.noir.launcher SYSTEM_ALERT_WINDOW allow
fi
sh $D/noir-theme.sh on
sh $D/noir-theme.sh status
