#!/bin/sh
# Lance les tests de Nyx sur un PC, apres build.sh.
#   ./run.sh              tout
#   ./run.sh unit         la logique seule (quelques secondes)
#   ./run.sh ecrans CanTest,DiagTest     des classes au choix, images dans target/shots
set -e
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
[ -f ../out/base.apk ] || { echo "Executer d'abord build.sh"; exit 1; }
mkdir -p target/shots target/unit target/stubs
jar cf target/nyx.jar -C ../out/classes .
if [ "$1" != ecrans ]; then
  javac -nowarn -cp "target/nyx.jar:$JAR" -d target/unit unit/*.java
  for f in unit/*.java; do
    c=$(basename "$f" .java)
    java -ea -cp "target/unit:target/nyx.jar:$JAR" "dev.noir.launcher.$c" > "target/$c.log" 2>&1 && echo "ok     $c" || { echo "ECHEC  $c (target/$c.log)"; bad=1; }
  done
  [ -z "$bad" ] || exit 1
fi
[ "$1" = unit ] && exit 0
javac -nowarn -cp "$JAR" -d target/stubs $(find stubs -name '*.java')
jar cf target/stubs.jar -C target/stubs .
# un faux setprop, pour VolTest : il note ce qu'on lui demande
mkdir -p target/bin
printf '#!/bin/sh\necho "$@" > "%s/target/shots/prop"\n' "$PWD" > target/bin/setprop; chmod +x target/bin/setprop
export PATH="$PWD/target/bin:$PATH"
# une fausse voiture pour les pages qui parlent a kombi.py
python3 ../../esp32/tests/fausse_voiture.py > target/voiture.log 2>&1 & car=$!
trap 'kill $car' EXIT
mvn -q -B test ${2:+-Dtest="$2"} -Dsurefire.failIfNoSpecifiedTests=false
