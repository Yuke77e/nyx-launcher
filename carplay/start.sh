#!/data/data/com.termux/files/usr/bin/sh
exec > /data/data/com.termux/files/home/boot-start.log 2>&1
set -x
date
id
# Termux:Boot -> passe en root via l'adb local du poste et lance boot.sh
termux-wake-lock 2>/dev/null
adb -P 5038 start-server
i=0
until adb -P 5038 connect 127.0.0.1:9876 | grep -q connected; do
  i=$((i+1)); [ $i -gt 30 ] && exit 1; sleep 1
done

adb -P 5038 -s 127.0.0.1:9876 shell "sh /data/local/tmp/boot.sh > /data/local/tmp/boot.log 2>&1"
termux-wake-unlock 2>/dev/null
