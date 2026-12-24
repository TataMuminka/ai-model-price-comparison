# Przenoszenie projektu na nową maszynę

Projekt nie wymaga bazy danych, serwera ani konta. Wystarczy skopiować katalog i mieć kilka narzędzi systemowych.

## 1. Co skopiować

Najprościej:

```bash
./export_project.sh
```

Skrypt tworzy `porownywarka-cen-ai-transfer-<data>.tar.gz` w katalogu nadrzędnym. Archiwum zawiera źródła, gotowe pliki APK/DEB oraz `Android/android/debug.keystore`, ale pomija katalogi budowania, cache Pythona i wygenerowany `Debian/app/index.html`.

Można też skopiować cały katalog ręcznie, np. `cp -a` albo przez `rsync`. Wtedy nie kopiuj:

- `Android/__pycache__/`, `Debian/app/__pycache__/`, `*.pyc`,
- `Android/android/build/`, `Android/android/assets/`, `Debian/build/`,
- `Debian/app/index.html` (generowany przez `Debian/run.sh`).

**Ważne:** klucz podpisujący nie jest w repozytorium. Klucz wydawniczy leży w `~/Bezpieczne/klucze/ai-model-prices-release.jks`, a hasła w `~/.config/ai-model-prices/release.env` (`0600`). Zachowaj kopie obu — bez tego samego klucza nowa wersja nie zainstaluje się jako aktualizacja. `build_apk.sh` odmawia podpisywania bez zmiennych `KEYSTORE`/`STORE_PASS`/`KEY_ALIAS`/`KEY_PASS`; `SIGN_APK=0` buduje APK bez podpisu. `Android/android/debug.keystore` służy już tylko do testów.

## 2. Wymagania

- **Python 3.8+** — tylko biblioteka standardowa, bez `pip`.
- **JDK 17 lub 21** — `javac`, `keytool`, `jar`.
- **Android SDK** — `build-tools` z `aapt2`, `d8`, `zipalign`, `apksigner` oraz platforma `android-35` lub nowsza.
- **`zip`** — do pakowania APK.
- **`dpkg-deb`** — do budowy pakietu `.deb` (pakiet `dpkg-dev`).
- **Do uruchomienia wersji desktopowej:** `python3-gi`, GTK 3, WebKitGTK 4.1 lub 4.0; opcjonalnie `libsecret` (keyring).

SDK i JDK są wykrywane automatycznie. SDK z `ANDROID_HOME`, `ANDROID_SDK_ROOT` oraz typowych miejsc (`~/Android/Sdk`, `~/opt/android-sdk`, `/usr/lib/android-sdk`, `/opt/android-sdk`). JDK z `JAVA_HOME`, `~/opt/jdk-*`, `~/.jdks`, `jbr` z Android Studio i `/usr/lib/jvm` — preferowany 17, potem 21. Jeśli narzędzia leżą nietypowo:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME="$HOME/opt/jdk-17"
```

## 3. Sprawdzenie środowiska

Po skopiowaniu:

```bash
./check_env.sh
./verify.sh
```

`check_env.sh` wypisze, czego brakuje, i poda przykładowe komendy instalacji. Kod wyjścia `0` oznacza, że można budować. Braki w części „Aplikacja desktopowa” są tylko ostrzeżeniami — nie blokują budowy APK/DEB.

`verify.sh` sprawdza dodatkowo składnię bash i Pythona oraz pliki krytyczne. `./verify.sh --build` od razu buduje offline.

Instrukcje dla następnego agenta: `AGENTS.md`.

## 4. Budowanie

```bash
./build_all.sh
```

Skrypt odświeża ceny, buduje APK i pakiet `.deb`.

Po zmianach w kodzie użyj `./verify.sh` (składnia + środowisko) albo `./verify.sh --build` (składnia + budowa offline).

Gdy nowa maszyna nie ma internetu albo API providerów nie odpowiada, użyj danych z istniejącego `Android/index.html`:

```bash
./build_all.sh --offline
```

Osobno:

```bash
cd Android && ./update_all.sh          # z pobieraniem cen
cd Android && ./update_all.sh --offline # bez pobierania
cd Debian && ./build_deb.sh
```

## 5. Instalacja

Debian:

```bash
sudo apt install ./Debian/PorownywarkaCenAI_2.1.0_all.deb
```

Android: skopiuj `Android/CenyModeliAI-v2.1.apk` na telefon i otwórz plik.

## 6. Typowe problemy

| Objaw | Rozwiązanie |
| --- | --- |
| `Nie znaleziono Android SDK` | Ustaw `ANDROID_HOME` na katalog SDK. |
| `javac: command not found` | Zainstaluj JDK 17/21. Wykrywanie obejmuje `JAVA_HOME`, `~/opt/jdk-*`, `~/.jdks`, `jbr`, `/usr/lib/jvm`; jeśli JDK leży gdzie indziej, ustaw `JAVA_HOME`. |
| `Brak ../Android/index.html` | Uruchom `./build_all.sh --offline` albo `python3 Android/build.py`. |
| `dpkg-deb: command not found` | Zainstaluj `dpkg-dev`. |
| APK nie aktualizuje się na telefonie | Użyj tego samego klucza wydawniczego (`~/.config/ai-model-prices/release.env`). Przy jego utracie odinstaluj starą wersję i zainstaluj nową. Wersja z F-Droid jest podpisana innym kluczem — również wymaga odinstalowania. |
| Brak WebKitGTK | `gir1.2-webkit2-4.1` (Debian 12/13) lub `gir1.2-webkit2-4.0` (Debian 12). |
| Brak `python3-gi` | `sudo apt install python3-gi gir1.2-gtk-3.0`. |

## 7. Przenoszenie danych aplikacji (opcjonalnie)

Same źródła i gotowe pliki wystarczą, żeby uruchomić projekt. Jeśli chcesz zachować historię, alerty i klucz Unlid:

- historia i alerty: `~/.local/share/porownywarka-cen-ai/price_state.json`,
- cache cen: `~/.local/share/porownywarka-cen-ai/prices.json`,
- klucz Unlid (jeśli nie jest w keyringu): `~/.config/porownywarka-cen-ai/unlid_key` z uprawnieniami `0600`.

Skopiuj te pliki na nową maszynę tylko wtedy, gdy naprawdę chcesz przenieść dane. Klucz Unlid to dane wrażliwe — nie wysyłaj go pocztą ani do chmury.

Dane aplikacji Android (historia, alerty, klucz) są w prywatnym storage aplikacji i nie są częścią projektu. Backup jest wyłączony w manifeście, więc ich przenoszenie wymaga roota i nie jest opisane w tym dokumencie.

## 8. Czego projekt nie zawiera

- kluczy API — klucz Unlid jest opcjonalny i wpisywany lokalnie w Ustawieniach,
- cache cen — `~/.local/share/porownywarka-cen-ai/`,
- konfiguracji użytkownika — `~/.config/porownywarka-cen-ai/`.
