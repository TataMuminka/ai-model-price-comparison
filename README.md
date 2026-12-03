# Porównywarka cen AI

Projekt w dwóch wersjach:

- **`Android/`** — aplikacja na Androida (APK + źródła + generator danych),
- **`Debian/`** — aplikacja desktopowa dla Debiana (pakiet `.deb` + źródła).

Interfejs jest ten sam: wpisujesz nazwę modelu, a aplikacja pokazuje ceny u **Venice.ai**, **OpenRouter**, **Unlid**, **DeepInfra** i **nanoGPT**.

## Automatyczna aktualizacja

Obie aplikacje pobierają ceny **bezpośrednio z publicznych API providerów** — bez GitHuba, serwera i konta. Przy starcie sprawdzają, czy lokalny cache jest starszy niż 7 dni; jeśli tak, pobierają nowe dane. Przycisk **„Sprawdź aktualizacje”** wymusza odświeżenie. Jeśli internetu nie ma, używany jest ostatni cache, a potem wbudowany snapshot.

Stabilność:

- każdy provider jest pobierany osobno — awaria jednego źródła nie blokuje pozostałych,
- nieudane pobranie jest ponawiane 3 razy (1 s, 2 s),
- dla providera, który zawiódł, zostają ostatnie dobre dane z cache,
- UI pokazuje, które źródła zawiodły.

Aktualizacja działa też w tle co tydzień: `JobScheduler` na Androidzie i timer systemd użytkownika na Debianie.

### Historia i alerty

Każdy model ma przyciski **Historia** i **Alert**. Historia zapisuje do 60 punktów cenowych (nowy punkt przy zmianie ceny lub co tydzień). Alerty są sprawdzane po każdej aktualizacji, a trafienia pokazują się jako banner po otwarciu aplikacji.

### Opcjonalny klucz Unlid

Unlid można pobierać przez publiczną stronę (scraping) albo przez `GET /v1/models` z kluczem. Klucz jest opcjonalny i służy **tylko do odczytu listy modeli**:

- Android: ikona **Ustawienia** (⚙) w prawym górnym rogu; klucz jest szyfrowany kluczem z Android Keystore i po zapisaniu niewidoczny (tylko zamiana/usunięcie),
- Debian: ikona **Ustawienia** (⚙) w aplikacji lub `UNLID_API_KEY`; klucz trafia do systemowego keyringu, a gdy go brak — do pliku `0600`,
- brak klucza = automatyczny powrót do scrapingu.

### Motyw

Obie wersje mają jasny i ciemny motyw. Domyślnie wybierany jest motyw systemowy, a sekcja **Motyw** w oknie **Ustawienia** pozwala przełączać auto / jasny / ciemny. Ustawienie jest zapamiętywane lokalnie.

## Gotowe pliki

- Android: `Android/CenyModeliAI-v<wersja>.apk` (np. `CenyModeliAI-v2.0.apk`); `CenyModeliAI.apk` to alias najnowszej wersji
- Debian: `Debian/PorownywarkaCenAI_2.0.0_all.deb`

## Budowanie wszystkiego

```bash
./build_all.sh
```

Skrypt:

1. odświeża ceny i buduje APK w `Android/`,
2. buduje pakiet `.deb` w `Debian/`.

## Osobno

Android:

```bash
cd Android
./update_all.sh          # odświeża ceny i buduje APK
./update_all.sh --offline # buduje APK z istniejącego index.html
```

Debian:

```bash
cd Debian
./build_deb.sh
```

## Przenoszenie na nową maszynę

Projekt jest samowystarczalny: nie ma bazy danych, serwera ani konta. Wystarczy skopiować katalog i mieć narzędzia systemowe.

```bash
./export_project.sh   # archiwum .tar.gz w katalogu nadrzędnym
./check_env.sh        # po skopiowaniu: sprawdzenie narzędzi i wersji
./verify.sh           # składnia + środowisko
./build_all.sh        # budowa APK i .deb
```

`./build_all.sh --offline` pomija pobieranie cen i używa istniejącego `Android/index.html` — przydatne, gdy nowa maszyna nie ma internetu.

Zachowaj `Android/android/debug.keystore` — bez tego samego klucza nowa wersja APK nie zainstaluje się jako aktualizacja. Szczegóły, lista zależności i typowe problemy: `MIGRACJA.md` w katalogu projektu.

## Praca nad projektem

Instrukcje dla agentów i deweloperów: `AGENTS.md`. Szybka weryfikacja: `./verify.sh` (składnia + środowisko) albo `./verify.sh --build` (dodatkowo buduje offline).

## Wymagania

- **Wspólne:** Python 3.8+ (tylko biblioteka standardowa), `zip`.
- **Android:** Android SDK (`build-tools` z `aapt2`, `d8`, `zipalign`, `apksigner`; platforma `android-35` lub nowsza) i JDK 17/21.
- **Debian:** `dpkg-deb` (pakiet `dpkg-dev`), `python3-gi`, `gir1.2-gtk-3.0`, `gir1.2-webkit2-4.1` lub `gir1.2-webkit2-4.0` (do działania aplikacji).

SDK i JDK są wykrywane automatycznie: SDK z `ANDROID_HOME`, `ANDROID_SDK_ROOT` i typowych miejsc; JDK z `JAVA_HOME`, `~/opt/jdk-*`, `~/.jdks`, `jbr` z Android Studio i `/usr/lib/jvm`. Preferowany jest JDK 17, potem 21. `./check_env.sh` sprawdza całość i podaje komendy instalacji.

## Licencja

Kod jest udostępniany na licencji **GPL-3.0-or-later**. Jeśli chcesz inną licencję (np. MIT/Apache-2.0), można ją zmienić przed publikacją.
