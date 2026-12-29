#!/system/bin/sh
# Marche arriere pour Nyx, sans l'affichage camera du poste.
# Le microcontroleur annonce "28 01" (recul) et "28 00" dans le journal : on le recopie
# dans la propriete debug.nyx.reverse, que Nyx lit. Une seule copie tourne a la fois.
P=/data/local/tmp/nyx-recul.pid
[ -f $P ] && kill $(cat $P) 2>/dev/null
pkill -f 'logcat -T 1 -v raw -s mcu_services' 2>/dev/null
echo $$ > $P
setprop debug.nyx.reverse false
while true; do
  logcat -T 1 -v raw -s mcu_services:E | while read -r l; do
    case "$l" in
      *"MCU2APP : [ff fe fd 03 01 28 01 "*) setprop debug.nyx.reverse true ;;
      *"MCU2APP : [ff fe fd 03 01 28 00 "*) setprop debug.nyx.reverse false ;;
    esac
  done
  sleep 2
done
