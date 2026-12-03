#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

if [ -f ../Android/index.html ]; then
  cp -f ../Android/index.html app/index.html
elif [ ! -f app/index.html ]; then
  echo "Brak ../Android/index.html i app/index.html." >&2
  echo "Uruchom najpierw python3 ../Android/build.py albo ./build_all.sh --offline." >&2
  exit 1
fi

python3 app/porownywarka.py "$@"
