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
- `Android/android/` — źródła Java, manifest, `build_apk.sh`, `sdk_env.sh` (wykrywanie SDK i JDK), `res/values/strings.xml` (angielski) i `res/values-pl/strings.xml` (polski).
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
- `Debian/Instalatory/` — archiwum wydanych pakietów `.deb`, uzupełniane automatycznie przez `build_deb.sh`. Zostawić.

### Publikacja

- `README.md` — dokumentacja po angielsku (główna dla GitHuba), `README.pl.md` — po polsku.
- `CHANGELOG.md` — historia zmian (Keep a Changelog).
- `docs/screenshots/` — zrzuty ekranu aplikacji desktopowej (EN, PL).
- `docs/FDROID.md` — instrukcja zgłoszenia do F-Droid.
- `fdroid/metadata/pl.rozmowa.cenymodeli.yml` — metadane do `fdroiddata`.
- `fastlane/metadata/android/{en-US,pl-PL}/` — teksty i obrazy listingu sklepu.

### Narzędzia projektu

- `check_env.sh` — sprawdza Python, JDK, Android SDK, `dpkg-deb`, GTK/WebKit.
- `verify.sh` — składnia bash/Python + `check_env.sh`; `--build` dodatkowo buduje offline.
- `export_project.sh` — tworzy archiwum do przeniesienia na inną maszynę.
- `MIGRACJA.md` — instrukcja przenoszenia i typowe problemy.
- `.github/workflows/ci.yml` — CI: składnia, kontrola środowiska i budowa offline.

### Tłumaczenia

- Interfejs web (wspólny dla Androida i Debiana): obiekt `I18N` w `Android/template.html`, klucze `pl` i `en`. Wybór języka w Ustawieniach (`localStorage['app-lang']`: `auto`/`pl`/`en`).
- Teksty natywne Androida: `res/values/strings.xml` (angielski, domyślny) i `res/values-pl/strings.xml`.
- Komunikaty statusu z Pythona i Javy są przekazywane jako kody (`{code, params}`) i tłumaczone w warstwie HTML — nie dodawaj gotowych zdań w kodzie natywnym.
- Tytuł okna Debiana pochodzi z `document.title`, więc zmienia się razem z językiem.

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
- Przy podnoszeniu wersji zaktualizuj **oba** miejsca oraz wpis w `CHANGELOG.md` i `Builds:` w metadanych F-Droid. Nazwa APK wynika z manifestu, nazwa `.deb` z `control`.
- Wydanie na GitHubie: tag `v<wersja>` (np. `v2.1`) zgodny z polem `commit` w metadanych F-Droid.

## Pliki generowane — nie edytuj ręcznie

- `Android/index.html` — generowany z `Android/template.html` przez `Android/build.py`.
- `Android/data.js`, `Android/data.json` — generowane przez `Android/build.py`.
- `Android/android/build/`, `Android/android/assets/` — budowa APK.
- `Debian/build/` — budowa `.deb`.
- `Debian/app/index.html` — kopiowany przez `Debian/run.sh` z `Android/index.html`.
- `__pycache__/`, `*.pyc`.

Zmiany w UI rób w `Android/template.html`, potem uruchom `python3 Android/build.py` (albo `./build_all.sh`), żeby odświeżyć `index.html`.

## Ważne zasady

- **Klucz podpisujący nie jest w repozytorium.** `Android/android/debug.keystore` jest w `.gitignore`. Zachowaj własną kopię — bez tego samego klucza nowa wersja APK nie zainstaluje się jako aktualizacja. `build_apk.sh` tworzy nowy klucz, jeśli pliku brakuje. Do F-Droida buduj z `SIGN_APK=0` (F-Droid podpisuje własnym kluczem).
- **Nie commituj kluczy API.** Klucz Unlid jest opcjonalny i wpisywany w Ustawieniach. Na Debianie trafia do keyringu albo `~/.config/porownywarka-cen-ai/unlid_key` (0600).
- **Dokumenty robocze trzymaj poza repozytorium.** Mapy drogowe, notatki planistyczne, listy zadań i szkice trzymaj w katalogu nadrzędnym (np. `../porownywarka-cen-ai-roadmap.md`), nie w projekcie. Repozytorium jest publiczne, a wszystko, co trafi do historii, w niej zostaje — usunięcie pliku nie usuwa go z historii gita i wymaga przepisania historii oraz wymuszonego pushu.
- **Nie hardcoduj ścieżek do SDK ani JDK.** `build_apk.sh` wykrywa SDK przez `ANDROID_HOME`/`ANDROID_SDK_ROOT` i typowe lokalizacje, a JDK przez `JAVA_HOME`, `~/opt/jdk-*`, `~/.jdks`, `jbr` i `/usr/lib/jvm` — oba przez funkcje z `Android/android/sdk_env.sh` (`find_android_sdk`, `find_jdk`, `use_jdk`).
- **Nie zakładaj sieci.** `--offline` ma działać z istniejącym `index.html`.
- **Nie edytuj wygenerowanych plików**, jeśli zmiana należy do szablonu lub źródeł.
- **Gotowe APK/DEB są częścią projektu.** Nie usuwaj ich bez potrzeby; przebudowa nadpisuje pliki.
- **Zachowaj styl:** Python 3.8+, tylko biblioteka standardowa; bash `set -euo pipefail`; komunikaty UI przez tłumaczenia (patrz „Tłumaczenia”), identyfikatory w kodzie po angielsku. Dokumentacja: `README.md` po angielsku, `README.pl.md` i `AGENTS.md`/`MIGRACJA.md` po polsku.
- **Commity:** Conventional Commits, po angielsku, atomowo. Tożsamość gita ustawiona lokalnie w repo (`tatamuminka <tatamuminka@users.noreply.github.com>`).

## Rytm pracy

Projekt prowadzi **jedna osoba** i ma wyglądać na taki, a nie na masowo
generowany. Rytm jest częścią wiarygodności, nie formalnością.

### Zasada trzech miesięcy

F-Droid wymaga co najmniej 3 miesięcy aktywnego rozwoju **przed** przyjęciem
aplikacji (Quality point 6). Zegar liczy się od pierwszego publicznego commita
— **2026-12-03** — więc ponowne zgłoszenie MR wypada około **2027-03-03**.
Nie usuwać ani nie tworzyć repozytorium od nowa: zegar by się zresetował.

### Odstępy

| Odstęp od ostatniego commita | Działanie |
| --- | --- |
| < 7 dni | Za wcześnie — odłożyć commit do następnego okna, chyba że to poprawka bezpieczeństwa lub błędu blokującego |
| 7–21 dni | W normie — pracować i commitować |
| > 21 dni | Za długo — projekt wygląda na porzucony, zrobić jeden mały commit |

Cel: **commit co 1–2 tygodnie**. Jedna funkcja na cykl wydania, nie trzy naraz.

### Mechanizm

Katalogi robocze leżą **poza repozytorium**:

```
~/Projekty/
├── porownywarka-cen-ai-work/       brudnopis: notatki, katalogi W<tydzien>/
├── porownywarka-cen-ai-roadmap.md  mapa drogowa
└── porównywarka cen AI/            repozytorium — tylko gotowe pliki
```

Przed rozpoczęciem pracy uruchom `~/Projekty/porownywarka-cen-ai-work/rytm.sh`.
Skrypt pokazuje datę ostatniego commita, liczbę dni i numer tygodnia ISO oraz
mówi, czy to dobre okno na commit.

Pracę nad danym tygodniem trzymaj w `porownywarka-cen-ai-work/W<ISO>/`
(np. `W50`). Do projektu kopiuj **tylko gotowe pliki**, po weryfikacji.

### Gdy ktoś się spieszy

Jeśli pojawia się pokusa, żeby zrobić kilka commitów tego samego dnia —
zatrzymać się i poczekać do następnego okna. Lepiej mieć mniej commitów
rozłożonych w czasie niż dużo w jednym dniu. Wyjątek: poprawka bezpieczeństwa
i błąd blokujący budowę — wtedy commit od razu, z uzasadnieniem w treści.

## Audyt kodu

Audyt uruchamia się **subagentami**. Każdy startuje z pustym kontekstem — nie
widzi rozmowy ani wcześniejszych ustaleń, więc prompt musi być samowystarczalny.

### Ile agentów

| Skala | Agenci | Kiedy |
| --- | --- | --- |
| Szybki przegląd | 1 | po drobnej zmianie, 20–30 min |
| **Standard** | **4** (3 audytorów + adwersarz) | przed wydaniem lub zgłoszeniem do dystrybucji |
| Głęboki | 5 (+ wydajność i dostępność) | gdy zmienia się UI albo rośnie liczba danych |

Powyżej pięciu nic nie zyskujesz: każdy agent czyta repozytorium od zera, więc
kolejni robią tę samą pracę i przynoszą sprzeczne ustalenia.

### Role

| Rola | Zakres |
| --- | --- |
| **Logika** | logika domenowa, zgodność powtórzonych implementacji, cache, historia, formaty dat |
| **Bezpieczeństwo** | powierzchnia ataku, uprawnienia, przechowywanie sekretów, wstrzykiwanie danych |
| **Gotowość dystrybucyjna** | pakowanie, metadane, build z czystego klona, wymagania sklepu |
| **Adwersarz** | obala ustalenia trzech powyższych; nie szuka nowych błędów |

Adwersarz jest najważniejszy. Bez niego raport zawiera twierdzenia, które
wyglądają wiarygodnie, a są fałszywe — zdarzyło się to przy pierwszym audycie
tego projektu.

### Co musi być w promptcie

1. Rola i brak interesu: „jesteś zewnętrznym recenzentem, nie współtworzyłeś tego kodu”.
2. Zakaz modyfikacji + dowód: `git status --porcelain` musi być pusty.
3. Zakaz czytania sekretów; wolno sprawdzić istnienie i uprawnienia (`ls -l`).
4. Praca robocza poza repozytorium, ze sprzątaniem po sobie.
5. Wzorzec dowodu: `plik:linia` + polecenie + wynik. Opinia bez polecenia jest odrzucana.
6. Próg „potwierdzone”: błąd jest potwierdzony tylko wtedy, gdy jest **osiągalny
   z niezaufanego wejścia**. Wykonalność bez osiągalności to nie błąd krytyczny.
7. Format raportu: podsumowanie, tabela ustaleń, co sprawdzono, czego nie
   sprawdzono, top 5 priorytetów, ryzyko dystrybucyjne.
8. Wskazanie commita, którego dotyczy audyt.

### Szkielet promptu

```
Przeprowadź audyt projektu <PROJEKT>.
Zakres: <ROLA>. Commit: <HASH>. Jesteś zewnętrznym recenzentem.

Zasady:
- NIE modyfikuj plików w repozytorium. Na końcu pokaż `git status --porcelain`.
- Nie czytaj sekretów (klucze, tokeny, konfiguracja użytkownika, keystore).
  Wolno sprawdzić istnienie i uprawnienia (`ls -l`).
- Praca robocza tylko poza repozytorium: <KATALOG_ROBOCZY>. Posprzątaj.

Zakres: <CO DOKŁADNIE>
Poza zakresem: <CZEGO NIE RUSZA>

Wymagania:
- Każde ustalenie: plik:linia + polecenie + wynik. Bez dowodu = odrzucone.
- Błąd jest potwierdzony tylko gdy osiągalny z niezaufanego wejścia.
- Napisz też, czego nie mogłeś zweryfikować i dlaczego.

Format: podsumowanie (5–10 zdań), tabela ustaleń (waga, obszar, plik:linia,
problem, dowód, rekomendacja), co zweryfikowałem (polecenie + kod wyjścia),
czego nie mogłem, top 5 priorytetów, ryzyko dla dystrybucji.
```

### Prompt adwersarza

```
Oto raporty audytu projektu <PROJEKT> (commit <HASH>) — trzy niezależne zakresy.
Dla każdego ustalenia zwróć werdykt: POTWIERDZONE / OBALONE / NIE DA SIĘ SPRAWDZIĆ.
Każdy werdykt z poleceniem i wynikiem. Nie szukaj nowych błędów.
Zasady jak wyżej: nie modyfikuj repozytorium, nie czytaj sekretów.
```

### Polecenie zlecające

Do wklejenia w rozmowie z agentem. **Użytkownik nie musi znać hasha** — agent
ustala go sam (`git rev-parse --short HEAD`) i wpisuje do promptów subagentów.

> Zrób audyt standardowy tego projektu.
> Ustal sam, którego commita dotyczy, i podaj go w promptach.
> Uruchom czterech subagentów: trzech audytorów równolegle, potem adwersarza.
> Każdy startuje z pustym kontekstem, więc daj mu kompletny, samowystarczalny prompt.
> Zasady audytu: AGENTS.md, sekcja „Audyt kodu” — każdy subagent ma ją przeczytać.
> Adwersarz dostaje trzy raporty i zwraca werdykt dla każdego ustalenia:
> POTWIERDZONE / OBALONE / NIE DA SIĘ SPRAWDZIĆ — z poleceniem na każde.
> Nie szuka nowych błędów.
> Na końcu przedstaw wspólną listę z oznaczeniem, co potwierdzone, a co obalone.
> Napisz wszystko prostym językiem, bez żargonu — czytelnik się dopiero uczy.

### Zasady ogólne

- Raport bez dowodu jest odrzucany — także wtedy, gdy brzmi przekonująco.
- Ustalenie „potwierdzone” wymaga wykazania **osiągalności**, nie tylko wykonalności.
- Gdy audytor i adwersarz się różnią, rozstrzyga polecenie, nie przekonanie.
- Wyniki audytu są dokumentem roboczym: nie trafiają do repozytorium, chyba że
  jako konkretne zadania w dokumentacji.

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

## Stan projektu (na 2026-12-03)

- Wersja Debian: `2.1.0`; Android: `2.1` (`versionCode 12`).
- Gotowe APK/DEB są w projekcie.
- Repozytorium git zainicjowane, gałąź `main`, klucz podpisujący poza repozytorium.
- Interfejs w wersjach EN/PL, wybór języka w Ustawieniach.
- Metadane F-Droid i fastlane przygotowane; publikacja wymaga ręcznego MR do `fdroiddata` (patrz `docs/FDROID.md`).
- Ostatnia weryfikacja: `./verify.sh` exit 0; `./build_all.sh --offline` zbudował APK 2.1 i `.deb` 2.1.0; APK 2.1 zainstalowany i sprawdzony na emulatorze (API 36), UI EN/PL.
