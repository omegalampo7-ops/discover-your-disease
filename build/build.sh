#!/bin/bash
# Build "اكتشف مرضك" APK without Gradle: aapt2 -> ecj -> d8 -> zipalign -> apksigner
set -u
SDK="$HOME/sdk"
BT="$SDK/android-15"
AJAR="$SDK/android-35/android.jar"
APP="/tmp/build/app"
KS="/tmp/build/keys/discover-release.jks"
KSPASS_FILE="/tmp/build/keys/pass.txt"
ALIAS="discover"
OUT="/tmp/build/out"
VN=$(grep -o 'versionName="[^"]*"' /tmp/build/app/AndroidManifest.xml | head -1 | cut -d'"' -f2)
VC=$(grep -o 'versionCode="[^"]*"' /tmp/build/app/AndroidManifest.xml | head -1 | cut -d'"' -f2)
echo "== building version $VN (versionCode $VC)"

cd "$APP" || exit 1
rm -rf build "$OUT"
mkdir -p build/compiled build/gen build/classes build/dex "$OUT"

echo "== index (gzip assets/disease.db -> app/assets/disease.db.gz)"
python3 - <<'GZ'
import gzip, pathlib
src = pathlib.Path('/tmp/build/assets/disease.db').read_bytes()
pathlib.Path('/tmp/build/app/assets/disease.db.gz').write_bytes(gzip.compress(src, 9, mtime=0))
print('db bytes', len(src))
GZ

echo "== aapt2 compile"
"$BT/aapt2" compile --dir res -o build/res.zip 2>&1 | tail -5
echo "== aapt2 link"
"$BT/aapt2" link -o build/base.apk -I "$AJAR" --manifest AndroidManifest.xml \
    -R build/res.zip --java build/gen --min-sdk-version 21 --target-sdk-version 35 \
    -A assets --auto-add-overlay 2>&1 | tail -10
ls -l build/base.apk || exit 1

echo "== ecj"
java -jar "$SDK/ecj.jar" -source 1.8 -target 1.8 -encoding UTF-8 -nowarn \
    -bootclasspath "$AJAR" -d build/classes \
    $(find java build/gen -name "*.java") 2>&1 | tail -25
[ ${PIPESTATUS[0]} -eq 0 ] || { echo "ECJ FAILED"; exit 1; }
ls build/classes/com/lampo/discoverdisease/*.class >/dev/null 2>&1 || { echo "ECJ FAILED"; exit 1; }

echo "== d8"
"$BT/d8" --lib "$AJAR" --release --min-api 21 --output build/dex $(find build/classes -name '*.class') 2>&1 | tail -15
ls -l build/dex/classes.dex || exit 1

echo "== package"
cp build/base.apk build/unsigned.apk
( cd build/dex && zip -q -X ../unsigned.apk classes.dex ) || exit 1
unzip -l build/unsigned.apk | grep -q 'classes.dex' || { echo "classes.dex missing from archive root"; exit 1; }

echo "== zipalign"
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk 2>&1 | tail -3
"$BT/zipalign" -c -p 4 build/aligned.apk 2>&1 | tail -3

echo "== sign"
PASS=$(cat "$KSPASS_FILE")
"$BT/apksigner" sign --ks "$KS" --ks-key-alias "$ALIAS" --ks-pass "pass:$PASS" \
    --key-pass "pass:$PASS" --v2-signing-enabled true --v3-signing-enabled true \
    --out "$OUT/discover-your-disease-$VN.apk" build/aligned.apk 2>&1 | tail -10
echo "== verify"
"$BT/apksigner" verify --print-certs "$OUT/discover-your-disease-$VN.apk" 2>&1 | head -20
ls -l "$OUT/discover-your-disease-$VN.apk"
unzip -l "$OUT/discover-your-disease-$VN.apk" | grep -E 'classes.dex|disease.db.gz|AndroidManifest' 
echo "== size"
du -h "$OUT/discover-your-disease-$VN.apk"
