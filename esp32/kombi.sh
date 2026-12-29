#!/system/bin/sh
# Installe kombi.py sur le poste et le lance. En root : sh /sdcard/Download/kombi.sh
D=/data/local/tmp
T=/data/data/com.termux/files/usr
[ "$(id -u)" = 0 ] || { echo "a lancer en root : adb -P 5038 shell"; exit 1; }
cp "$(dirname "$0")/kombi.py" $D/kombi.py || exit 1
export LD_LIBRARY_PATH=$T/lib
$T/bin/python3 $D/kombi.py --install
pkill -f kombi.py
sleep 1
$T/bin/python3 $D/kombi.py
sleep 6
echo "--- ESP32 vu par le poste :"
P=$(ls /dev/ttyACM* /dev/ttyUSB* 2>/dev/null)
echo "${P:-aucun port : brancher l'ESP32 en USB}"
echo "--- journal :"
tail -12 $D/kombi.log
