# Porównywarka cen AI

[![CI](https://github.com/TataMuminka/ai-model-price-comparison/actions/workflows/ci.yml/badge.svg)](https://github.com/TataMuminka/ai-model-price-comparison/actions/workflows/ci.yml)

[English](README.md) · **Polski**

Porównuj ceny modeli AI u **Venice.ai**, **OpenRouter**, **Unlid**, **DeepInfra** i **nanoGPT** — na Androidzie i na pulpicie Linuksa.

Wpisujesz nazwę modelu, a aplikacja pokazuje ceny input, output i cache za 1 mln tokenów, z wykresami historii i alertami cenowymi. Ceny są pobierane bezpośrednio z publicznych API providerów: bez serwera, bez konta, bez telemetrii.

![Aplikacja desktopowa](docs/screenshots/desktop-pl.png)

## Funkcje

- **Dwie wersje, jeden interfejs** — APK na Androida i pakiet `.deb` na Debiana korzystają z tego samego interfejsu HTML.
- **Najpierw offline** — snapshot cen jest wbudowany w aplikację; działa bez internetu.
- **Sama się aktualizuje** — ceny są odświeżane przy starcie, gdy cache jest starszy niż 7 dni, co tydzień w tle i na żądanie przyciskiem odświeżania.
- **Odporna aktualizacja** — każdy provider jest pobierany osobno, z trzema próbami i backoffem. Provider, który zawiedzie, zachowuje ostatnie dobre dane i jest zgłaszany na pasku statusu.
- **Historia cen** — do 60 punktów na model, zapisywanych przy zmianie ceny lub raz w tygodniu.
- **Alerty cenowe** — powiadomienie, gdy cena spadnie poniżej progu; trafienia pokazują się jako banner po kolejnej aktualizacji.
- **Angielski i polski** — aplikacja idzie za językiem systemu; w Ustawieniach można wybrać dowolny (Auto / Polski / English).
- **Motyw jasny i ciemny** — Auto, Jasny, Ciemny.
- **Bez telemetrii, bez trackerów, bez usług Google.**

## Instalacja

### Android

Wymagania: Android 7.0 (API 24) lub nowszy.

```bash
adb install Android/CenyModeliAI-v2.1.apk
```

Można też skopiować `Android/CenyModeliAI-v2.1.apk` na telefon i otworzyć plik.

> Aktualizacja musi być podpisana tym samym kluczem co zainstalowana wersja. Budowy z tego repozytorium używają lokalnego klucza debug, który **nie** jest commitowany. Przy własnej budowie może być konieczne odinstalowanie poprzedniej wersji.

### Debian / Ubuntu

```bash
sudo apt install ./Debian/PorownywarkaCenAI_2.1.0_all.deb
```

Zależności: `python3-gi`, `gir1.2-gtk-3.0`, `gir1.2-webkit2-4.1` (lub `-4.0`), opcjonalnie `gir1.2-secret-1` dla keyringu.

Bez instalacji:

```bash
./Debian/run.sh
```

## Budowanie ze źródeł

Wymagania: Python 3.8+ (tylko biblioteka standardowa), JDK 17 lub 21, Android SDK (`build-tools` z `aapt2`, `d8`, `zipalign`, `apksigner`; platforma `android-35` lub nowsza), `zip`, `dpkg-deb`.

```bash
./check_env.sh              # sprawdzenie narzędzi z podpowiedziami instalacji
./verify.sh                 # składnia + środowisko
./build_all.sh              # odświeżenie cen, budowa APK i .deb
./build_all.sh --offline    # budowa z istniejącego snapshotu, bez sieci
```

Osobno:

```bash
cd Android && ./update_all.sh           # odśwież ceny i zbuduj APK
cd Android && ./update_all.sh --offline # zbuduj APK z istniejącego index.html
cd Debian  && ./build_deb.sh            # zbuduj .deb (wymaga Android/index.html)
```

Android SDK jest wykrywany z `ANDROID_HOME`, `ANDROID_SDK_ROOT` i typowych miejsc. JDK jest wykrywany z `JAVA_HOME`, `~/opt/jdk-*`, `~/.jdks`, `jbr` z Android Studio i `/usr/lib/jvm`; preferowany jest 17, potem 21.

### Podpisywanie

`Android/android/build_apk.sh` wymaga danych podpisywania w zmiennych środowiskowych — nie ma cichego powrotu do klucza debug, a bez tych zmiennych skrypt odmawia zbudowania podpisanego APK:

```bash
KEYSTORE=/sciezka/release.keystore \
STORE_PASS=... KEY_ALIAS=... KEY_PASS=... \
  ./build_apk.sh

SIGN_APK=0 ./build_apk.sh   # APK bez podpisu (np. dla F-Droida)
```

Klucz wydawniczy nie jest w repozytorium. Jego utrata oznacza, że przyszłe budowy nie zaktualizują zainstalowanej aplikacji — trzymaj kopię.

## Jak działa aktualizacja

| Platforma | Start | W tle | Na żądanie |
| --- | --- | --- | --- |
| Android | odświeżenie, gdy cache starszy niż 7 dni | cotygodniowe zadanie `JobScheduler` | przycisk odświeżania |
| Debian | odświeżenie, gdy cache starszy niż 7 dni | timer użytkownika systemd, co tydzień | przycisk odświeżania |

Bez internetu używany jest ostatni cache, a potem wbudowany snapshot. Provider, który zawiedzie, zachowuje poprzednie dane.

## Klucz Unlid (opcjonalny)

Ceny Unlid pochodzą z publicznej strony. Opcjonalnie można użyć `GET /v1/models` z kluczem API, który służy wyłącznie do tego zapytania:

- **Android** — klucz jest szyfrowany kluczem z Android Keystore; po zapisaniu nie jest wyświetlany, można go tylko zastąpić lub usunąć.
- **Debian** — klucz trafia do systemowego keyringu, a gdy go brak — do `~/.config/porownywarka-cen-ai/unlid_key` (uprawnienia `0600`). Działa też `UNLID_API_KEY`.

Bez klucza aplikacja wraca do scrapingu publicznej strony.

## Dane aplikacji (Debian)

- cache cen: `~/.local/share/porownywarka-cen-ai/prices.json`
- historia i alerty: `~/.local/share/porownywarka-cen-ai/price_state.json`
- klucz Unlid (fallback bez keyringu): `~/.config/porownywarka-cen-ai/unlid_key`

Dane Androida są w prywatnym katalogu aplikacji; backup jest wyłączony w manifeście.

## Struktura projektu

```
Android/          aplikacja Android, wspólny interfejs HTML i generator snapshotu
  template.html   źródło interfejsu — edytuj ten plik, nie index.html
  index.html      wygenerowany samodzielny interfejs z wbudowanymi danymi
  build.py        pobiera ceny, generuje data.js/data.json/index.html
  android/        źródła Java, manifest, build_apk.sh, sdk_env.sh
Debian/           aplikacja GTK3 + WebKitGTK i pakowanie .deb
  app/            źródła Pythona (UI, updater, state, timer tygodniowy)
  packaging/      control, plik .desktop, ikona, skrypty maintainera
  systemd/        timer i usługa cotygodniowej aktualizacji
docs/             zrzuty ekranu i notatki pakowania
fdroid/           metadane F-Droid (zgłoszenie do fdroiddata)
fastlane/         teksty i obrazy do sklepu
```

## F-Droid

Projekt jest przygotowany do F-Droid: wolna licencja, brak trackerów, brak zależności od własnościowych usług, budowa ze źródeł. Metadane są w [`fdroid/metadata/`](fdroid/metadata/), a kroki zgłoszenia opisuje [`docs/FDROID.md`](docs/FDROID.md).

## Prywatność

- Bez analityki, raportowania awarii, reklam i kont.
- Zapytania sieciowe trafiają wyłącznie do publicznych endpointów pięciu providerów.
- Jedyny przechowywany sekret to opcjonalny klucz Unlid, trzymany w keystore platformy lub pliku `0600`.
- Manifest Androida prosi tylko o `INTERNET` i `RECEIVE_BOOT_COMPLETED`.

## Licencja

GPL-3.0-or-later. Szczegóły w [LICENSE](LICENSE).

Nazwy i znaki towarowe providerów należą do ich właścicieli. Projekt nie jest z nimi powiązany.
