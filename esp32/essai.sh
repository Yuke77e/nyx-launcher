#!/system/bin/sh
# Essais, voiture a l'arret : sh /sdcard/Download/essai.sh nav   (ou bas, tel, audio, radar, ecoute, tout, stop)
T=/data/data/com.termux/files/usr
export LD_LIBRARY_PATH=$T/lib
exec $T/bin/python3 /data/local/tmp/kombi.py --essai "${1:-nav}"
