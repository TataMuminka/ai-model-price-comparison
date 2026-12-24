#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

. ./sdk_env.sh

if ! use_jdk; then
  echo "Brak JDK 17 lub 21 (javac, keytool, jar)." >&2
  echo "Ustaw JAVA_HOME albo zainstaluj JDK; wykrywane sa tez ~/opt/jdk-*, ~/.jdks, jbr, /usr/lib/jvm." >&2
  exit 1
fi

for cmd in javac keytool jar zip; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    echo "Brak narzedzia: $cmd (zainstaluj JDK i zip)." >&2
    exit 1
  fi
done

if ! SDK="$(find_android_sdk)"; then
  echo "Nie znaleziono Android SDK." >&2
  echo "Ustaw ANDROID_HOME albo zainstaluj SDK w typowym miejscu." >&2
  exit 1
fi
if ! BUILD_TOOLS="$(find_build_tools "$SDK")"; then
  echo "Nie znaleziono build-tools w $SDK (aapt2, d8, zipalign, apksigner)." >&2
  exit 1
fi
if ! PLATFORM="$(find_platform "$SDK")"; then
  echo "Nie znaleziono platformy Android (android.jar) w $SDK." >&2
  exit 1
fi

VERSION_NAME="$(grep -o 'android:versionName="[^"]*"' AndroidManifest.xml | head -1 | cut -d'"' -f2)"
if [ -z "$VERSION_NAME" ]; then
  VERSION_NAME="unknown"
fi
AAPT2="$BUILD_TOOLS/aapt2"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

echo "SDK:         $SDK"
echo "Build-tools: $BUILD_TOOLS"
echo "Platform:    $PLATFORM"

rm -rf -- build assets
mkdir -p build/res build/gen build/classes build/dex assets
cp ../index.html assets/index.html

echo "1/6 aapt2 compile"
"$AAPT2" compile --dir res -o build/res.zip

echo "2/6 aapt2 link"
"$AAPT2" link \
  -o build/app-unsigned.apk \
  -I "$PLATFORM" \
  --manifest AndroidManifest.xml \
  -R build/res.zip \
  -A assets \
  --java build/gen \
  --auto-add-overlay \
  --min-sdk-version 24 \
  --target-sdk-version 34

echo "3/6 javac"
javac -source 8 -target 8 -classpath "$PLATFORM" -d build/classes \
  build/gen/pl/rozmowa/cenymodeli/R.java \
  java/pl/rozmowa/cenymodeli/MainActivity.java \
  java/pl/rozmowa/cenymodeli/Updater.java \
  java/pl/rozmowa/cenymodeli/SecureKeyStore.java \
  java/pl/rozmowa/cenymodeli/PriceRepository.java \
  java/pl/rozmowa/cenymodeli/PriceStateStore.java \
  java/pl/rozmowa/cenymodeli/UpdateJobService.java \
  java/pl/rozmowa/cenymodeli/CrashLogger.java

echo "4/6 d8"
jar cf build/classes.jar -C build/classes .
"$D8" --lib "$PLATFORM" --output build/dex build/classes.jar

echo "5/6 package"
cd build
zip -q -j app-unsigned.apk dex/classes.dex
"$ZIPALIGN" -f 4 app-unsigned.apk app-aligned.apk

# Podpisywanie: wymaga zmiennych srodowiskowych. Cichego fallbacku na klucz
# debug nie ma — zaden APK nie moze zostac podpisany przypadkiem.
#   KEYSTORE, STORE_PASS, KEY_ALIAS, KEY_PASS — klucz wydawniczy
#   SIGN_APK=0 — build bez podpisu (F-Droid podpisuje sam)
SIGN_APK="${SIGN_APK:-1}"

if [ "$SIGN_APK" = "0" ]; then
  echo "6/6 pomijam podpisywanie (SIGN_APK=0)"
  cp app-aligned.apk ../CenyModeliAI.apk
else
  for var in KEYSTORE STORE_PASS KEY_ALIAS KEY_PASS; do
    if [ -z "${!var:-}" ]; then
      echo "Brak zmiennej $var — nie podpisuje APK." >&2
      echo "Ustaw KEYSTORE, STORE_PASS, KEY_ALIAS, KEY_PASS (np. source ~/.config/ai-model-prices/release.env)" >&2
      echo "albo zbuduj bez podpisu: SIGN_APK=0 ./build_apk.sh" >&2
      exit 1
    fi
  done
  if [ ! -f "$KEYSTORE" ]; then
    echo "Nie znaleziono keystore: $KEYSTORE" >&2
    exit 1
  fi

  echo "6/6 apksigner"
  "$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-pass "pass:$STORE_PASS" \
    --ks-key-alias "$KEY_ALIAS" \
    --key-pass "pass:$KEY_PASS" \
    --out ../CenyModeliAI.apk \
    app-aligned.apk
fi

cd ..
cp CenyModeliAI.apk "../CenyModeliAI-v${VERSION_NAME}.apk"
cp CenyModeliAI.apk ../CenyModeliAI.apk
find .. -maxdepth 1 -type f -name 'CenyModeliAI-v*.apk' \
  ! -name "CenyModeliAI-v${VERSION_NAME}.apk" -delete

echo
echo "Gotowe: $(cd .. && pwd)/CenyModeliAI-v${VERSION_NAME}.apk"
echo "Alias:  $(cd .. && pwd)/CenyModeliAI.apk"
"$BUILD_TOOLS/aapt2" dump badging CenyModeliAI.apk | head -5
