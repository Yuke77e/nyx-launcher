#!/system/bin/sh
# Mise en place LIVI + pont Bluetooth au demarrage (lance en root par Termux:Boot via adb)
D=/data/local/tmp
T=/data/data/com.termux/files/usr
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 1; done
# --- propre au poste QF : Nyx comme launcher (le poste remet le sien à chaque démarrage). leger.sh, fourni par Nyx, crée noir-boot.sh
setprop persist.sys.qf.launcher dev.noir.launcher
[ -f $D/noir/noir-boot.sh ] && setsid sh $D/noir/noir-boot.sh </dev/null >/dev/null 2>&1 &
am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n dev.noir.launcher/.MainActivity
am force-stop com.android.launcher.undercurrent
# ZLINK hors jeu (l'appli reste desactivee, le demon natif est arrete)
stop z-link
chmod 666 /dev/i2c-0
# barre de volume dessinée par Nyx, si nyx.sh l'a installée
[ -f $D/noir/noir-theme.sh ] && sh $D/noir/noir-theme.sh on
# faux su pour LIVI (il ouvre le port du module via "su -c")
mkdir -p $D/sb
[ -x $D/sb/busybox ] || cp /sbin/busybox $D/sb/ 2>/dev/null
printf '#!/system/bin/sh\nshift\nexec sh -c "$1"\n' > $D/sb/su
chmod 755 $D/sb/su
grep -q ' /sbin ' /proc/mounts || mount -o bind $D/sb /sbin
# journal global (diag)
pkill -f diag.sh; setsid sh $D/diag.sh </dev/null >/dev/null 2>&1 &
# pont zbt (se met en arriere-plan tout seul)
pkill -f zbt.py
rm -f /dev/rf_serial
LD_LIBRARY_PATH=$T/lib $T/bin/python3 $D/zbt.py
i=0; while [ ! -e /dev/rf_serial ] && [ $i -lt 100 ]; do sleep 0.3; i=$((i+1)); done

# LIVI au premier plan
am force-stop dev.fio.livi
am start -n dev.fio.livi/.LiviActivity
echo "boot ok $(date)"
