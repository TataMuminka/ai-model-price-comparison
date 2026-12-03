#!/usr/bin/env python3
"""Cotygodniowa aktualizacja cache dla wersji Debian (systemd user timer)."""

from __future__ import annotations

import json
import sys

import state
import updater
from porownywarka import cache_path, load_unlid_key


def main() -> int:
    path = cache_path()
    old = None
    try:
        old = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        old = None

    try:
        fresh = updater.fetch_all(load_unlid_key() or None)
    except Exception as exc:  # noqa: BLE001
        print(f"Nie udało się pobrać danych: {exc}", file=sys.stderr)
        return 1

    merged = updater.merge_with_cache(fresh, old)
    updater.save(merged, path)
    state.record(merged)
    errors = merged.get("errors") or {}
    print(f"Zapisano {len(merged.get('rows', []))} modeli do {path}")
    if errors:
        print("Błędy providerów: " + ", ".join(errors.keys()))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
