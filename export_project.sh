#!/usr/bin/env bash
# Tworzy archiwum projektu gotowe do przeniesienia na inna maszyne.
# Domyslnie zapisuje .tar.gz w katalogu nadrzednym.
#
# Uzycie:
#   ./export_project.sh [sciezka/do/archiwum.tar.gz]
set -euo pipefail
cd "$(dirname "$0")"

PROJECT="$(basename "$(pwd)")"
ARCHIVE_BASE="porownywarka-cen-ai"
STAMP="$(date +%Y%m%d-%H%M%S)"
OUT="${1:-$(dirname "$(pwd)")/${ARCHIVE_BASE}-transfer-${STAMP}.tar.gz}"

for cmd in tar gzip; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    echo "Brak narzedzia: $cmd" >&2
    exit 1
  fi
done

OUT_DIR="$(dirname "$OUT")"
mkdir -p "$OUT_DIR"
OUT="$(cd "$OUT_DIR" && pwd)/$(basename "$OUT")"

case "$OUT" in
  "$(pwd)"/*)
    echo "Nie zapisuj archiwum wewnatrz projektu: $OUT" >&2
    exit 1
    ;;
esac

tar -czf "$OUT" \
  --exclude='.git' \
  --exclude='.trash' \
  --exclude='.vscode' \
  --exclude='.idea' \
  --exclude='.DS_Store' \
  --exclude='*.swp' \
  --exclude='__pycache__' \
  --exclude='*/__pycache__' \
  --exclude='*.pyc' \
  --exclude='Android/android/build' \
  --exclude='Android/android/assets' \
  --exclude='Android/android/CenyModeliAI.apk' \
  --exclude='Android/android/CenyModeliAI.apk.idsig' \
  --exclude='Debian/build' \
  --exclude='Debian/app/index.html' \
  -C "$(dirname "$(pwd)")" "$PROJECT"

echo "Archiwum: $OUT"
echo "Rozmiar:  $(du -h "$OUT" | cut -f1)"
echo
echo "Uwaga: archiwum zawiera Android/android/debug.keystore."
echo "Zachowaj go, aby kolejne wersje APK mialy ten sam podpis."
