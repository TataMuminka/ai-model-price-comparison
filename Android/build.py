#!/usr/bin/env python3
"""Pobiera cenniki modeli z Venice.ai, OpenRouter, Unlid, DeepInfra i nanoGPT
i zapisuje data.js.

Uzywa tylko biblioteki standardowej. Uruchom:
    python3 build.py

Potem otworz index.html w przegladarce.
"""

from __future__ import annotations

import html
import json
import re
import sys
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DATA_JS = ROOT / "data.js"
DATA_JSON = ROOT / "data.json"
TEMPLATE = ROOT / "template.html"
INDEX_HTML = ROOT / "index.html"

UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126 Safari/537.36"


def fetch(url: str) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "*/*"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        return resp.read().decode("utf-8", errors="replace")


def fetch_json(url: str):
    return json.loads(fetch(url))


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


UNLID_ROW_RE = re.compile(
    r'<tr id="(?P<id>[^"]+)"(?P<attrs>[^>]*)>',
    re.S,
)
UNLID_ATTR_RE = re.compile(r'data-(name|in|out|cached|ctx|max|ok|rel)="([^"]*)"')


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


def unlid_rows() -> list[dict]:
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


def main() -> int:
    sources = [
        ("Venice", venice_rows),
        ("OpenRouter", openrouter_rows),
        ("Unlid", unlid_rows),
        ("DeepInfra", deepinfra_rows),
        ("nanoGPT", nanogpt_rows),
    ]

    all_rows: list[dict] = []
    counts: dict[str, int] = {}
    errors: dict[str, str] = {}
    for name, loader in sources:
        try:
            rows = loader()
            if not rows:
                raise RuntimeError("0 modeli")
        except Exception as exc:  # noqa: BLE001 - pokazujemy czytelny blad
            print(f"[BLAD] {name}: {exc}", file=sys.stderr)
            errors[name] = str(exc) or exc.__class__.__name__
            rows = []
        counts[name] = len(rows)
        all_rows.extend(rows)
        print(f"{name:12s} {len(rows):4d} modeli")

    # Nie trac ostatnich dobrych danych, jesli provider chwilowo zawiodl.
    fresh_rows = len(all_rows)
    previous_generated = None
    if errors and DATA_JSON.exists():
        try:
            previous = json.loads(DATA_JSON.read_text(encoding="utf-8"))
            previous_rows = previous.get("rows", [])
            failed = set(errors)
            all_rows.extend(
                row for row in previous_rows
                if isinstance(row, dict) and row.get("provider") in failed
            )
            previous_generated = previous.get("generated")
        except (OSError, ValueError):
            pass

    generated = datetime.now(timezone.utc).isoformat(timespec="seconds")
    if errors and fresh_rows == 0 and isinstance(previous_generated, str) and previous_generated:
        # Wszystkie zrodla zawiodly — zostaw stary znacznik czasu, zeby nie
        # udawac, ze dane sa swieze.
        generated = previous_generated

    all_rows.sort(key=lambda row: (row["provider"].lower(), (row["name"] or "").lower()))
    counts = {
        name: sum(1 for row in all_rows if row.get("provider") == name)
        for name, _ in sources
    }
    payload = {
        "schemaVersion": 1,
        "generated": generated,
        "providers": [name for name, _ in sources],
        "counts": counts,
        "rows": all_rows,
        "errors": errors,
    }

    if not all_rows:
        print("Brak danych z jakiegokolwiek zrodla.", file=sys.stderr)
        return 1

    payload_json = json.dumps(payload, ensure_ascii=False).replace("</", "<\\/")
    DATA_JSON.write_text(json.dumps(payload, ensure_ascii=False, indent=1), encoding="utf-8")
    DATA_JS.write_text("window.PRICE_DATA = " + payload_json + ";\n", encoding="utf-8")

    if TEMPLATE.exists():
        template = TEMPLATE.read_text(encoding="utf-8")
        inline = "window.PRICE_DATA = " + payload_json + ";"
        INDEX_HTML.write_text(
            template.replace("/*__PRICE_DATA__*/", inline),
            encoding="utf-8",
        )
        print(f"Zapisano samodzielny {INDEX_HTML.name}")
    else:
        print(f"[UWAGA] Brak {TEMPLATE.name}; nie odswiezono {INDEX_HTML.name}", file=sys.stderr)

    print(f"Zapisano {len(all_rows)} rekordow do {DATA_JS.name} i {DATA_JSON.name}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
