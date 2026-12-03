#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

APP="porownywarka-cen-ai"
VERSION="$(awk '/^Version:/ {print $2; exit}' packaging/control)"
if [ -z "$VERSION" ]; then
  echo "Brak pola Version w packaging/control." >&2
  exit 1
fi
DEB="PorownywarkaCenAI_${VERSION}_all.deb"

INDEX_HTML="../Android/index.html"
if [ ! -f "$INDEX_HTML" ]; then
  if [ -f app/index.html ]; then
    INDEX_HTML="app/index.html"
  else
    echo "Brak ../Android/index.html (i app/index.html) — najpierw zbuduj wersję Android." >&2
    exit 1
  fi
fi

if ! command -v dpkg-deb >/dev/null 2>&1; then
  echo "Brak dpkg-deb. Zainstaluj pakiet dpkg-dev." >&2
  exit 1
fi

rm -rf -- build
mkdir -p \
  "build/DEBIAN" \
  "build/usr/bin" \
  "build/usr/share/$APP" \
  "build/usr/share/applications" \
  "build/usr/share/icons/hicolor/scalable/apps" \
  "build/usr/lib/systemd/user" \
  "build/usr/share/doc/$APP"

install -m 755 app/launcher.sh "build/usr/bin/$APP"
install -m 755 app/porownywarka.py "build/usr/share/$APP/porownywarka.py"
install -m 644 app/updater.py "build/usr/share/$APP/updater.py"
install -m 644 app/state.py "build/usr/share/$APP/state.py"
install -m 755 app/weekly_update.py "build/usr/share/$APP/weekly_update.py"
install -m 644 systemd/porownywarka-cen-ai-update.service "build/usr/lib/systemd/user/$APP-update.service"
install -m 644 systemd/porownywarka-cen-ai-update.timer "build/usr/lib/systemd/user/$APP-update.timer"
install -m 644 "$INDEX_HTML" "build/usr/share/$APP/index.html"
printf '%s\n' "$VERSION" > "build/usr/share/$APP/VERSION"
chmod 644 "build/usr/share/$APP/VERSION"
install -m 644 packaging/porownywarka-cen-ai.desktop "build/usr/share/applications/$APP.desktop"
install -m 644 packaging/porownywarka-cen-ai.svg "build/usr/share/icons/hicolor/scalable/apps/$APP.svg"
install -m 644 packaging/copyright "build/usr/share/doc/$APP/copyright"
install -m 644 README.md "build/usr/share/doc/$APP/README.md"
install -m 644 packaging/control "build/DEBIAN/control"
install -m 755 packaging/postinst "build/DEBIAN/postinst"
install -m 755 packaging/postrm "build/DEBIAN/postrm"

SIZE="$(du -sk build/usr | cut -f1)"
sed -i "s/^Installed-Size:.*/Installed-Size: $SIZE/" "build/DEBIAN/control"

dpkg-deb --build --root-owner-group build "$DEB"
find . -maxdepth 1 -type f -name 'PorownywarkaCenAI_*_all.deb' \
  ! -name "$DEB" -delete

mkdir -p Instalatory
cp "$DEB" "Instalatory/$DEB"
find Instalatory -maxdepth 1 -type f -name 'PorownywarkaCenAI_*_all.deb' \
  ! -name "$DEB" -delete

echo
echo "Gotowe: $(pwd)/$DEB"
dpkg-deb -I "$DEB" | sed -n '1,20p'
