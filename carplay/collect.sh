#!/system/bin/sh
# Rassemble tout le diagnostic dans /data/local/tmp/diag.tgz
D=/data/local/tmp
S=$D/diag/snapshot.txt
{
  echo "== date"; date; echo "== uptime"; cat /proc/uptime
  echo "== versions"; dumpsys package dev.fio.livi | grep -m1 versionName
  echo "== procs"; ps -A -o PID,USER,NAME | grep -e gocsdk -e livi -e z-link -e zbt -e python -e usbmux
  echo "== props"; getprop | grep -e zj -e blinkbt -e carlink -e init.svc.z -e init.svc.gocsdk -e boot_completed
  echo "== ip"; ip -o addr
  echo "== mounts"; grep -e sbin -e usbmux /proc/mounts
  echo "== nodes"; ls -l /dev/rf_serial /dev/goc_serial /dev/i2c-0
  echo "== neigh p2p"; ip neigh
  echo "== power"; grep -e termux -e livi /data/system/appPowerSaveConfig.xml
} > $S 2>&1
logcat -d -b crash > $D/diag/crash.txt 2>&1
cd $D && tar -czf $D/diag.tgz diag zbt.log zbt.log.1 boot.log 2>/dev/null
ls -l $D/diag.tgz
