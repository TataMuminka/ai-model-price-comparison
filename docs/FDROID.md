# Publikacja w F-Droid

Dokument opisuje, co jest już przygotowane i jakie kroki trzeba wykonać ręcznie.
F-Droid nie przyjmuje zgłoszeń automatycznie — wymagany jest merge request
w repozytorium `fdroiddata`.

## Co jest gotowe w repozytorium

| Element | Ścieżka |
| --- | --- |
| Metadane aplikacji | `fdroid/metadata/pl.rozmowa.cenymodeli.yml` |
| Teksty listingu (EN, PL) | `fastlane/metadata/android/{en-US,pl-PL}/` |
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

6. **Otwórz merge request** na GitLabie F-Droid z opisem aplikacji
   i informacją, że korzysta z publicznych API providerów.

7. Po scaleniu pierwsza budowa trafia do poczekalni; F-Droid publikuje ją
   po własnej weryfikacji i podpisuje **własnym kluczem**.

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
   budów nie jest usuwana),
7. zaktualizuj `CurrentVersion` i `CurrentVersionCode`,
8. otwórz merge request w `fdroiddata`.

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
