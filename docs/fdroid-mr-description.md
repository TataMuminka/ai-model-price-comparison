# Merge request do fdroiddata — treść do wklejenia

Tytuł MR: `New app: AI Model Prices`

Plik do dodania: `metadata/pl.rozmowa.cenymodeli.yml`
(zawartość: `fdroid/metadata/pl.rozmowa.cenymodeli.yml` z tego repozytorium)

Poniższy opis wklej w pole opisu merge requestu. Jeśli szablon GitLaba ma
własne sekcje, zachowaj ich nagłówki i przenieś treść do odpowiednich miejsc.

---

## New app: AI Model Prices (pl.rozmowa.cenymodeli)

Compares AI model prices in USD per 1M tokens across Venice.ai, OpenRouter,
Unlid, DeepInfra and nanoGPT. Prices are fetched directly from the providers'
public APIs; there is no server, no account and no telemetry. A price snapshot
is embedded in the app, so browsing works offline.

### Why it fits F-Droid

- GPL-3.0-or-later, no proprietary dependencies, no Google Play Services.
- No trackers, analytics, advertising or accounts.
- Builds from source with a plain `javac` / `aapt2` / `d8` toolchain — no Gradle,
  no prebuilt libraries, no network access during the build.
- Small codebase (Java + a shared HTML UI).

### Build notes

- `subdir: Android/android`, output `../CenyModeliAI-v2.1.apk`.
- The build command is `export SIGN_APK=0 && ./build_apk.sh`; with `SIGN_APK=0`
  the script skips signing so F-Droid can sign the APK itself.
- The repository contains prebuilt `.apk` files for the author's own use.
  F-Droid's scanner removes them automatically before the build; `.deb` files
  are not scanned. No `scandelete` entries are needed — adding them would fail
  with "Unused scandelete path".
- `index.html`, `data.js` and `data.json` are generated but committed on purpose:
  they are the offline snapshot, and generating them would require network access.
  They are plain text (HTML/JSON), not binaries.

### Permissions

- `android.permission.INTERNET` — fetching prices from the providers' public APIs.
- `android.permission.RECEIVE_BOOT_COMPLETED` — rescheduling the weekly
  background update after a reboot.

### Anti-features

- `NonFreeNet` — the app's purpose is comparing prices of proprietary AI
  services. All network endpoints are documented in the README.

### Testing

- Built and installed on an Android 16 (API 36) emulator.
- Interface available in English and Polish (language selector in Settings).
- Checked: startup, search, provider filters, price history, alerts, settings,
  theme switch, language switch, offline start with the embedded snapshot.

### Checklist

- [x] The app complies with the inclusion criteria
- [x] The app is not already in the F-Droid repository
- [x] The upstream repository has a FOSS license
- [x] A copy of the license is included in the repository
- [x] The app has no tracking or advertising
- [x] The app has no non-free dependencies
- [x] The app builds from source without network access
