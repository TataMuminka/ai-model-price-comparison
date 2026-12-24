# AI Model Prices

[![CI](https://github.com/TataMuminka/ai-model-price-comparison/actions/workflows/ci.yml/badge.svg)](https://github.com/TataMuminka/ai-model-price-comparison/actions/workflows/ci.yml)

**English** · [Polski](README.pl.md)

Compare AI model prices across **Venice.ai**, **OpenRouter**, **Unlid**, **DeepInfra** and **nanoGPT** — on Android and on the Linux desktop.

Type a model name and the app shows input, output and cache prices per 1M tokens, with history charts and price-drop alerts. Prices are fetched directly from the providers' public APIs: no server, no account, no telemetry.

![Desktop app](docs/screenshots/desktop-en.png)

## Features

- **Two builds, one UI** — an Android APK and a Debian desktop package share the same HTML interface.
- **Offline first** — a price snapshot is embedded in the app; it works without a network connection.
- **Self-updating** — prices are refreshed at startup when the cache is older than 7 days, weekly in the background, and on demand with the refresh button.
- **Resilient fetching** — each provider is fetched separately with three attempts and backoff. A failed provider keeps its last good data and is reported in the status bar.
- **Price history** — up to 60 points per model, recorded when a price changes or once a week.
- **Price alerts** — notify when a price drops below a threshold; hits are shown as a banner after the next update.
- **English and Polish** — the app follows the system language; either one can be selected in Settings (Auto / Polski / English).
- **Light and dark theme** — Auto, Light or Dark.
- **No telemetry, no trackers, no Google services.**

## Install

### Android

Requirements: Android 7.0 (API 24) or newer.

```bash
adb install Android/CenyModeliAI-v2.1.apk
```

Or copy `Android/CenyModeliAI-v2.1.apk` to the phone and open it.

> Updates must be signed with the same key as the installed version. Builds from this repository use a local debug keystore, which is **not** committed. If you build your own APK, you may need to uninstall the previous version first.

### Debian / Ubuntu

```bash
sudo apt install ./Debian/PorownywarkaCenAI_2.1.0_all.deb
```

Runtime dependencies: `python3-gi`, `gir1.2-gtk-3.0`, `gir1.2-webkit2-4.1` (or `-4.0`), optionally `gir1.2-secret-1` for the keyring.

Without installing:

```bash
./Debian/run.sh
```

## Build from source

Requirements: Python 3.8+ (standard library only), JDK 17 or 21, Android SDK (`build-tools` with `aapt2`, `d8`, `zipalign`, `apksigner`; platform `android-35` or newer), `zip`, `dpkg-deb`.

```bash
./check_env.sh              # verify the toolchain, prints install hints
./verify.sh                 # syntax + environment checks
./build_all.sh              # refresh prices, build APK and .deb
./build_all.sh --offline    # build from the existing snapshot, no network
```

Individually:

```bash
cd Android && ./update_all.sh          # refresh prices and build the APK
cd Android && ./update_all.sh --offline # build the APK from the existing index.html
cd Debian  && ./build_deb.sh           # build the .deb (requires Android/index.html)
```

The Android SDK is detected from `ANDROID_HOME`, `ANDROID_SDK_ROOT` and common locations. The JDK is detected from `JAVA_HOME`, `~/opt/jdk-*`, `~/.jdks`, the Android Studio `jbr` and `/usr/lib/jvm`; JDK 17 is preferred, then 21.

### Signing

`Android/android/build_apk.sh` requires signing credentials through environment variables — there is no silent fallback to a debug key, and the script refuses to build a signed APK without them:

```bash
KEYSTORE=/path/to/release.keystore \
STORE_PASS=... KEY_ALIAS=... KEY_PASS=... \
  ./build_apk.sh

SIGN_APK=0 ./build_apk.sh   # unsigned APK (e.g. for F-Droid)
```

The release key is not in the repository. Losing it means future builds cannot update an installed app — keep a backup.

## How updates work

| Platform | Startup | Background | On demand |
| --- | --- | --- | --- |
| Android | refresh if cache older than 7 days | weekly `JobScheduler` job | refresh button |
| Debian | refresh if cache older than 7 days | systemd user timer, weekly | refresh button |

If the network is unavailable, the last cache is used, then the embedded snapshot. A provider that fails keeps its previous data.

## Unlid API key (optional)

Unlid prices come from the public page. Optionally, `GET /v1/models` can be used with an API key, which is only ever used for that read-only request:

- **Android** — encrypted with the Android Keystore; after saving it is not displayed, only replaceable or removable.
- **Debian** — stored in the system keyring, or in `~/.config/porownywarka-cen-ai/unlid_key` (mode `0600`) when no keyring is available. `UNLID_API_KEY` also works.

Without a key, the app falls back to scraping the public page.

## Data locations (Debian)

- price cache: `~/.local/share/porownywarka-cen-ai/prices.json`
- history and alerts: `~/.local/share/porownywarka-cen-ai/price_state.json`
- Unlid key fallback: `~/.config/porownywarka-cen-ai/unlid_key`

Android data stays in the app's private storage; backup is disabled in the manifest.

## Project layout

```
Android/          Android app, shared HTML UI and price snapshot generator
  template.html   UI source — edit this, not index.html
  index.html      generated standalone UI with embedded data
  build.py        fetches prices, generates data.js/data.json/index.html
  android/        Java sources, manifest, build_apk.sh, sdk_env.sh
Debian/           GTK3 + WebKitGTK desktop app and .deb packaging
  app/            Python sources (UI, updater, state, weekly timer)
  packaging/      control, desktop file, icon, maintainer scripts
  systemd/        weekly update timer and service
docs/             screenshots and packaging notes
fdroid/           F-Droid metadata (submission to fdroiddata)
fastlane/         store listing texts and images
```

## F-Droid

The app is prepared for F-Droid: free licence, no trackers, no proprietary dependencies, builds from source. Metadata is in [`fdroid/metadata/`](fdroid/metadata/) and the submission steps are described in [`docs/FDROID.md`](docs/FDROID.md).

## Privacy

- No analytics, no crash reporting, no advertising, no accounts.
- Network requests go only to the five providers' public endpoints.
- The only stored secret is the optional Unlid key, kept in the platform keystore or a `0600` file.
- The Android manifest requests `INTERNET` and `RECEIVE_BOOT_COMPLETED` only.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).

Provider names and trademarks belong to their respective owners. This project is not affiliated with any of them.
