#!/system/bin/sh
# Journal global LIVI/CarPlay (root). Lance par boot.sh, tourne en fond.
# - logcat filtre en fichiers tournants (LIVI, crashs, wifi p2p, gestion energie)
# - events.txt : veille/reveil + etat des briques, une ligne a chaque changement
D=/data/local/tmp/diag
mkdir -p $D
pkill -f "logcat -v time -f $D" 2>/dev/null
logcat -v time -f $D/logcat.txt -r 4096 -n 5 \
  livi:V AndroidRuntime:E DEBUG:F libc:F ActivityManager:W WifiP2pService:I \
  wpa_supplicant:W PowerController.BgClean:D '*:S' &

E=$D/events.txt
[ -f $E ] && [ $(wc -c < $E) -gt 1000000 ] && mv $E $E.1
ev() { echo "$(date '+%m-%d %H:%M:%S') $*" >> $E; }
ev "=== diag start (boot $(cut -d. -f1 /proc/uptime)s)"
last=$(date +%s); prev=""
while true; do
  sleep 5
  now=$(date +%s)
  gap=$((now - last - 5)); last=$now
  [ $gap -gt 20 ] && ev "REVEIL apres ~${gap}s de veille"
  st="gocsdk=$(pidof gocsdk_zj | wc -w) livi=$(pidof dev.fio.livi >/dev/null && echo 1 || echo 0)"
  st="$st zbt=$(pgrep -f zbt.py >/dev/null && echo 1 || echo 0) rf=$([ -e /dev/rf_serial ] && echo 1 || echo 0)"
  st="$st zlink=$(pidof z-link >/dev/null && echo 1 || echo 0) i2c=$(stat -c %a /dev/i2c-0)"
  st="$st sbin=$(grep -q ' /sbin ' /proc/mounts && echo 1 || echo 0)"
  st="$st p2p=$(ip -o -4 addr show 2>/dev/null | grep -o 'p2p-wlan0[^ ]* *inet [0-9.]*' | tr -s ' ' ':' | head -1)"
  st="$st wlan0=$(ip -o -4 addr show wlan0 2>/dev/null | awk '{print $4}')"
  st="$st top=$(dumpsys activity activities 2>/dev/null | grep -m1 -o 'mResumedActivity.*' | grep -o '[a-z0-9.]*/[A-Za-z0-9.]*' | head -1)"
  [ "$st" != "$prev" ] && ev "$st"
  prev=$st
done
