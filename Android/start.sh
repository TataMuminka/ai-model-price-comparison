#!/usr/bin/env bash
cd "$(dirname "$0")"
if command -v xdg-open >/dev/null 2>&1; then
  xdg-open index.html
elif command -v open >/dev/null 2>&1; then
  open index.html
else
  echo "Otwórz recznie: $(pwd)/index.html"
fi
