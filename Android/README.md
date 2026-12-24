# Android build

The Android app wraps the shared HTML interface in a `WebView`. The same `index.html`
is used by the Debian desktop app.

## Requirements

- JDK 17 or 21 — `javac`, `keytool`, `jar`
- Android SDK: `build-tools` with `aapt2`, `d8`, `zipalign`, `apksigner`,
  and a platform (`android-35` or newer)
- `zip`

SDK and JDK are detected automatically — see `android/sdk_env.sh`
(`find_android_sdk`, `find_jdk`, `use_jdk`). Set `ANDROID_HOME` or `JAVA_HOME`
only if the tools live in an unusual place.

## Build

```bash
./update_all.sh           # refresh prices, then build the APK
./update_all.sh --offline # build from the existing index.html
python3 build.py          # refresh data and index.html only
cd android && ./build_apk.sh   # APK only (requires ../index.html)
```

The APK is written to `CenyModeliAI-v<version>.apk`; `CenyModeliAI.apk` is an alias
of the newest build.

## Signing

`android/build_apk.sh` requires signing credentials through environment variables
(`KEYSTORE`, `STORE_PASS`, `KEY_ALIAS`, `KEY_PASS`) — there is no silent fallback
to a debug key and no keystore is generated automatically:

```bash
KEYSTORE=/path/to/key.keystore STORE_PASS=... KEY_ALIAS=... KEY_PASS=... ./build_apk.sh
SIGN_APK=0 ./build_apk.sh   # unsigned APK (F-Droid signs it itself)
```

The keystore is not committed. If you lose it, a new build will not update an
installed older version — uninstall first.

## Interface

Edit `template.html`, then run `python3 build.py` (or `./update_all.sh`).
`index.html`, `data.js` and `data.json` are generated and must not be edited by hand.

Translations live in the `I18N` object inside `template.html` (keys `pl` and `en`).
The language selector is in Settings; the default follows the system language.

## Source layout

| File | Purpose |
| --- | --- |
| `MainActivity.java` | WebView, settings dialog, refresh, alerts, theme |
| `Updater.java` | provider fetching and parsing |
| `PriceRepository.java` | cache and merging with the last good data |
| `PriceStateStore.java` | price history and alerts |
| `SecureKeyStore.java` | Unlid key encrypted with Android Keystore |
| `UpdateJobService.java` | weekly background update via `JobScheduler` |
| `CrashLogger.java` | stores the last unhandled exception |

User-facing strings live in `res/values/strings.xml` (English) and
`res/values-pl/strings.xml` (Polish). Status messages are sent to the web layer
as codes (`window.setUpdateStatus({code, params}, isError)`) and translated there.

## Testing

```bash
adb install -r CenyModeliAI-v2.1.apk
adb shell am start -n pl.rozmowa.cenymodeli/.MainActivity
adb logcat -s CenyModeliAI
```

Check: startup, search, provider filters, history chart, alert save/delete,
settings dialog, language switch, theme switch, and an update with the network
disabled.
