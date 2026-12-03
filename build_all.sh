#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

echo "== Android =="
(cd Android && ./update_all.sh "$@")

echo
echo "== Debian =="
(cd Debian && ./build_deb.sh)

DEB_VERSION="$(grep '^Version:' Debian/packaging/control | awk '{print $2}')"

echo
echo "Gotowe:"
echo "  $(ls -1 "$(pwd)"/Android/CenyModeliAI-v*.apk | tail -1)"
echo "  $(pwd)/Debian/PorownywarkaCenAI_${DEB_VERSION}_all.deb"
