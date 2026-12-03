# AGENTS.md — Porównywarka cen AI

Ten plik opisuje projekt, komendy i konwencje. Przeczytaj też `README.md` i `MIGRACJA.md`. Obowiązują również ogólne zasady z globalnego `AGENTS.md` (m.in. pytanie przed operacjami destrukcyjnymi i zakaz wysyłania sekretów).

## Co to jest

Dwie wersje tego samego interfejsu HTML:

- **`Android/`** — aplikacja Android (APK) + generator danych,
- **`Debian/`** — aplikacja desktopowa GTK/WebKit + pakiet `.deb`.

Interfejs jest wspólny. Dane pochodzą z publicznych API: **Venice.ai**, **OpenRouter**, **Unlid**, **DeepInfra** i **nanoGPT**. Aplikacje pobierają ceny same — bez serwera, GitHuba i konta. Jest cache lokalny i wbudowany snapshot offline.

## Szybki start na nowej maszynie

```bash
./check_env.sh              # sprawdź narzędzia i zależności
./build_all.sh --offline    # zbuduj z istniejącego snapshotu (bez sieci)
./build_all.sh              # odśwież ceny i zbuduj (wymaga sieci)
./Debian/run.sh             # uruchom wersję desktopową bez instalacji
```

Jeśli `check_env.sh` zgłasza braki, zainstaluj zależności według `MIGRACJA.md`.

## Struktura

### Android

- `Android/template.html` — źródłowy szablon UI. **Tu zmieniaj interfejs.**
- `Android/index.html` — wygenerowany, samodzielny plik z wbudowanymi danymi. **Nie edytuj ręcznie.**
- `Android/data.js`, `Android/data.json` — wygenerowane dane.
- `Android/build.py` — pobiera ceny i generuje `data.js`, `data.json`, `index.html`.
- `Android/update.sh` — uruchamia `build.py`.
- `Android/update_all.sh` — odświeża dane i buduje APK; `--offline` pomija pobieranie.
- `Android/start.sh` — otwiera `index.html` w przeglądarce.
- `Android/android/` — źródła Java, manifest, `build_apk.sh`, `sdk_env.sh` (wykrywanie SDK i JDK), `debug.keystore`.
- `Android/CenyModeliAI-v<wersja>.apk` — gotowy APK; `CenyModeliAI.apk` to alias najnowszej wersji.

Kod Java (`Android/android/java/pl/rozmowa/cenymodeli/`):

- `MainActivity.java` — WebView, UI, ustawienia, odświeżanie, alerty,
- `Updater.java` — pobieranie cen od providerów,
- `PriceRepository.java` — cache i scalanie z ostatnimi dobrymi danymi,
- `PriceStateStore.java` — historia cen i alerty,
- `SecureKeyStore.java` — szyfrowanie klucza Unlid kluczem Android Keystore,
- `UpdateJobService.java` — cotygodniowa aktualizacja w tle (`JobScheduler`),
- `CrashLogger.java` — zapis ostatniego nieobsłużonego wyjątku.

### Debian

- `Debian/app/porownywarka.py` — okno GTK + WebKit, ustawienia, keyring.
- `Debian/app/updater.py` — pobieranie cen, scalanie, zapis cache.
- `Debian/app/state.py` — historia cen i alerty.
- `Debian/app/weekly_update.py` — punkt wejścia timera systemd.
- `Debian/app/launcher.sh` — launcher instalowany w `/usr/bin`.
- `Debian/packaging/` — `control`, `desktop`, ikona, `copyright`, `postinst`, `postrm`.
- `Debian/systemd/` — timer i service cotygodniowej aktualizacji.
- `Debian/build_deb.sh` — buduje `.deb`.
- `Debian/run.sh` — uruchamia aplikację bez instalacji.
- `Debian/PorownywarkaCenAI_<wersja>_all.deb` — gotowy pakiet.

### Narzędzia projektu

- `check_env.sh` — sprawdza Python, JDK, Android SDK, `dpkg-deb`, GTK/WebKit.
- `verify.sh` — składnia bash/Python + `check_env.sh`; `--build` dodatkowo buduje offline.
- `export_project.sh` — tworzy archiwum do przeniesienia na inną maszynę.
- `MIGRACJA.md` — instrukcja przenoszenia i typowe problemy.

## Komendy

### Budowanie

```bash
./build_all.sh              # Android + Debian, odświeża ceny
./build_all.sh --offline    # to samo bez pobierania cen
```

Osobno:

```bash
cd Android && ./update_all.sh              # odśwież dane i zbuduj APK
cd Android && ./update_all.sh --offline    # zbuduj APK z istniejącego index.html
cd Android && python3 build.py             # tylko odśwież dane i index.html
cd Android/android && ./build_apk.sh       # tylko APK (wymaga ../index.html)
cd Debian && ./build_deb.sh                # tylko .deb (wymaga ../Android/index.html)
```

### Uruchamianie

```bash
cd Debian && ./run.sh          # desktop bez instalacji
cd Android && ./start.sh       # index.html w przeglądarce
```

### Weryfikacja

```bash
./verify.sh                    # składnia + środowisko
./verify.sh --build            # dodatkowo buduje offline
bash -n <skrypt>               # składnia pojedynczego skryptu
python3 -m py_compile <plik.py> # składnia Pythona
```

## Wersjonowanie

- Android: `android:versionName` i `android:versionCode` w `Android/android/AndroidManifest.xml`.
- Debian: `Version:` w `Debian/packaging/control`.
- `Debian/build_deb.sh` i `build_all.sh` czytają wersję z `control`.
- Przy podnoszeniu wersji zaktualizuj **oba** miejsca. Nazwa APK wynika z manifestu, nazwa `.deb` z `control`.

## Pliki generowane — nie edytuj ręcznie

- `Android/index.html` — generowany z `Android/template.html` przez `Android/build.py`.
- `Android/data.js`, `Android/data.json` — generowane przez `Android/build.py`.
- `Android/android/build/`, `Android/android/assets/` — budowa APK.
- `Debian/build/` — budowa `.deb`.
- `Debian/app/index.html` — kopiowany przez `Debian/run.sh` z `Android/index.html`.
- `__pycache__/`, `*.pyc`.

Zmiany w UI rób w `Android/template.html`, potem uruchom `python3 Android/build.py` (albo `./build_all.sh`), żeby odświeżyć `index.html`.

## Ważne zasady

- **Nie usuwaj `Android/android/debug.keystore`.** Tym kluczem podpisywane są APK. Bez niego nowa wersja nie zainstaluje się jako aktualizacja na telefonie. To klucz debug, ale nie publikuj go w publicznym repozytorium bez potrzeby.
- **Nie commituj kluczy API.** Klucz Unlid jest opcjonalny i wpisywany w Ustawieniach. Na Debianie trafia do keyringu albo `~/.config/porownywarka-cen-ai/unlid_key` (0600).
- **Nie hardcoduj ścieżek do SDK ani JDK.** `build_apk.sh` wykrywa SDK przez `ANDROID_HOME`/`ANDROID_SDK_ROOT` i typowe lokalizacje, a JDK przez `JAVA_HOME`, `~/opt/jdk-*`, `~/.jdks`, `jbr` i `/usr/lib/jvm` — oba przez funkcje z `Android/android/sdk_env.sh` (`find_android_sdk`, `find_jdk`, `use_jdk`).
- **Nie zakładaj sieci.** `--offline` ma działać z istniejącym `index.html`.
- **Nie edytuj wygenerowanych plików**, jeśli zmiana należy do szablonu lub źródeł.
- **Gotowe APK/DEB są częścią projektu.** Nie usuwaj ich bez potrzeby; przebudowa nadpisuje pliki.
- **Zachowaj styl:** Python 3.8+, tylko biblioteka standardowa; bash `set -euo pipefail`; komunikaty UI i dokumentacja po polsku; identyfikatory w kodzie po angielsku.

## Duplikacja logiki providerów

Ta sama logika pobierania cen istnieje w kilku miejscach:

- `Android/build.py` — generator snapshotu,
- `Debian/app/updater.py` — wersja desktopowa,
- `Android/android/java/pl/rozmowa/cenymodeli/Updater.java` — wersja Android.

Przy zmianie providera sprawdź wszystkie trzy. Zmiana w jednym miejscu zwykle nie wystarczy.

## Dane aplikacji desktopowej

- cache cen: `~/.local/share/porownywarka-cen-ai/prices.json`,
- historia i alerty: `~/.local/share/porownywarka-cen-ai/price_state.json`,
- klucz Unlid (fallback bez keyringu): `~/.config/porownywarka-cen-ai/unlid_key`.

Dane aplikacji Android są w prywatnym katalogu aplikacji i nie są częścią projektu.

## Aktualizacje w tle

- Android: `UpdateJobService` + `JobScheduler`, co tydzień.
- Debian: timer użytkownika `porownywarka-cen-ai-update.timer` uruchamia `weekly_update.py`.

## Testy

Projekt nie ma testów jednostkowych. Weryfikacja:

1. `./verify.sh`
2. `./build_all.sh --offline` (albo `./verify.sh --build`)
3. `./Debian/run.sh` i sprawdzenie UI, jeśli zmiana dotyczy interfejsu.
4. Dla zmian Android: instalacja APK na urządzeniu/emulatorze i sprawdzenie startu, wyszukiwania, historii i alertów.

Nie uznawaj zadania za skończone, jeśli `verify.sh` lub build nie przechodzi.

## Stan projektu (na 2026-11-19)

- Wersja Debian: `2.0.0`; Android: `2.0` (`versionCode 11`).
- Gotowe APK/DEB są w projekcie.
- Ostatnia weryfikacja: `./check_env.sh` exit 0; `./build_all.sh --offline` w kopii zbudował APK i `.deb`.
- Katalog nie jest repozytorium git.
