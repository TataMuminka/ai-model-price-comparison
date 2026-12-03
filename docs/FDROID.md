# Publikacja w F-Droid

Dokument opisuje, co jest już przygotowane i jakie kroki trzeba wykonać ręcznie.
F-Droid nie przyjmuje zgłoszeń automatycznie — wymagany jest merge request
w repozytorium `fdroiddata`.

## Co jest gotowe w repozytorium

| Element | Ścieżka |
| --- | --- |
| Metadane aplikacji | `fdroid/metadata/pl.rozmowa.cenymodeli.yml` |
| Teksty listingu (EN, PL) | `fastlane/metadata/android/{en-US,pl-PL}/` |
| Treść merge requestu | `docs/fdroid-mr-description.md` |
| Ikona 512×512 | `fastlane/metadata/android/en-US/images/icon.png` |
| Zrzuty ekranu | `fastlane/metadata/android/{en-US,pl-PL}/images/phoneScreenshots/` |
| Budowa bez podpisu | `SIGN_APK=0 ./Android/android/build_apk.sh` |
| Licencja | GPL-3.0-or-later (`LICENSE`) |

## Wymagania F-Droid spełnione przez projekt

- wolna licencja (GPL-3.0-or-later),
- brak zależności od Google Play Services i własnościowych bibliotek,
- brak trackerów, analityki i reklam,
- budowa w całości ze źródeł, bez pobierania gotowych binariów,
- `targetSdkVersion` 34, `minSdkVersion` 24,
- deklaracja `AntiFeatures: NonFreeNet` — aplikacja z definicji korzysta
  z własnościowych API cenowych providerów.

## Kroki zgłoszenia

1. **Opublikuj repozytorium na GitHubie** pod adresem użytym w metadanych:
   `https://github.com/TataMuminka/ai-model-price-comparison`.
   Jeśli adres będzie inny, popraw `SourceCode`, `Repo`, `IssueTracker`
   i `Changelog` w pliku metadanych oraz linki w `README.md` i `README.pl.md`.

2. **Oznacz wydanie tagiem** odpowiadającym polu `commit` w metadanych:

   ```bash
   git tag -a v2.1 -m "2.1"
   git push origin main --tags
   ```

3. **Sprawdź budowę bez podpisu** — dokładnie tak, jak zrobi to F-Droid:

   ```bash
   cd Android/android
   SIGN_APK=0 ./build_apk.sh
   ```

4. **Zrób fork `fdroiddata`** i dodaj plik:

   ```bash
   git clone https://gitlab.com/fdroid/fdroiddata.git
   cp fdroid/metadata/pl.rozmowa.cenymodeli.yml fdroiddata/metadata/
   ```

5. **Uruchom kontrolę** w katalogu `fdroiddata`:

   ```bash
   fdroid lint pl.rozmowa.cenymodeli
   fdroid rewritemeta pl.rozmowa.cenymodeli
   ```

   Walidacja metadanych została wykonana lokalnie (fdroidserver 2.4.6):
   `fdroid lint` przechodzi bez błędów i ostrzeżeń, a plik jest w formacie
   kanonicznym po `rewritemeta`. Szczegóły w sekcji „Walidacja metadanych”.

6. **Otwórz merge request** na GitLabie F-Droid z opisem aplikacji
   i informacją, że korzysta z publicznych API providerów.

7. Po scaleniu pierwsza budowa trafia do poczekalni; F-Droid publikuje ją
   po własnej weryfikacji i podpisuje **własnym kluczem**.

## Zgłoszenie przez stronę GitLaba (bez terminala)

Ten wariant nie wymaga instalowania `glab` ani klonowania repozytorium.

1. **Załóż konto** na `https://gitlab.com/users/sign_up` (darmowe, bez karty).
   Można też użyć przycisku „Sign in with GitHub”. Potwierdź e-mail; jeśli
   GitLab poprosi o numer telefonu, to standardowa weryfikacja anty-spamowa.
2. **Zrób fork** `https://gitlab.com/fdroid/fdroiddata` — przycisk **Fork**
   w prawym górnym rogu, jako przestrzeń nazw wybierz swoje konto.
   Fork jest duży, utworzenie może potrwać kilkadziesiąt sekund.
3. W swoim forku wejdź do katalogu **`metadata/`** i wybierz
   **+ → New file**. Nazwa pliku: `pl.rozmowa.cenymodeli.yml`.
4. Wklej zawartość `fdroid/metadata/pl.rozmowa.cenymodeli.yml` z tego
   repozytorium.
5. Na dole strony: **Commit changes** → wybierz **Create a new branch**,
   nazwa np. `add-pl.rozmowa.cenymodeli`. Zaznacz **Start a new merge request**.
6. W tytule wpisz `New app: AI Model Prices`, w opis wklej treść z
   `docs/fdroid-mr-description.md`.
7. Wyślij MR. Recenzent może poprosić o poprawki — odpowiadaj w wątku,
   poprawki wnoś kolejnymi commitami na tej samej gałęzi.

Po scaleniu pierwsza budowa trafia do poczekalni i pojawia się w indeksie
po weryfikacji F-Droid.

## Ważne: podpis i aktualizacje

F-Droid podpisuje APK własnym kluczem. Oznacza to, że:

- wersja z F-Droid **nie zaktualizuje** APK podpisanego lokalnym
  `debug.keystore` — trzeba odinstalować starą aplikację (i stracić jej dane),
- aktualizacje z F-Droid działają już normalnie między kolejnymi wydaniami
  z F-Droid.

Jeśli zależy Ci na zachowaniu danych, przed instalacją wersji z F-Droid
wyeksportuj historię i alerty albo zaakceptuj utratę lokalnego stanu.

## Kolejne wydania

Przy każdej nowej wersji:

1. podnieś `versionName` i `versionCode` w `Android/android/AndroidManifest.xml`,
2. podnieś `Version:` w `Debian/packaging/control`,
3. dopisz wpis w `CHANGELOG.md`,
4. zbuduj i przetestuj APK,
5. oznacz tag (np. `v2.2`),
6. dodaj nowy wpis w `Builds:` w metadanych (stare wpisy zostają — historia
   budów nie jest usuwana), w polu `commit` podaj **pełny hash** commita,
   nie nazwę taga,
7. zaktualizuj `CurrentVersion` i `CurrentVersionCode`,
8. otwórz merge request w `fdroiddata`.

W metadanych **nie umieszczaj** `Summary`, `Description`, `Changelog` ani
obrazów — F-Droid bierze je z katalogu `fastlane/` w repozytorium źródłowym.

## Wymóg 3 miesięcy rozwoju

Polityka F-Droid (Quality Control, punkt 6) wymaga, by aplikacja była
aktywnie rozwijana od co najmniej 3 miesięcy. Projekt rozpoczęty
2026-11-05 nie spełniał tego warunku przy pierwszym zgłoszeniu (MR `!60383`).
Po upływie 3 miesięcy wystarczy ponownie otworzyć MR z aktualnymi metadanymi.

## Walidacja metadanych

`fdroid lint` potrzebuje konfiguracji z `fdroiddata` (listy kategorii i antycech
oraz ich ikon). Najprościej sklonować całe repozytorium:

```bash
git clone --depth 1 https://gitlab.com/fdroid/fdroiddata.git
cp fdroid/metadata/pl.rozmowa.cenymodeli.yml fdroiddata/metadata/
cd fdroiddata
fdroid lint pl.rozmowa.cenymodeli
fdroid rewritemeta pl.rozmowa.cenymodeli
```

Wariant minimalny (bez klonowania całości):

```bash
mkdir -p /tmp/fdroid-lint/{metadata,config}
cp fdroid/metadata/pl.rozmowa.cenymodeli.yml /tmp/fdroid-lint/metadata/
BASE=https://gitlab.com/fdroid/fdroiddata/-/raw/master
curl -sL -o /tmp/fdroid-lint/config.yml          "$BASE/config.yml"
curl -sL -o /tmp/fdroid-lint/config/categories.yml    "$BASE/config/categories.yml"
curl -sL -o /tmp/fdroid-lint/config/antiFeatures.yml  "$BASE/config/antiFeatures.yml"
# dodatkowo wymagane są ikony PNG z katalogu config/ (category_*.png,
# ic_antifeature_*.png) — lint kopiuje je do repo/icons
cd /tmp/fdroid-lint && fdroid lint pl.rozmowa.cenymodeli
```

Bez plików konfiguracji lint zgłasza fałszywe błędy („'NonFreeNet' nie jest
prawidłowy”, „Categories 'Internet' is not valid”) — to nie są problemy metadanych.

`rewritemeta` zmienia kolejność pól i sposób zapisu `build` (lista → pojedyncze
polecenie). Po jego uruchomieniu usuń końcowe spacje — yamllint w CI fdroiddata
trakturuje je jako ostrzeżenie.

## Binaria w repozytorium

Skaner F-Droid (`scan_source`) traktuje pliki różnie:

| Typ | Zachowanie |
| --- | --- |
| `.apk` | usuwany automatycznie przed budową, nie jest błędem |
| `.jar`, `.zip`, `.aar`, `.dex`, `.class`, `.so`, `.a` | problem — wymaga `scandelete` lub `scanignore` |
| `.deb`, `.png`, `.html`, `.json`, `.py` | nie są skanowane |

W tym projekcie w repozytorium leżą gotowe APK i DEB. APK są usuwane przez
skaner, a DEB nie jest skanowany — dlatego metadane **nie zawierają**
`scandelete`. Wpis w `scandelete` dla pliku, którego skaner nie zgłosił,
kończy się błędem `Unused scandelete path` i przerywa budowę.

Sprawdzone lokalnie na kopii repozytorium: z wpisami `scandelete` skaner
zgłaszał 4 błędy, bez nich — 0 problemów i automatyczne usunięcie obu APK.

## Zrzuty ekranu

F-Droid wymaga co najmniej dwóch zrzutów ekranu telefonu. Katalogi:

```
fastlane/metadata/android/en-US/images/phoneScreenshots/
fastlane/metadata/android/pl-PL/images/phoneScreenshots/
```

Nazwy plików: `1.png`, `2.png`, … Zalecana rozdzielczość: 1080×1920 lub
podobna, format PNG. Zrzuty wykonasz na emulatorze:

```bash
adb install -r Android/CenyModeliAI-v2.1.apk
adb shell screencap -p /sdcard/1.png
adb pull /sdcard/1.png fastlane/metadata/android/en-US/images/phoneScreenshots/1.png
```
