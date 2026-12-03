# Porównywarka cen AI — wersja Android

Prosta wyszukiwarka: wpisujesz nazwę modelu, a strona pokazuje ceny u **Venice.ai**, **OpenRouter**, **Unlid**, **DeepInfra** i **nanoGPT**.

## Jak używać

1. Kliknij dwukrotnie **`index.html`** — otworzy się w przeglądarce.
2. Wpisz nazwę modelu, np. `deepseek v4.1`, `qwen 3.8`, `glm 5.3`.
3. Możesz filtrować dostawców i sortować po cenie input/output.

Nie potrzeba internetu do samego przeglądania — dane są wbudowane bezpośrednio w `index.html`.

## Automatyczna aktualizacja

Aplikacja Android sprawdza przy starcie, czy lokalny cache jest starszy niż 7 dni. Jeśli tak, pobiera nowe ceny bezpośrednio z API providerów i zapisuje je w pamięci aplikacji. Ikona odświeżania (↻) w prawym górnym rogu wymusza pobranie od razu.

Każdy provider jest pobierany osobno, z trzema próbami i backoffem. Jeśli np. Unlid zawiedzie, pozostałe źródła nadal się aktualizują, a dla Unlid zostają ostatnie dobre dane z cache.

Jeśli internetu nie ma albo wszystkie źródła zawiodą, aplikacja używa ostatniego cache, a potem wbudowanego snapshotu.

## Opcjonalny klucz Unlid

Ikona **Ustawienia** (⚙) w prawym górnym rogu otwiera panel, w którym można zapisać klucz Unlid. Klucz jest używany wyłącznie do `GET https://api.unlid.ai/v1/models`; nie służy do inferencji.

Klucz jest **szyfrowany kluczem z Android Keystore** i zapisywany jako ciphertext w prywatnych danych aplikacji. Po zapisaniu nie jest wyświetlany — można go tylko zastąpić lub usunąć. Backup aplikacji jest wyłączony.

Bez klucza aplikacja scrapuje publiczną stronę Unlid. Jeśli klucz jest nieprawidłowy, aplikacja automatycznie wraca do scrapingu.

## Aktualizacja w tle

Android używa `JobScheduler` do cotygodniowej aktualizacji cache (co 7 dni, z wymogiem internetu). Zadanie jest `PERSISTED`, więc przetrwa restart urządzenia. System może opóźnić wykonanie (Doze, oszczędzanie baterii), ale przy następnym otwarciu aplikacji i tak sprawdzany jest wiek danych.

## Historia i alerty

Przy każdym modelu są przyciski **Historia** i **Alert**. Historia przechowuje do 60 punktów cenowych. Alerty są zapisywane lokalnie i sprawdzane po każdej aktualizacji; trafienia pojawiają się jako banner w aplikacji.

## Motyw

Sekcja **Motyw** w panelu **Ustawienia** przełącza auto / jasny / ciemny. Domyślnie używany jest motyw systemowy, a wybór jest zapamiętywany lokalnie.

## Jak zaktualizować wbudowany snapshot

Snapshot w `index.html` aktualizujesz w tym folderze:

```bash
python3 build.py
```

Albo kliknij dwukrotnie `update.sh` (Linux). Potem przebuduj APK:

```bash
cd android
./build_apk.sh
```

Skrypt pobiera:
- **Venice.ai** — `https://api.venice.ai/api/v1/models` (publiczne),
- **OpenRouter** — `https://openrouter.ai/api/v1/models` (publiczne),
- **Unlid** — publiczna strona `https://unlid.ai/models` (scraping, bo API wymaga klucza),
- **DeepInfra** — `https://api.deepinfra.com/v1/models` (publiczne),
- **nanoGPT** — `https://nano-gpt.com/api/models` (publiczne ceny za 1M tokenów).

Wymagania: Python 3.8+ i tylko biblioteka standardowa. Nic nie trzeba instalować.

## Aplikacja APK

W folderze jest gotowy plik **`CenyModeliAI-v<wersja>.apk`** (np. `CenyModeliAI-v2.0.apk`). `CenyModeliAI.apk` to alias najnowszej wersji.

1. Skopiuj go na telefon (przez USB, e-mail, Google Drive albo WhatsApp).
2. Otwórz plik na telefonie i pozwól na instalację z nieznanych źródeł.
3. Aplikacja działa offline — dane są w środku.

Aby przebudować APK po aktualizacji cen:

```bash
./update_all.sh
```

albo osobno:

```bash
python3 build.py
cd android
./build_apk.sh
```

Gdy nie ma internetu, można pominąć pobieranie i zbudować APK z istniejącego `index.html`:

```bash
./update_all.sh --offline
```

`build_apk.sh` sam wykrywa Android SDK (`ANDROID_HOME`, `ANDROID_SDK_ROOT`, `~/Android/Sdk`, `~/opt/android-sdk`) oraz najnowsze dostępne `build-tools` i platformę. Na nowej maszynie najpierw uruchom `../check_env.sh`.

APK jest podpisany kluczem debug — Android może pokazać ostrzeżenie „nieznany deweloper”. To normalne dla aplikacji spoza Sklepu Play.

## Pliki

- `index.html` — interfejs z wbudowanymi danymi (generowany, samodzielny plik),
- `template.html` — szablon interfejsu,
- `data.js` / `data.json` — te same dane dodatkowo, do innych narzędzi,
- `build.py` — pobiera i zapisuje ceny,
- `update.sh` — uruchamia `build.py`.

## Ograniczenia

- Ceny są w USD za 1 mln tokenów.
- Unlid jest scrapowany ze strony — jeśli zmienią HTML, skrypt może przestać działać.
- „Najtaniej” oznacza najniższą cenę wśród aktualnie wyświetlonych wyników, a nie porównanie tego samego modelu między dostawcami.
- Featherless nie jest uwzględniony.
