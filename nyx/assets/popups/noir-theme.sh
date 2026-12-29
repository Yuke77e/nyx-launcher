#!/system/bin/sh
# Noir theme: mounts reskinned copies of the vendor volume/door apps over the originals.
# A reboot always undoes it.  Usage: sh noir-theme.sh on | off | status
D=/data/local/tmp/noir
FW=/system/priv-app/QF_Framework/QF_Framework.apk
VEH=$(pm path com.qf.vehicle | sed 's/package://')
FW_MD5=1d1f639388303e77220d12383c367044
VEH_MD5=3572a3da21e29fcc6e457763ab0c476f
NS="nsenter -t 1 -m --"
$NS true 2>/dev/null || NS=""

mounted() { $NS grep -q " $1 " /proc/mounts; }

restart() {
  am force-stop com.qf.vehicle
  P=$(pidof com.qf.framework)
  [ -n "$P" ] && kill $P   # persistent app: Android restarts it at once
}

apply() {  # $1 original  $2 noir copy  $3 expected md5 of original
  mounted "$1" && $NS umount -l "$1"   # refresh: always mount the current copy
  if [ "$(md5sum "$1" | cut -d' ' -f1)" != "$3" ]; then
    echo "IGNORÉ (appli mise à jour, il faut refaire le thème) : $1"; return
  fi
  # If Android restarts without a full reboot, the copy is still mounted. It has no signature, so Android only keeps
  # the app when its date is the one it knows. Otherwise QF_Framework is gone, and mcu_service with it: loop of crashes.
  $NS touch -r "$1" "$2"
  if [ "$($NS stat -c %Y "$1")" != "$($NS stat -c %Y "$2")" ]; then echo "IGNORÉ (date non copiée) : $1"; return; fi
  $NS mount -o bind "$2" "$1" && echo "actif : $1"
}

case "$1" in
  on)
    apply "$FW" $D/QF_Framework.noir.apk $FW_MD5
    # tells Nyx whether the bar of the unit is the invisible one (nyx.sh)
    setprop debug.nyx.volume 0
    mounted "$FW" && [ -f $D/nyx-volume ] && setprop debug.nyx.volume 1
    apply "$VEH" $D/qf_vehicle.noir.apk $VEH_MD5
    restart ;;
  off)
    setprop debug.nyx.volume 0
    mounted "$FW" && $NS umount -l "$FW"
    mounted "$VEH" && $NS umount -l "$VEH"
    restart; echo "thème d'origine remis" ;;
  *)
    mounted "$FW" && { [ -f $D/nyx-volume ] && echo "volume : dessiné par Nyx" || echo "volume : Noir"; } || echo "volume : origine"
    mounted "$VEH" && echo "portes : Noir" || echo "portes : origine" ;;
esac
