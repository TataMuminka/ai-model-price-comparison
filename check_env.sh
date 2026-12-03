#!/usr/bin/env bash
# Sprawdza, czy maszyna ma narzedzia potrzebne do budowy i uruchomienia projektu.
# Uruchom z katalogu projektu: ./check_env.sh
set -uo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

missing_required=0
missing_optional=0

ok()   { printf '  [ok]    %s\n' "$*"; }
warn() { printf '  [uwaga] %s\n' "$*"; missing_optional=$((missing_optional + 1)); }
bad()  { printf '  [brak]  %s\n' "$*"; missing_required=$((missing_required + 1)); }

echo "Projekt: $ROOT"
echo

echo "Python"
if command -v python3 >/dev/null 2>&1; then
  if python3 -c 'import sys; raise SystemExit(0 if sys.version_info >= (3, 8) else 1)' 2>/dev/null; then
    ok "python3 $(python3 -c 'import sys; print(".".join(map(str, sys.version_info[:3])))')"
  else
    bad "python3 jest za stary (wymagane 3.8+)"
  fi
else
  bad "python3 nie jest zainstalowany"
fi

echo
echo "Budowanie pakietu .deb"
if command -v dpkg-deb >/dev/null 2>&1; then
  ok "dpkg-deb"
else
  bad "dpkg-deb (pakiet dpkg-dev)"
fi

echo
echo "Java / Android"
. "$ROOT/Android/android/sdk_env.sh"
if use_jdk; then
  ok "JDK: $JAVA_HOME ($("$JAVA_HOME/bin/javac" -version 2>&1 | awk '{print $2}'))"
else
  bad "JDK 17 lub 21 (ustaw JAVA_HOME albo zainstaluj JDK)"
fi
for cmd in zip; do
  if command -v "$cmd" >/dev/null 2>&1; then
    ok "$cmd"
  else
    bad "$cmd"
  fi
done

if SDK="$(find_android_sdk)"; then
  ok "Android SDK: $SDK"
  if BUILD_TOOLS="$(find_build_tools "$SDK")"; then
    ok "build-tools: $BUILD_TOOLS"
  else
    bad "build-tools (aapt2, d8, zipalign, apksigner) w $SDK"
  fi
  if PLATFORM="$(find_platform "$SDK")"; then
    ok "platforma: $PLATFORM"
  else
    bad "platforma Android (android.jar) w $SDK"
  fi
else
  bad "Android SDK (ustaw ANDROID_HOME albo zainstaluj SDK)"
fi

echo
echo "Aplikacja desktopowa (opcjonalnie, do uruchomienia)"
if python3 -c 'import gi; gi.require_version("Gtk", "3.0"); from gi.repository import Gtk' 2>/dev/null; then
  ok "GTK 3 (python3-gi)"
else
  warn "GTK 3 / python3-gi"
fi
if python3 -c 'import gi; gi.require_version("WebKit2", "4.1"); from gi.repository import WebKit2' 2>/dev/null; then
  ok "WebKitGTK 4.1"
elif python3 -c 'import gi; gi.require_version("WebKit2", "4.0"); from gi.repository import WebKit2' 2>/dev/null; then
  ok "WebKitGTK 4.0"
else
  warn "WebKitGTK 4.1 lub 4.0"
fi
if python3 -c 'import gi; gi.require_version("Secret", "1"); from gi.repository import Secret' 2>/dev/null; then
  ok "libsecret (keyring, opcjonalnie)"
else
  warn "libsecret (opcjonalnie; bez niego klucz trafi do pliku 0600)"
fi

echo
if [ "$missing_required" -eq 0 ]; then
  echo "Srodowisko gotowe do budowania."
else
  echo "Brakuje $missing_required wymaganych elementow. Zainstaluj je i uruchom skrypt ponownie."
fi
if [ "$missing_optional" -gt 0 ]; then
  echo "Uwagi: $missing_optional opcjonalnych elementow (dotyczy uruchomienia aplikacji desktopowej)."
fi

echo
echo "Przyklady instalacji:"
echo "  Debian/Ubuntu: sudo apt install python3 python3-gi gir1.2-gtk-3.0 gir1.2-webkit2-4.1 gir1.2-secret-1 dpkg-dev default-jdk zip"
echo "  Fedora:        sudo dnf install python3 python3-gobject gtk3 webkit2gtk4.1 libsecret dpkg-dev java-21-openjdk-devel zip"
echo "  Android SDK:   zainstaluj przez Android Studio albo cmdline-tools i ustaw ANDROID_HOME"
echo "  Przyklad:      export ANDROID_HOME=\"${HOME:-$PWD}/Android/Sdk\""
echo "  JDK:           wykrywany z JAVA_HOME oraz ~/opt/jdk-*, ~/.jdks, jbr, /usr/lib/jvm"

if [ "$missing_required" -eq 0 ]; then
  exit 0
fi
exit 1
