#!/bin/sh
# Construit out/nyx.apk. Il faut : Android SDK plateforme 23 et ses build-tools (aapt2, dx, zipalign, apksigner),
# un JDK 11 ou plus, zip, curl. Sous Debian/Ubuntu : voir docs/installer.md.
# Reglages par variables : ANDROID_BT, ANDROID_JAR, NYX_KEYSTORE, NYX_KEYSTORE_PASS.
set -e
cd "$(dirname "$0")"
BT=${ANDROID_BT:-/usr/lib/android-sdk/build-tools/debian}
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
KS=${NYX_KEYSTORE:-nyx.keystore}
export NYX_KEYSTORE_PASS=${NYX_KEYSTORE_PASS:-changeme}
sh tools/fetch.sh
# resources of Android 14 : the manifest needs foregroundServiceType, newer than API 23
RES=tools/framework-34.apk
rm -rf out && mkdir -p out/classes out/gen
"$BT/aapt2" compile --dir res -o out/res.zip
"$BT/aapt2" link -o out/base.apk -I $RES --manifest AndroidManifest.xml -A assets --java out/gen out/res.zip --auto-add-overlay
find src out/gen -name '*.java' > out/sources.txt
javac -nowarn -Xlint:none --release 8 -cp "$JAR:libs/onnxruntime.jar" -d out/classes @out/sources.txt
"$BT/dx" --dex --min-sdk-version=26 --output=out/classes.dex out/classes libs/onnxruntime.jar
cp out/base.apk out/unsigned.apk
(cd out && zip -q -j unsigned.apk classes.dex)
(cd libs && zip -q -r ../out/unsigned.apk lib)
"$BT/zipalign" -f 4 out/unsigned.apk out/aligned.apk
# La cle est creee au premier build et n'est pas publiee. A conserver : Android refuse une mise a jour signee avec une autre.
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass "$NYX_KEYSTORE_PASS" -keypass "$NYX_KEYSTORE_PASS" -alias nyx \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Nyx" >/dev/null 2>&1
"$BT/apksigner" sign --ks "$KS" --ks-pass env:NYX_KEYSTORE_PASS --out out/nyx.apk out/aligned.apk
"$BT/apksigner" verify out/nyx.apk
ls -l out/nyx.apk
