#!/usr/bin/env bash
# Szybka weryfikacja projektu. Nie buduje APK/DEB, chyba ze podano --build.
#
# Uzycie:
#   ./verify.sh           # skladnia + srodowisko
#   ./verify.sh --build   # dodatkowo buduje offline (APK + .deb)
set -euo pipefail
cd "$(dirname "$0")"

BUILD=0
if [ "${1:-}" = "--build" ]; then
  BUILD=1
fi

echo "== Pliki krytyczne =="
for f in Android/android/debug.keystore Debian/packaging/control; do
  if [ ! -f "$f" ]; then
    echo "  BRAK: $f" >&2
    exit 1
  fi
  echo "  ok: $f"
done
if [ -f Android/index.html ]; then
  echo "  ok: Android/index.html"
else
  echo "  UWAGA: brak Android/index.html — uruchom python3 Android/build.py" >&2
fi

echo
echo "== Skladnia bash =="
while IFS= read -r -d '' script; do
  bash -n "$script"
  echo "  ok: $script"
done < <(find . -type f -name '*.sh' \
  -not -path './.git/*' \
  -not -path '*/build/*' \
  -not -path '*/assets/*' \
  -print0 | sort -z)

echo
echo "== Skladnia Python =="
python3 -m py_compile Android/build.py Debian/app/*.py
echo "  ok"

echo
echo "== Srodowisko =="
./check_env.sh

if [ "$BUILD" -eq 1 ]; then
  echo
  echo "== Budowa offline =="
  ./build_all.sh --offline
fi

echo
echo "Weryfikacja zakonczona."
