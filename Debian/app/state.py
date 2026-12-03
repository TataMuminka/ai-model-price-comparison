#!/usr/bin/env python3
"""Historia cen i alerty cenowe dla wersji Debian."""

from __future__ import annotations

import json
import os
from datetime import datetime, timezone
from pathlib import Path

MAX_POINTS = 60
SNAPSHOT_INTERVAL_SECONDS = 7 * 24 * 60 * 60
ALERT_COOLDOWN_SECONDS = 24 * 60 * 60


def state_path() -> Path:
    base = os.environ.get("XDG_DATA_HOME")
    root = Path(base) if base else Path.home() / ".local" / "share"
    return root / "porownywarka-cen-ai" / "price_state.json"


def empty() -> dict:
    return {"history": {}, "alerts": [], "triggered": []}


def load(path: Path | None = None) -> dict:
    target = path or state_path()
    try:
        data = json.loads(target.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return empty()
    if not isinstance(data, dict):
        return empty()
    data.setdefault("history", {})
    data.setdefault("alerts", [])
    data.setdefault("triggered", [])
    return data


def save(payload: dict, path: Path | None = None) -> None:
    target = path or state_path()
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(payload, ensure_ascii=False, indent=1), encoding="utf-8")


def record(rows_payload: dict, path: Path | None = None) -> dict:
    data = load(path)
    history = data.get("history") or {}
    now = datetime.now(timezone.utc)
    now_ts = now.timestamp()

    for row in rows_payload.get("rows", []):
        if not isinstance(row, dict):
            continue
        key = f"{row.get('provider')}|{row.get('id')}"
        points = history.get(key) or []
        current_in = _number(row.get("input"))
        current_out = _number(row.get("output"))
        append = not points
        if points:
            last = points[-1] if isinstance(points[-1], dict) else {}
            last_ts = _parse_time(last.get("t"))
            changed = not _same(last.get("input"), current_in) or not _same(
                last.get("output"), current_out
            )
            append = changed or (now_ts - last_ts > SNAPSHOT_INTERVAL_SECONDS)
        if append:
            points.append(
                {
                    "t": now.isoformat(timespec="seconds"),
                    "input": current_in,
                    "output": current_out,
                }
            )
            del points[:-MAX_POINTS]
            history[key] = points

    data["history"] = history
    _evaluate_alerts(data, rows_payload, now_ts)
    save(data, path)
    return data


def save_alert(alert: dict, path: Path | None = None) -> dict:
    data = load(path)
    alerts = data.get("alerts") or []
    _remove_alert(alerts, alert.get("provider"), alert.get("id"), alert.get("metric"))
    alert.setdefault("created", datetime.now(timezone.utc).isoformat(timespec="seconds"))
    alerts.append(alert)
    data["alerts"] = alerts
    save(data, path)
    return data


def delete_alert(provider: str, model_id: str, metric: str, path: Path | None = None) -> dict:
    data = load(path)
    alerts = data.get("alerts") or []
    _remove_alert(alerts, provider, model_id, metric)
    data["alerts"] = alerts
    save(data, path)
    return data


def clear_triggered(path: Path | None = None) -> dict:
    data = load(path)
    data["triggered"] = []
    save(data, path)
    return data


def _evaluate_alerts(data: dict, rows_payload: dict, now_ts: float) -> None:
    alerts = data.get("alerts") or []
    triggered = data.get("triggered") or []
    rows = rows_payload.get("rows", [])
    for alert in alerts:
        if not isinstance(alert, dict) or not alert.get("enabled", True):
            continue
        provider = alert.get("provider")
        model_id = alert.get("id")
        metric = alert.get("metric", "input")
        below = _number(alert.get("below"))
        if below is None:
            continue
        row = next(
            (
                item for item in rows
                if isinstance(item, dict)
                and item.get("provider") == provider
                and item.get("id") == model_id
            ),
            None,
        )
        if row is None:
            continue
        value = _number(row.get(metric))
        if value is None or value >= below:
            continue
        if _recently_triggered(triggered, provider, model_id, metric, now_ts):
            continue
        triggered.append(
            {
                "provider": provider,
                "id": model_id,
                "name": row.get("name") or alert.get("name") or model_id,
                "metric": metric,
                "below": below,
                "price": value,
                "t": datetime.now(timezone.utc).isoformat(timespec="seconds"),
            }
        )
    del triggered[:-20]
    data["triggered"] = triggered


def _recently_triggered(triggered: list, provider, model_id, metric, now_ts: float) -> bool:
    for item in triggered:
        if not isinstance(item, dict):
            continue
        if (
            item.get("provider") == provider
            and item.get("id") == model_id
            and item.get("metric") == metric
            and now_ts - _parse_time(item.get("t")) < ALERT_COOLDOWN_SECONDS
        ):
            return True
    return False


def _remove_alert(alerts: list, provider, model_id, metric) -> None:
    alerts[:] = [
        item for item in alerts
        if not (
            isinstance(item, dict)
            and item.get("provider") == provider
            and item.get("id") == model_id
            and item.get("metric") == metric
        )
    ]


def _number(value) -> float | None:
    if value is None or value == "":
        return None
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def _same(a, b) -> bool:
    left = _number(a)
    right = _number(b)
    if left is None or right is None:
        return left is None and right is None
    return abs(left - right) < 0.0000001


def _parse_time(value) -> float:
    if not value:
        return 0.0
    try:
        normalized = str(value).replace("Z", "+00:00")
        return datetime.fromisoformat(normalized).timestamp()
    except (TypeError, ValueError):
        return 0.0
