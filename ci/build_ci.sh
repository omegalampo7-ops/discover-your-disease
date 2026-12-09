#!/bin/bash
# CI build: same toolchain as the local build (aapt2 -> ecj -> d8 -> zipalign -> apksigner),
# signed with a throwaway debug key because this build is only for the emulator test.
set -u
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
BT="$(ls -d $SDK/build-tools/* | sort -V | tail -1)"
AJAR="$(ls $SDK/platforms/android-*/android.jar | sort -V | tail -1)"
echo "build-tools: $BT"
echo "android.jar: $AJAR"
java -version 2>&1 | head -2

curl -sSL -o ecj.jar https://repo1.maven.org/maven2/org/eclipse/jdt/ecj/3.33.0/ecj-3.33.0.jar
ls -l ecj.jar

cd app || exit 1
rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip || exit 1
"$BT/aapt2" link -o build/base.apk -I "$AJAR" --manifest AndroidManifest.xml \
    -R build/res.zip --java build/gen --min-sdk-version 21 --target-sdk-version 35 \
    -A assets -0 .bin --auto-add-overlay || exit 1
java -jar ../ecj.jar -source 1.8 -target 1.8 -encoding UTF-8 -nowarn -bootclasspath "$AJAR" \
    -d build/classes $(find java build/gen -name '*.java') || exit 1
"$BT/d8" --lib "$AJAR" --release --min-api 21 --output build/dex $(find build/classes -name '*.class') || exit 1
cp build/base.apk build/unsigned.apk
( cd build/dex && zip -q -X ../unsigned.apk classes.dex ) || exit 1
unzip -l build/unsigned.apk | grep -q 'classes.dex' || exit 1
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk || exit 1
keytool -genkeypair -keystore /tmp/ci-debug.jks -storetype PKCS12 -alias ci -keyalg RSA -keysize 2048 \
    -validity 365 -dname "CN=CI Debug, O=Test, C=EG" -storepass citest123 -keypass citest123 >/dev/null 2>&1
"$BT/apksigner" sign --ks /tmp/ci-debug.jks --ks-key-alias ci --ks-pass pass:citest123 \
    --key-pass pass:citest123 --out /tmp/app-ci.apk build/aligned.apk || exit 1
"$BT/apksigner" verify --print-certs /tmp/app-ci.apk | head -5
echo "== permissions in the manifest:"
"$BT/aapt2" dump permissions /tmp/app-ci.apk
ls -l /tmp/app-ci.apk
