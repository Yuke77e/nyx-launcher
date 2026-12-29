#!/system/bin/sh
# Met a jour l'ESP32 branche au poste, sans bouton : sh /sdcard/Download/flash.sh   (prend radio.bin a cote de ce fichier)
T=/data/data/com.termux/files/usr
export LD_LIBRARY_PATH=$T/lib
exec $T/bin/python3 /data/local/tmp/kombi.py --flash "${1:-$(dirname "$0")/radio.bin}"
