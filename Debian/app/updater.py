#!/usr/bin/env python3
"""Lokalny updater cen dla wersji Debian.

Pobiera dane bezposrednio z publicznych API providerow i zapisuje je
w wspolnym schemacie JSON. Nie wymaga GitHuba, serwera ani konta.
"""

from __future__ import annotations

import argparse
import html
import json
import os
import re
import sys
import time
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/126 Safari/537.36"
SCHEMA_VERSION = 1


def fetch(url: str, bearer: str | None = None) -> str:
    last: Exception | None = None
    headers = {"User-Agent": UA, "Accept": "*/*"}
    if bearer:
        headers["Authorization"] = f"Bearer {bearer}"
    for attempt in range(3):
        try:
            request = urllib.request.Request(url, headers=headers)
            with urllib.request.urlopen(request, timeout=45) as response:
                return response.read().decode("utf-8", errors="replace")
        except Exception as exc:  # noqa: BLE001
            last = exc
            if attempt < 2:
                time.sleep(1 << attempt)
    raise last if last is not None else RuntimeError("Nieznany błąd pobierania")


def fetch_json(url: str, bearer: str | None = None):
    return json.loads(fetch(url, bearer=bearer))


def to_float(value) -> float | None:
    if value is None or value == "":
        return None
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def strip_tags(value: str) -> str:
    return html.unescape(re.sub(r"<[^>]+>", " ", value)).strip()


def venice_rows() -> list[dict]:
    data = fetch_json("https://api.venice.ai/api/v1/models")
    rows = []
    for model in data.get("data", []):
        if model.get("type") != "text":
            continue
        spec = model.get("model_spec") or {}
        pricing = spec.get("pricing") or {}

        def usd(key: str):
            node = pricing.get(key) or {}
            if isinstance(node, dict):
                return to_float(node.get("usd"))
            return to_float(node)

        model_id = model.get("id") or ""
        rows.append(
            {
                "provider": "Venice",
                "name": model.get("name") or spec.get("name") or model_id,
                "id": model_id,
                "input": usd("input"),
                "output": usd("output"),
                "cached": usd("cache_input"),
                "context": spec.get("availableContextTokens") or model.get("context_length"),
                "url": f"https://venice.ai/chat?model={model_id}",
                "status": "offline" if model.get("offline") else "live",
            }
        )
    return rows


def openrouter_rows() -> list[dict]:
    data = fetch_json("https://openrouter.ai/api/v1/models")
    rows = []
    for model in data.get("data", []):
        pricing = model.get("pricing") or {}

        def per_m(key: str):
            value = to_float(pricing.get(key))
            return None if value is None else value * 1_000_000

        model_id = model.get("id") or ""
        rows.append(
            {
                "provider": "OpenRouter",
                "name": model.get("name") or model_id,
                "id": model_id,
                "input": per_m("prompt"),
                "output": per_m("completion"),
                "cached": per_m("input_cache_read"),
                "context": model.get("context_length"),
                "url": f"https://openrouter.ai/{model_id}",
                "status": "live",
            }
        )
    return rows


UNLID_ROW_RE = re.compile(r'<tr id="(?P<id>[^"]+)"(?P<attrs>[^>]*)>', re.S)
UNLID_ATTR_RE = re.compile(r'data-(name|in|out|cached|ctx|max|ok|rel)="([^"]*)"')


def first_float(data: dict, *keys: str) -> float | None:
    for key in keys:
        value = to_float(data.get(key))
        if value is not None:
            return value
    return None


def unlid_rows(unlid_key: str | None = None) -> list[dict]:
    if unlid_key:
        try:
            rows = unlid_rows_api(unlid_key)
            if rows:
                return rows
        except Exception:  # noqa: BLE001 - fallback do scrapingu
            pass
    return unlid_rows_scrape()


def unlid_rows_api(unlid_key: str) -> list[dict]:
    data = fetch_json("https://api.unlid.ai/v1/models", bearer=unlid_key)
    rows = []
    for model in data.get("data", []):
        meta = model.get("unlid") or {}
        pricing = meta.get("pricing") or model.get("pricing") or {}
        model_id = model.get("id") or ""
        status = meta.get("status", "live")
        if meta.get("available") is False:
            status = "paused"
        rows.append(
            {
                "provider": "Unlid",
                "name": meta.get("name") or model_id,
                "id": model_id,
                "input": first_float(pricing, "input_usd_per_m", "input", "input_per_m"),
                "output": first_float(pricing, "output_usd_per_m", "output", "output_per_m"),
                "cached": first_float(
                    pricing, "cached_input_usd_per_m", "cache_read_usd_per_m", "cached"
                ),
                "context": meta.get("context_length") or model.get("context_length"),
                "url": f"https://unlid.ai/models/{model_id}",
                "status": status,
            }
        )
    return rows


def unlid_rows_scrape() -> list[dict]:
    page = fetch("https://unlid.ai/models")
    rows = []
    for match in UNLID_ROW_RE.finditer(page):
        attrs = dict(UNLID_ATTR_RE.findall(match.group("attrs")))
        model_id = match.group("id")
        block_end = page.find("</tr>", match.end())
        block = page[match.start() : block_end if block_end != -1 else match.end()]
        title_match = re.search(r'<a class="tname"[^>]*>(.*?)</a>', block, re.S)
        display = strip_tags(title_match.group(1)) if title_match else attrs.get("name", model_id)
        rows.append(
            {
                "provider": "Unlid",
                "name": display,
                "id": model_id,
                "input": to_float(attrs.get("in")),
                "output": to_float(attrs.get("out")),
                "cached": to_float(attrs.get("cached")),
                "context": int(attrs["ctx"]) if attrs.get("ctx", "").isdigit() else None,
                "url": f"https://unlid.ai/models/{model_id}",
                "status": "paused" if not attrs.get("ok") else "live",
            }
        )
    return rows


def deepinfra_rows() -> list[dict]:
    data = fetch_json("https://api.deepinfra.com/v1/models")
    rows = []
    for model in data.get("data", []):
        meta = model.get("metadata") or {}
        pricing = meta.get("pricing") or {}
        input_price = to_float(pricing.get("input_tokens"))
        output_price = to_float(pricing.get("output_tokens"))
        if input_price is None or output_price is None:
            continue
        model_id = model.get("id") or ""
        short_name = model_id.split("/")[-1] if "/" in model_id else model_id
        rows.append(
            {
                "provider": "DeepInfra",
                "name": short_name,
                "id": model_id,
                "input": input_price,
                "output": output_price,
                "cached": to_float(pricing.get("cache_read_tokens")),
                "context": meta.get("context_length"),
                "url": f"https://deepinfra.com/{model_id}",
                "status": "live",
            }
        )
    return rows


def per_million_from_per_k(value) -> float | None:
    number = to_float(value)
    return None if number is None else number * 1000.0


def nanogpt_rows() -> list[dict]:
    data = fetch_json("https://nano-gpt.com/api/models")
    models = (data.get("models") or {}).get("text") or {}
    rows = []
    for key, model in models.items():
        if not isinstance(model, dict) or not model.get("visible", True):
            continue
        model_id = model.get("model") or key
        name = model.get("name") or model_id
        pricing = model.get("pricing") or {}
        effective = (model.get("effective_pricing") or {}).get("effective_price") or {}
        input_price = to_float(model.get("input_price_per_million"))
        output_price = to_float(model.get("output_price_per_million"))
        if input_price is None:
            input_price = per_million_from_per_k(effective.get("inputPer1kTokens"))
        if output_price is None:
            output_price = per_million_from_per_k(effective.get("outputPer1kTokens"))
        cached = per_million_from_per_k(pricing.get("cacheReadInputPer1kTokens"))
        if cached is None:
            cached = per_million_from_per_k(effective.get("cacheReadInputPer1kTokens"))
        context = model.get("maxInputTokens") or model.get("maxOutputTokens")
        rows.append(
            {
                "provider": "nanoGPT",
                "name": name,
                "id": model_id,
                "input": input_price,
                "output": output_price,
                "cached": cached,
                "context": context,
                "url": f"https://nano-gpt.com/models/text/{model_id}",
                "status": "live",
            }
        )
    return rows


def fetch_all(unlid_key: str | None = None) -> dict:
    sources = [
        ("Venice", venice_rows),
        ("OpenRouter", openrouter_rows),
        ("Unlid", lambda: unlid_rows(unlid_key)),
        ("DeepInfra", deepinfra_rows),
        ("nanoGPT", nanogpt_rows),
    ]
    rows: list[dict] = []
    counts: dict[str, int] = {}
    errors: dict[str, str] = {}
    for name, loader in sources:
        try:
            loaded = loader()
            if not loaded:
                raise RuntimeError("0 modeli")
        except Exception as exc:  # noqa: BLE001
            errors[name] = str(exc) or exc.__class__.__name__
            loaded = []
        counts[name] = len(loaded)
        rows.extend(loaded)

    rows.sort(key=lambda row: (row["provider"].lower(), (row["name"] or "").lower()))
    return {
        "schemaVersion": SCHEMA_VERSION,
        "generated": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "providers": [name for name, _ in sources],
        "counts": counts,
        "rows": rows,
        "errors": errors,
    }


def merge_with_cache(fresh: dict, old: dict | None) -> dict:
    errors = fresh.get("errors") or {}
    if not errors or not isinstance(old, dict):
        return fresh
    old_rows = old.get("rows")
    fresh_rows = fresh.get("rows")
    if not isinstance(old_rows, list) or not isinstance(fresh_rows, list):
        return fresh

    failed = set(errors)
    # Wszystkie zrodla zawiodly: dane pochodza w calosci ze starego cache, wiec
    # znacznik czasu zostaje bez zmian i is_stale() wymusi ponowienie.
    if not fresh_rows and isinstance(old.get("generated"), str) and old["generated"]:
        fresh["generated"] = old["generated"]
    merged = list(fresh_rows)
    merged.extend(
        row for row in old_rows
        if isinstance(row, dict) and row.get("provider") in failed
    )
    fresh["rows"] = merged
    providers = fresh.get("providers") or []
    fresh["counts"] = {
        provider: sum(1 for row in merged if row.get("provider") == provider)
        for provider in providers
    }
    return fresh


def save(payload: dict, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=1), encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description="Aktualizuje lokalny cennik modeli AI.")
    parser.add_argument("--output", type=Path, help="Zapisz wynik do pliku JSON.")
    parser.add_argument("--check", action="store_true", help="Tylko sprawdz i wypisz liczby.")
    parser.add_argument(
        "--unlid-key",
        default=os.environ.get("UNLID_API_KEY"),
        help="Opcjonalny klucz Unlid tylko do GET /v1/models (domyslnie UNLID_API_KEY).",
    )
    args = parser.parse_args()

    try:
        payload = fetch_all(args.unlid_key)
    except Exception as exc:  # noqa: BLE001
        print(f"Błąd pobierania: {exc}", file=sys.stderr)
        return 1

    if args.output:
        save(payload, args.output)

    if args.check or not args.output:
        print(f"generated={payload['generated']}")
        for name, count in payload["counts"].items():
            print(f"{name:12s} {count:4d}")
        print(f"razem        {len(payload['rows']):4d}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
