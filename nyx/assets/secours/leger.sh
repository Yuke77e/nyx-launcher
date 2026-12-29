#!/system/bin/sh
# Garde Nyx comme ecran d'accueil, et remet le launcher d'origine en cas de pepin. A lancer en root.
#   leger.sh           installe la garde (lancee a chaque demarrage) et mesure le poste
#   leger.sh nyx       Nyx comme ecran d'accueil
#   leger.sh secours   le launcher d'origine comme ecran d'accueil
#   leger.sh mesure    memoire et processeur des applis en fond
#   leger.sh rideau    au demarrage, LIVI s'ouvre cache derriere le logo de Nyx  (sansrideau pour l'enlever)
# La garde change aussi le logo et l'animation de demarrage quand Nyx le demande (dans /great, comme le menu usine).
# Le launcher d'origine n'est jamais desactive : SystemUI et les reglages ont plante en boucle
# apres l'avoir fait (Nyx 3.61 a 3.63). Une ancienne coupure est annulee au lancement de la garde.
# Rien n'est desinstalle, la partition systeme n'est pas touchee.
R=${LEGER_ROOT:-}       # vide sur le poste, un dossier pour les tests
D=$R/data/local/tmp/leger
N=$R/data/local/tmp/noir
O=com.android.launcher.undercurrent
X=dev.noir.launcher
P=persist.sys.qf.launcher
ETAT=debug.nyx.launcher  # lu par Nyx : nyx ou origine
F=$R/data/media/0/Android/data/$X/files
PAS=${LEGER_PAS:-1}     # unite de temps des attentes, 0 pour les tests

dire() { echo "$*"; echo "$(date '+%d/%m %H:%M:%S') $*" >> $D/journal.txt; }
dodo() { if [ "$PAS" = 1 ]; then sleep $1; else sleep $(awk "BEGIN{print $1*$PAS}"); fi; }
la() { pm path $1 2>/dev/null | grep -q package:; }
coupe() { pm list packages -d 2>/dev/null | grep -qx "package:$1"; }
devant() { dumpsys activity activities 2>/dev/null | grep -m1 -E '[mp]ResumedActivity[:=]' | grep -o '[a-zA-Z0-9_.]*/[a-zA-Z0-9_.$]*' | head -n 1; }
vivant() { [ -f $1 ] && kill -0 $(cat $1) 2>/dev/null; }
detache() { setsid sh "$@" </dev/null >/dev/null 2>&1 & }

etat() { if [ -f $D/origine ]; then setprop $ETAT origine; else setprop $ETAT nyx; fi; }

# defait la coupure des versions 3.61 a 3.63
entier() {
  rm -f $D/couper $D/essai $D/essai-ok
  coupe $O || return 0
  pm enable $O >/dev/null 2>&1
  if coupe $O; then dire "launcher d'origine toujours desactive"; else dire "launcher d'origine reactive"; fi
}

nyx_partout() {
  setprop $P $X
  cmd package set-home-activity $X/.MainActivity >/dev/null 2>&1
}

secours() {
  touch $D/origine
  pm enable $O >/dev/null 2>&1
  setprop $P $O
  cmd package set-home-activity $O/com.android.launcher3.Launcher >/dev/null 2>&1
  am start -a android.intent.action.MAIN -c android.intent.category.HOME -n $O/com.android.launcher3.Launcher >/dev/null 2>&1
  etat
  dire "launcher d'origine remis${1:+ : $1}"
}

nyx() {
  la $X && ! coupe $X || { dire "Nyx n'est pas installe"; return 1; }
  rm -f $D/origine
  nyx_partout; entier; etat
  am start -a android.intent.action.MAIN -c android.intent.category.HOME -n $X/.MainActivity >/dev/null 2>&1
  dire "Nyx a l'accueil"
}

# Logo et animation de demarrage. Reponse pour Nyx dans debug.nyx.boot : pret, cours, ok:..., echec:raison.
B=$D/boot
G=$R/great
LOGOS=$R/system/media/logo_boot_1280x720
ANIMS=$R/system/config/logo
BOOT=debug.nyx.boot

rate() { setprop $BOOT "echec:$1 $(date +%H%M%S)"; dire "demarrage : echec, $1"; return 1; }
reussi() { setprop $BOOT "ok:$1 $(date +%H%M%S)"; dire "demarrage : $1"; }

# copie entiere ou rien
pose() {
  mkdir -p ${2%/*} && cp "$1" "$2.nyx" && chmod 644 "$2.nyx" && mv -f "$2.nyx" "$2" && return 0
  rm -f "$2.nyx"; return 1
}

# ce qu'il y avait avant le premier changement, garde une fois pour toutes
avant() {
  mkdir -p $B
  [ -f $B/$1.avant ] || [ -f $B/$1.aucun ] && return 0
  if [ -f "$2" ]; then cp "$2" $B/$1.avant.tmp && mv $B/$1.avant.tmp $B/$1.avant; else touch $B/$1.aucun; fi
}

anim() {
  A=$G/bootanimation.zip
  case "$1" in
    fichier) src=$F/boot/anim.zip ;;
    modele) case "$2" in [0-5]) src=$ANIMS/bootanimation$2.zip;; *) rate "modele inconnu"; return 1;; esac ;;
    origine)
      if [ -f $B/anim.avant ]; then pose $B/anim.avant $A || { rate "copie impossible"; return 1; }
      elif [ -f $B/anim.aucun ]; then rm -f $A; fi
      reussi "animation d'origine"; return 0 ;;
    *) rate "ordre inconnu"; return 1 ;;
  esac
  unzip -l "$src" 2>/dev/null | grep -q ' desc\.txt$' || { rate "ce n'est pas une animation de demarrage"; return 1; }
  [ -d $G ] || { rate "pas de dossier great"; return 1; }
  avant anim $A || { rate "sauvegarde impossible"; return 1; }
  pose "$src" $A || { rate "copie impossible"; return 1; }
  reussi "animation $1 $2"
}

# le menu usine fait la meme chose : le BMP dans /great/logo, puis emmc_exec(2)
ecrit_logo() {
  [ "$(stat -c %s "$1" 2>/dev/null)" = 2764854 ] && [ "$(head -c 2 "$1")" = BM ] || { rate "le BMP n'a pas le bon format"; return 1; }
  [ -d $G ] || { rate "pas de dossier great"; return 1; }
  apk=$(pm path $X 2>/dev/null | head -n 1); apk=${apk#package:}
  [ -n "$apk" ] || { rate "Nyx introuvable"; return 1; }
  L=$G/logo/bootlogo.bmp
  avant logo $L || { rate "sauvegarde impossible"; return 1; }
  pose "$1" $L || { rate "copie impossible"; return 1; }
  sortie=$(CLASSPATH=$apk app_process /system/bin $X.LogoWriter 2>&1) || {
    [ -f $B/logo.avant ] && pose $B/logo.avant $L
    rate "$(echo "$sortie" | tail -n 1 | cut -c 1-60)"; dire "$sortie"; return 1; }
  dire "$sortie"
}

logo() {
  case "$1" in
    fichier) ecrit_logo $F/boot/logo.bmp || return 1 ;;
    origine) ecrit_logo $LOGOS/logo_default.bmp || return 1 ;;
    usine)
      case "$2" in pic_[0-9][0-9][0-9]) ;; *) rate "logo inconnu"; return 1;; esac
      [ -f $LOGOS/$2.jpg ] || { rate "logo introuvable"; return 1; }
      setprop persist.sys.bootlogo_key /system/media/logo_boot_1280x720/$2.jpg
      setprop ctl.start update_bootlogo || { rate "le poste refuse"; return 1; } ;;
    *) rate "ordre inconnu"; return 1 ;;
  esac
  reussi "logo $1 $2"
}

# Tourne tout le temps (a la place de noir-boot.sh). Remet Nyx dans le reglage du poste, obeit aux boutons
# de Nyx, et remet le launcher d'origine si Nyx manque ou plante en boucle.
garde() {
  vivant $D/garde && [ "$(cat $D/garde)" != $$ ] && kill $(cat $D/garde)
  echo $$ > $D/garde
  entier; etat
  setprop $BOOT pret
  vu=; morts=0; vide=0; tour=0
  while [ "$(cat $D/garde)" = $$ ]; do
    if [ -f $F/ordre ]; then
      ordre=$(cat $F/ordre); rm -f $F/ordre
      case "$ordre" in
        nyx) nyx;; secours) secours "bouton de Nyx";;
        "logo "*|"anim "*) setprop $BOOT "cours:$(date +%H%M%S)"; $ordre; dodo 1; continue;;
      esac
      vu=; morts=0; vide=0; dodo 5; continue
    fi
    if [ -f $D/origine ]; then
      [ "$(getprop $P)" = $O ] || secours "apres un redemarrage"
      dodo 5; continue
    fi
    [ "$(getprop $P)" = $X ] || { setprop $P $X; dire "$P remis a Nyx"; }
    # pepins de Nyx, comptes sur environ une minute
    tour=$((tour+1)); [ $tour -ge 12 ] && { tour=0; morts=0; }
    p=$(pidof $X)
    if [ -n "$p" ]; then
      [ -n "$vu" ] && [ "$p" != "$vu" ] && morts=$((morts+1))
      vu=$p; vide=0
      [ $morts -ge 4 ] && { secours "Nyx plante en boucle"; morts=0; }
    elif [ -n "$(devant)" ]; then vide=0      # une autre appli est a l'ecran, Android peut avoir ferme Nyx
    else
      vide=$((vide+1))
      if [ $vide -ge 9 ]; then secours "Nyx ne s'ouvre pas"; vide=0
      elif [ $((vide % 3)) = 0 ]; then am start -n $X/.MainActivity >/dev/null 2>&1; fi
    fi
    dodo 5
  done
}

mesure() {
  S=$F/leger.txt; [ -d $F ] || S=$D/leger.txt
  echo "Mesure en cours, 15 secondes..."
  {
    date; grep -E "MemTotal|MemAvailable|SwapTotal|SwapFree" $R/proc/meminfo; cat $R/proc/loadavg
    echo "== etat"; getprop $ETAT; tail -n 15 $D/journal.txt
    echo "== processeur"; top -b -n 2 -d 10 -m 30 2>/dev/null
    echo "== memoire"; dumpsys meminfo 2>/dev/null
    echo "== services"; dumpsys activity services 2>/dev/null | grep "\* ServiceRecord"
    echo "== desactivees"; pm list packages -d
  } > $S 2>&1
  chmod 666 $S
  awk '/^MemTotal/{t=$2} /^MemAvailable/{a=$2} END{printf "RAM libre : %d Mo sur %d\n",a/1024,t/1024}' $S
  echo "-- memoire (Mo), les 24 plus gros"
  # premiere liste de dumpsys meminfo, "   123,456K: nom (pid ...)"
  awk '/^Total (PSS|RSS) by process/{n++; next} /^Total .* by /{n=n?9:0} n==1 && /K: /{k=$1; gsub(/[,K:]/,"",k);
    if (c++<24) printf "%5d %-32.32s%s", k/1024, $2, c%2?"  ":"\n"} END{if(c%2)print ""}' $S
  echo "-- processeur (%), les 12 plus gros"
  awk '/^== memoire/{exit} /PID.*USER/{t++; c=0; col=0; for(i=1;i<=NF;i++) if($i ~ /CPU/) col=i; next}
    t==2 && $1 ~ /^[0-9]+$/ && c<12 {v=""; for(i=1;i<=NF;i++) if($i ~ /^[0-9]+:[0-9.]+$/){v=1; cpu=$(i-2); nom=$(i+1); break}
    if(v!=""){c++; printf "%5s %-32.32s%s", cpu, nom, c%2?"  ":"\n"}} END{if(c%2)print ""}' $S
}

# boot.sh lance LIVI au premier plan : le rideau de Nyx avant, la touche accueil apres
rideau() {
  S=$R/data/local/tmp/boot.sh
  [ -f $S ] || { dire "boot.sh introuvable"; return 1; }
  [ "$1" = non ] || grep -q '^am start -n dev.fio.livi/' $S || { dire "boot.sh ne lance pas LIVI comme prevu : rien n'est change"; return 1; }
  [ -f $S.avant-rideau ] || cp $S $S.avant-rideau
  awk -v mettre="$1" '/# rideau$/ || $0 == "sleep 8; input keyevent 3" {next}
    mettre != "non" && /^am start -n dev\.fio\.livi\// {
      print "am broadcast -f 32 -n dev.noir.launcher/.Curtain >/dev/null 2>&1; sleep 1  # rideau"
      print; print "sleep 8; input keyevent 3  # rideau"; next}
    {print}' $S > $S.tmp && [ -s $S.tmp ] && cat $S.tmp > $S || { rm -f $S.tmp; dire "boot.sh non modifie"; return 1; }
  rm -f $S.tmp
  if [ "$1" = non ]; then dire "rideau enleve"; else
    appops set $X SYSTEM_ALERT_WINDOW allow; dire "rideau en place : au prochain demarrage"; fi
}

installe() {
  put() { cp "$1" "$2.tmp" && chmod 755 "$2.tmp" && mv -f "$2.tmp" "$2"; }
  [ "$0" -ef $D/leger.sh ] || put "$0" $D/leger.sh || exit 1
  mkdir -p $N
  # le script du volume et des portes, livre a cote par Nyx : pris en compte au prochain demarrage
  T=${0%/*}/noir-theme.sh
  if [ -f $N/noir-theme.sh ] && [ -f "$T" ] && ! cmp -s "$T" $N/noir-theme.sh; then
    put "$T" $N/noir-theme.sh && dire "noir-theme.sh mis a jour"
  fi
  # boot.sh lance noir-boot.sh a chaque demarrage : il devient la garde
  [ -f $N/noir-boot.sh ] && [ ! -f $N/noir-boot.avant ] && cp $N/noir-boot.sh $N/noir-boot.avant
  printf '#!/system/bin/sh\nexec sh %s _garde\n' $D/leger.sh > $N/noir-boot.tmp && mv -f $N/noir-boot.tmp $N/noir-boot.sh
  pkill -f noir/noir-boot.sh
  detache $D/leger.sh _garde
  dire "garde installee"
  grep -q noir-boot.sh $R/data/local/tmp/boot.sh 2>/dev/null || dire "ATTENTION : boot.sh ne lance pas la garde"
}

[ "$(id -u)" = 0 ] || { echo "A lancer en root : adb -P 5038 shell"; exit 1; }
mkdir -p $D
case "$1" in
  "") installe; mesure ;;
  nyx) installe; nyx ;;
  rideau) installe; rideau oui ;;
  sansrideau) rideau non ;;
  secours) secours ;;
  mesure) mesure ;;
  _garde) garde ;;
  *) sed -n '3,7p' "$0" ;;
esac
