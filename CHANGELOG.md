# Changelog

All notable changes to this project are documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.1.1] - 2026-12-24

### Fixed

- Android: the weekly background update never ran (`JobScheduler` threw `SecurityException` because `ACCESS_NETWORK_STATE` was missing from the manifest).
- Android: the cache timestamp written by the desktop app (`+00:00`) failed to parse, so the app refreshed on every start.
- When every provider failed, the merged payload took the current time as `generated`; the cached data looked fresh and the app did not retry for 7 days. Fixed in `Debian/app/updater.py`, `Android/build.py` and `PriceRepository.java`.

### Changed

- `build_apk.sh` no longer falls back to a debug keystore: signing credentials must be passed via `KEYSTORE`, `STORE_PASS`, `KEY_ALIAS`, `KEY_PASS`; `SIGN_APK=0` builds an unsigned APK.
- CI builds an unsigned APK only — signed builds require the release keystore, which is not in the repository.
- Repository APK replaced with a build signed by the release key.

## [2.1] - 2026-12-03

### Added

- English interface with Polish translation; language selector (Auto / Polski / English) in Settings.
- Android string resources with English defaults and `values-pl` translations.
- F-Droid metadata, fastlane listing and packaging documentation.
- Configurable APK signing via `KEYSTORE`, `STORE_PASS`, `KEY_ALIAS`, `KEY_PASS`; `SIGN_APK=0` builds an unsigned APK.
- Automatic JDK detection (`JAVA_HOME`, `~/opt/jdk-*`, `~/.jdks`, Android Studio `jbr`, `/usr/lib/jvm`) shared by all build scripts.
- Git repository, `.gitattributes` and an expanded `.gitignore`.

### Changed

- Status messages are passed from the native layer as message codes and translated in the web UI.
- English app name is now “AI Model Prices”; the Polish name stays “Porównywarka cen AI”.
- The Debian desktop entry is localized (`Name[pl]`, `Comment[pl]`).
- The desktop window title follows the HTML document title, so it changes with the selected language.
- Numbers and dates are formatted according to the selected language.
- Version bumped: Android `versionName 2.1` / `versionCode 12`, Debian `2.1.0`.

### Fixed

- Replaced deprecated `Gtk.Window.set_wmclass` with `GLib.set_prgname` and `Gdk.set_program_class`.
- Replaced deprecated `WebKit2.WebView.run_javascript` with `evaluate_javascript`, keeping a fallback for WebKitGTK older than 2.40.

### Security

- The debug keystore is no longer part of the repository; builds create a local one when missing.

## [2.0] - 2026-11-14

### Added

- Price history (up to 60 points per model) and price-drop alerts.
- Optional Unlid API key: Android Keystore on Android, libsecret or a `0600` file on Debian.
- Light/dark theme with Auto mode.
- Weekly background updates: `JobScheduler` on Android, systemd user timer on Debian.
- Offline snapshot embedded in `index.html`.
- Crash logging on Android.

## [1.0] - 2026-11-05

### Added

- Initial release: price comparison for Venice.ai, OpenRouter, Unlid, DeepInfra and nanoGPT.
- Android APK and Debian `.deb` built from a shared HTML interface.
