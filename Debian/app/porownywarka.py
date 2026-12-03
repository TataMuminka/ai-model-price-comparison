#!/usr/bin/env python3
"""Porownywarka cen modeli AI - wersja desktopowa dla Debiana.

Uruchamia lokalny interfejs HTML w oknie WebKitGTK i aktualizuje ceny
bezposrednio z publicznych API providerow. Nie wymaga serwera ani GitHuba.
"""

from __future__ import annotations

import json
import os
import sys
import threading
import webbrowser
from datetime import datetime, timezone
from pathlib import Path

import state
import updater

APP_NAME = "Porównywarka cen AI"
APP_ID = "porownywarka-cen-ai"
APP_DIR = Path(__file__).resolve().parent
INDEX = APP_DIR / "index.html"
ICON_CANDIDATES = [
    Path("/usr/share/icons/hicolor/scalable/apps/porownywarka-cen-ai.svg"),
    APP_DIR / "porownywarka-cen-ai.svg",
]
MAX_CACHE_AGE_SECONDS = 7 * 24 * 60 * 60
REQUIRED_PROVIDERS = {"Venice", "OpenRouter", "Unlid", "DeepInfra", "nanoGPT"}
APP_VERSION_FALLBACK = "2.0.0"


def read_app_version() -> str:
    try:
        value = (APP_DIR / "VERSION").read_text(encoding="utf-8").strip()
        if value:
            return value
    except OSError:
        pass
    return APP_VERSION_FALLBACK


APP_VERSION = read_app_version()


def cache_path() -> Path:
    base = os.environ.get("XDG_DATA_HOME")
    root = Path(base) if base else Path.home() / ".local" / "share"
    return root / APP_ID / "prices.json"


def key_path() -> Path:
    base = os.environ.get("XDG_CONFIG_HOME")
    root = Path(base) if base else Path.home() / ".config"
    return root / APP_ID / "unlid_key"


SECRET_ATTRIBUTES = {"service": APP_ID, "key": "unlid"}


def _secret_api():
    try:
        import gi

        gi.require_version("Secret", "1")
        from gi.repository import Secret

        schema = Secret.Schema.new(
            APP_ID,
            Secret.SchemaFlags.NONE,
            {
                "service": Secret.SchemaAttributeType.STRING,
                "key": Secret.SchemaAttributeType.STRING,
            },
        )
        return Secret, schema
    except Exception:
        return None, None


def load_unlid_key() -> str:
    secret, schema = _secret_api()
    if secret is not None:
        try:
            value = secret.password_lookup_sync(schema, SECRET_ATTRIBUTES, None)
            if value:
                return value.strip()
        except Exception:
            pass
    try:
        return key_path().read_text(encoding="utf-8").strip()
    except OSError:
        return ""


def save_unlid_key(value: str) -> None:
    key = (value or "").strip()
    path = key_path()
    secret, schema = _secret_api()

    if not key:
        if secret is not None:
            try:
                secret.password_clear_sync(schema, SECRET_ATTRIBUTES, None)
            except Exception:
                pass
        try:
            path.unlink()
        except OSError:
            pass
        return

    if secret is not None:
        try:
            if secret.password_store_sync(
                schema,
                SECRET_ATTRIBUTES,
                secret.COLLECTION_DEFAULT,
                "Porównywarka cen AI — klucz Unlid",
                key,
                None,
            ):
                try:
                    path.unlink()
                except OSError:
                    pass
                return
        except Exception:
            pass

    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(key + "\n", encoding="utf-8")
    try:
        path.chmod(0o600)
    except OSError:
        pass


def open_in_browser() -> int:
    if not INDEX.exists():
        print(f"Brak pliku: {INDEX}", file=sys.stderr)
        return 1
    webbrowser.open(INDEX.as_uri())
    return 0


def parse_generated(value: str | None) -> float:
    if not value:
        return 0.0
    try:
        normalized = value.replace("Z", "+00:00")
        return datetime.fromisoformat(normalized).timestamp()
    except (TypeError, ValueError):
        return 0.0


def is_stale(payload: dict) -> bool:
    generated = parse_generated(payload.get("generated"))
    if generated <= 0:
        return True
    return (datetime.now(timezone.utc).timestamp() - generated) > MAX_CACHE_AGE_SECONDS


def has_required_providers(payload: dict) -> bool:
    providers = payload.get("providers") or []
    return all(name in providers for name in REQUIRED_PROVIDERS)


class App:
    def __init__(self) -> None:
        import gi

        gi.require_version("Gtk", "3.0")
        gi.require_version("Gdk", "3.0")
        from gi.repository import Gdk, GLib, Gtk

        self.GLib = GLib
        self.Gtk = Gtk
        self.WebKit2 = None
        for version in ("4.1", "4.0"):
            try:
                gi.require_version("WebKit2", version)
                from gi.repository import WebKit2  # type: ignore[no-redef]
                self.WebKit2 = WebKit2
                break
            except (ValueError, ImportError):
                self.WebKit2 = None

        if self.WebKit2 is None:
            raise RuntimeError("WebKit2 niedostępny")

        self.cache_file = cache_path()
        self.unlid_key = load_unlid_key()
        self.refreshing = False
        self.page_loaded = False

        self.window = Gtk.Window(title=APP_NAME)
        self.window.set_default_size(1200, 850)
        # WM_CLASS: instance (prgname) i klasa okna, zgodne z StartupWMClass
        # w pliku .desktop. Zastepuje wycofane Gtk.Window.set_wmclass.
        GLib.set_prgname(APP_ID)
        try:
            Gdk.set_program_class(APP_NAME)
        except Exception:
            pass

        for icon in ICON_CANDIDATES:
            if icon.exists():
                try:
                    self.window.set_icon_from_file(str(icon))
                except Exception:
                    pass
                break

        header = Gtk.HeaderBar()
        header.set_show_close_button(True)
        header.props.title = APP_NAME

        refresh = Gtk.Button.new_from_icon_name("view-refresh-symbolic", Gtk.IconSize.BUTTON)
        refresh.set_tooltip_text("Sprawdź aktualizacje (Ctrl+R)")
        refresh.connect("clicked", lambda *_: self.refresh_data(auto=False))
        header.pack_end(refresh)

        self.window.set_titlebar(header)

        self.web = self.WebKit2.WebView()
        settings = self.web.get_settings()
        settings.set_enable_javascript(True)
        settings.set_enable_smooth_scrolling(True)
        settings.set_enable_developer_extras(False)

        manager = self.web.get_user_content_manager()
        manager.register_script_message_handler("refresh")
        manager.connect("script-message-received::refresh", lambda *_: self.refresh_data(auto=False))
        manager.register_script_message_handler("unlid_save")
        manager.connect("script-message-received::unlid_save", self.on_unlid_save)
        manager.register_script_message_handler("unlid_clear")
        manager.connect("script-message-received::unlid_clear", self.on_unlid_clear)
        manager.register_script_message_handler("alert_save")
        manager.connect("script-message-received::alert_save", self.on_alert_save)
        manager.register_script_message_handler("alert_delete")
        manager.connect("script-message-received::alert_delete", self.on_alert_delete)
        manager.register_script_message_handler("alert_clear")
        manager.connect("script-message-received::alert_clear", self.on_alert_clear)
        manager.register_script_message_handler("theme-dark")
        manager.connect("script-message-received::theme-dark", lambda *_: self.set_gtk_dark(True))
        manager.register_script_message_handler("theme-light")
        manager.connect("script-message-received::theme-light", lambda *_: self.set_gtk_dark(False))

        self.web.connect("decide-policy", self.on_decide_policy)
        self.web.connect("load-changed", self.on_load_changed)
        self.web.connect("notify::title", self.on_title_changed)
        self.web.load_uri(INDEX.as_uri())

        self.window.add(self.web)
        self.window.connect("destroy", Gtk.main_quit)

        accel = Gtk.AccelGroup()
        self.window.add_accel_group(accel)
        shortcuts = (
            ("<Control>r", lambda *_: self.refresh_data(auto=False)),
            ("<Control>q", lambda *_: Gtk.main_quit()),
        )
        for accel_string, callback in shortcuts:
            key, mod = Gtk.accelerator_parse(accel_string)
            if key:
                accel.connect(key, mod, Gtk.AccelFlags.VISIBLE, callback)

        self.window.show_all()

    def on_decide_policy(self, _web_view, decision, decision_type):
        if decision_type == self.WebKit2.PolicyDecisionType.NAVIGATION_ACTION:
            uri = decision.get_navigation_action().get_request().get_uri()
            if uri.startswith("http://") or uri.startswith("https://"):
                self.Gtk.show_uri_on_window(
                    self.window, uri, self.Gtk.get_current_event_time()
                )
                decision.ignore()
                return True
        return False

    def on_title_changed(self, web_view, _pspec) -> None:
        # Tytul okna pochodzi z dokumentu, wiec zmienia sie z wybranym jezykiem.
        title = web_view.get_title()
        if title:
            self.window.set_title(title)

    def on_load_changed(self, _web_view, event):
        if event == self.WebKit2.LoadEvent.FINISHED:
            self.page_loaded = True
            self.load_cached_data()
            self.inject_state()
            self.inject_settings_state()
            self.maybe_auto_refresh()

    def set_gtk_dark(self, dark: bool) -> None:
        settings = self.Gtk.Settings.get_default()
        if settings is not None:
            settings.set_property("gtk-application-prefer-dark-theme", bool(dark))

    def load_cached_data(self) -> None:
        if not self.cache_file.exists():
            return
        try:
            payload = json.loads(self.cache_file.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            return
        if not isinstance(payload, dict) or not isinstance(payload.get("rows"), list):
            return
        self.set_price_data(payload)

    def maybe_auto_refresh(self) -> None:
        if not self.cache_file.exists():
            self.refresh_data(auto=True)
            return
        try:
            payload = json.loads(self.cache_file.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            self.refresh_data(auto=True)
            return
        if is_stale(payload) or not has_required_providers(payload):
            self.refresh_data(auto=True)

    def refresh_data(self, auto: bool) -> None:
        if self.refreshing:
            return
        self.refreshing = True
        if not auto:
            self.set_status({"code": "fetching"}, False)
        threading.Thread(target=self.fetch_worker, daemon=True).start()

    def fetch_worker(self) -> None:
        try:
            payload = self.merge_with_cache(updater.fetch_all(self.unlid_key or None))
        except Exception as exc:  # noqa: BLE001
            self.GLib.idle_add(self.on_fetch_error, str(exc))
            return

        try:
            updater.save(payload, self.cache_file)
            state.record(payload)
        except Exception as exc:  # noqa: BLE001
            self.GLib.idle_add(self.on_save_error, str(exc))
            return

        self.GLib.idle_add(self.on_fetch_success, payload)

    def merge_with_cache(self, fresh: dict) -> dict:
        old = None
        if self.cache_file.exists():
            try:
                old = json.loads(self.cache_file.read_text(encoding="utf-8"))
            except (OSError, ValueError):
                old = None
        return updater.merge_with_cache(fresh, old)

    def on_fetch_success(self, payload: dict) -> bool:
        self.refreshing = False
        self.set_price_data(payload)
        self.inject_state()
        self.inject_settings_state()
        total = len(payload.get("rows", []))
        errors = payload.get("errors") or {}
        if not errors:
            self.set_status({"code": "updated", "params": {"total": total}}, False)
        else:
            summary = ", ".join(errors.keys())
            providers = payload.get("providers") or []
            if len(errors) >= len(providers):
                self.set_status({"code": "failed", "params": {"list": summary}}, True)
            else:
                self.set_status(
                    {"code": "partial", "params": {"total": total, "list": summary}},
                    False,
                )
        return False

    def on_fetch_error(self, message: str) -> bool:
        self.refreshing = False
        self.set_status({"code": "error", "params": {"message": message}}, True)
        return False

    def on_save_error(self, message: str) -> bool:
        self.refreshing = False
        self.set_status({"code": "cache_error", "params": {"message": message}}, True)
        return False

    def set_price_data(self, payload: dict) -> None:
        if not self.page_loaded:
            return
        encoded = json.dumps(payload, ensure_ascii=False).replace("</", "<\\/")
        self.run_js(f"window.setPriceData({encoded});")

    def inject_state(self) -> None:
        if not self.page_loaded:
            return
        encoded = json.dumps(state.load(), ensure_ascii=False).replace("</", "<\\/")
        self.run_js(f"window.setAppState({encoded});")

    def inject_settings_state(self) -> None:
        if not self.page_loaded:
            return
        has_key = "true" if load_unlid_key() else "false"
        version = json.dumps(APP_VERSION)
        self.run_js(
            f"window.setSettingsState({{hasKey:{has_key},version:{version}}});"
        )

    def _message_text(self, result) -> str:
        try:
            return result.get_js_value().to_string()
        except Exception:
            return ""

    def on_unlid_save(self, _manager, result) -> None:
        value = self._message_text(result).strip()
        if value:
            save_unlid_key(value)
            self.unlid_key = load_unlid_key()
            self.inject_settings_state()
            self.refresh_data(auto=False)

    def on_unlid_clear(self, _manager, _result) -> None:
        save_unlid_key("")
        self.unlid_key = ""
        self.inject_settings_state()
        self.refresh_data(auto=False)

    def _message_json(self, result) -> dict:
        try:
            text = result.get_js_value().to_string()
            value = json.loads(text)
            return value if isinstance(value, dict) else {}
        except Exception:
            return {}

    def on_alert_save(self, _manager, result) -> None:
        alert = self._message_json(result)
        if alert:
            state.save_alert(alert)
            self.inject_state()

    def on_alert_delete(self, _manager, result) -> None:
        payload = self._message_json(result)
        if payload:
            state.delete_alert(
                payload.get("provider", ""),
                payload.get("id", ""),
                payload.get("metric", "input"),
            )
            self.inject_state()

    def on_alert_clear(self, _manager, _result) -> None:
        state.clear_triggered()
        self.inject_state()

    def set_status(self, payload, error: bool) -> None:
        # Kod komunikatu jest tlumaczony w warstwie HTML (wybor jezyka w UI).
        if not self.page_loaded:
            return
        encoded = json.dumps(payload, ensure_ascii=False).replace("</", "<\\/")
        self.run_js(f"window.setUpdateStatus({encoded}, {str(error).lower()});")

    def run_js(self, script: str) -> None:
        # evaluate_javascript od WebKitGTK 2.40; run_javascript jest wycofane.
        try:
            evaluate = getattr(self.web, "evaluate_javascript", None)
            if evaluate is not None:
                evaluate(script, -1, None, None, None, None, None)
            else:
                self.web.run_javascript(script, None, None, None)
        except Exception:
            pass

    def run(self) -> int:
        self.Gtk.main()
        return 0


def main() -> int:
    if "--check" in sys.argv:
        size = INDEX.stat().st_size if INDEX.exists() else 0
        print(f"APP_DIR={APP_DIR}")
        print(f"INDEX={INDEX} exists={INDEX.exists()} size={size}")
        print(f"CACHE={cache_path()}")
        return 0 if INDEX.exists() else 1

    if not INDEX.exists():
        print(f"Brak pliku: {INDEX}", file=sys.stderr)
        return 1

    try:
        app = App()
    except Exception:
        return open_in_browser()
    return app.run()


if __name__ == "__main__":
    raise SystemExit(main())
