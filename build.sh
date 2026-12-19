#!/bin/bash
# 一键打包：aapt 资源 -> javac -> d8 -> zipalign -> apksigner
set -euo pipefail
cd "$(dirname "$0")"
AJ="$PWD/tools/platform-34/android-34/android.jar"
rm -rf build/gen build/classes build/dex
mkdir -p build/gen build/classes build/dex

aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$AJ" -F build/res.apk

javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$AJ" -classpath build/gen \
  -d build/classes $(find src build/gen -name '*.java')

jar cf build/classes.jar -C build/classes .
java -cp tools/r8.jar com.android.tools.r8.D8 --lib "$AJ" --min-api 26 --output build/dex build/classes.jar

cp build/res.apk build/unsigned.apk
(cd build/dex && aapt add ../unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk

[ -f tools/amwidget.jks ] || keytool -genkeypair -keystore tools/amwidget.jks -storetype JKS \
  -alias amwidget -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass android -keypass android -dname "CN=YG,O=YG,C=CN" 2>/dev/null

apksigner sign --ks tools/amwidget.jks --ks-key-alias amwidget \
  --ks-pass pass:android --key-pass pass:android \
  --v1-signing-enabled true --v2-signing-enabled true \
  --out build/AMWidget.apk build/aligned.apk
apksigner verify --print-certs build/AMWidget.apk >/dev/null
echo "OK: $PWD/build/AMWidget.apk"
