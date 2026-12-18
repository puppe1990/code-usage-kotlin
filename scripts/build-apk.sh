#!/bin/sh
[ -n "${BASH_VERSION:-}" ] || exec bash "$0" "$@"
set -euo pipefail
"$(cd "$(dirname "$0")" && pwd)/ensure-tools.sh"
source "$(cd "$(dirname "$0")" && pwd)/env.sh"
mkdir -p build/app-classes build/res build/dex build/out build/r-java build/r-classes
rm -rf build/app-classes/* build/res/* build/dex/* build/out/* build/r-java/* build/r-classes/*

echo "== recursos (aapt2) =="
aapt2 compile --dir app/src/main/res -o build/res.zip
aapt2 link --manifest app/src/main/AndroidManifest.xml -I "$ANDROID_JAR" \
  --java build/r-java -o build/out/base.apk build/res.zip

echo "== R.java =="
javac -classpath "$ANDROID_JAR" -d build/r-classes $(find build/r-java -name '*.java')
jar --create --file build/r.jar -C build/r-classes .

echo "== compilando Kotlin (core + app) =="
kotlinc core/src/main/kotlin app/src/main/kotlin \
  -classpath "$ANDROID_JAR:$JSON_JAR:build/r.jar" "${KOTLIN_OPTS[@]}" -d build/app-classes

echo "== dex (d8) =="
jar --create --file build/app.jar -C build/app-classes .
d8 --lib "$ANDROID_JAR" --min-api 24 --output build/dex build/app.jar "$KSTD"

echo "== empacotando e assinando =="
cp build/out/base.apk build/out/unsigned.apk
(cd build/dex && zip -q ../out/unsigned.apk classes.dex)
if [ ! -f build/debug.keystore ]; then
  keytool -genkeypair -keystore build/debug.keystore -storepass android -keypass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 -storetype PKCS12 \
    -dname "CN=CodeUsage" >/dev/null 2>&1
fi
apksigner sign --ks build/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out build/code-usage.apk build/out/unsigned.apk
apksigner verify build/code-usage.apk
echo "APK: build/code-usage.apk ($(stat -c%s build/code-usage.apk) bytes)"
