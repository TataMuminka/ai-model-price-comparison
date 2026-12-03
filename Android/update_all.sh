#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

OFFLINE=0
if [ "${1:-}" = "--offline" ]; then
  OFFLINE=1
fi

if [ "$OFFLINE" -eq 1 ]; then
  echo "== Pomijam odswiezanie danych (--offline) =="
  if [ ! -f index.html ]; then
    echo "Brak index.html — nie ma czego pakowac. Uruchom najpierw python3 build.py." >&2
    exit 1
  fi
else
  echo "== Odswiezanie danych =="
  python3 build.py
fi

echo
echo "== Budowanie APK =="
cd android
./build_apk.sh

cd ..
APK="$(ls -1 CenyModeliAI-v*.apk | tail -1)"
echo
echo "Gotowe. Na telefon skopiuj plik:"
echo "  $(pwd)/$APK"
echo "Alias najnowszej wersji: $(pwd)/CenyModeliAI.apk"
