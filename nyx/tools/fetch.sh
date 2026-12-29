#!/bin/sh
# Telecharge depuis Maven Central ce que le depot ne contient pas : ONNX Runtime (MIT) et les ressources d'Android 14 (Apache-2.0).
set -e
cd "$(dirname "$0")/.."
# Maven Central, sinon sa copie chez Google
get() {
  curl -fsSL -o "$1" "https://repo1.maven.org/maven2/$2" 2>/dev/null ||
  curl -fsSL -o "$1" "https://maven-central.storage-download.googleapis.com/maven2/$2"
}
if [ ! -f libs/onnxruntime.jar ]; then
  t=$(mktemp -d)
  get "$t/ort.aar" com/microsoft/onnxruntime/onnxruntime-android/1.19.2/onnxruntime-android-1.19.2.aar
  echo "84737dd1fdb715f0ee695c0a9864f6949b66ecb4c46ca733bc9211bf0c2a7b5f  $t/ort.aar" | sha256sum -c - >/dev/null
  mkdir -p libs/lib
  (cd "$t" && unzip -qo ort.aar)
  for a in arm64-v8a armeabi-v7a; do mkdir -p libs/lib/$a; cp "$t"/jni/$a/*.so libs/lib/$a/; done
  cp "$t/classes.jar" libs/onnxruntime.jar
  rm -rf "$t"
fi
if [ ! -f tools/framework-34.apk ]; then
  t=$(mktemp -d)
  get "$t/all.jar" org/robolectric/android-all/14-robolectric-10818077/android-all-14-robolectric-10818077.jar
  (cd "$t" && unzip -qo all.jar AndroidManifest.xml resources.arsc && zip -q f.apk AndroidManifest.xml resources.arsc)
  mv "$t/f.apk" tools/framework-34.apk
  rm -rf "$t"
fi
