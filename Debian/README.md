# Porównywarka cen AI — wersja Debian

Desktopowa wersja tej samej wyszukiwarki co aplikacja Android. Wyświetla lokalny interfejs HTML w oknie WebKitGTK.

Aplikacja sama pobiera ceny bezpośrednio z publicznych API providerów (Venice, OpenRouter, DeepInfra, nanoGPT) oraz ze strony Unlid. Nie wymaga GitHuba, serwera ani konta. Dane są zapisywane w `~/.local/share/porownywarka-cen-ai/prices.json`, a wbudowany snapshot służy jako fallback offline.

Każdy provider jest pobierany osobno, z trzema próbami i backoffem. Jeśli np. Unlid zawiedzie, pozostałe źródła nadal się aktualizują, a dla Unlid zostają ostatnie dobre dane z cache.

## Opcjonalny klucz Unlid

Klucz można zapisać w panelu **Ustawienia** (⚙) w prawym górnym rogu okna. Jest przechowywany w systemowym keyringu (libsecret / GNOME Keyring / KWallet), jeśli jest dostępny. W przeciwnym razie trafia do `~/.config/porownywarka-cen-ai/unlid_key` z uprawnieniami `0600`. Klucz jest używany tylko do `GET /v1/models`. Bez klucza aplikacja scrapuje publiczną stronę Unlid.

Do testów CLI:

```bash
UNLID_API_KEY=ul-... python3 app/updater.py --check
```

## Cotygodniowa aktualizacja w tle

Pakiet instaluje timer systemd użytkownika. Włącz go raz:

```bash
systemctl --user daemon-reload
systemctl --user enable --now porownywarka-cen-ai-update.timer
```

Timer uruchamia się co tydzień (`OnCalendar=weekly`), a `Persistent=true` nadrabia zadanie po wyłączeniu komputera.

## Historia i alerty

Przy każdym modelu są przyciski **Historia** i **Alert**. Historia przechowuje do 60 punktów cenowych. Alerty są zapisywane lokalnie i sprawdzane po każdej aktualizacji; trafienia pojawiają się jako banner w aplikacji.

## Motyw

Sekcja **Motyw** w panelu **Ustawienia** przełącza auto / jasny / ciemny. Wybór jest zapamiętywany lokalnie, a okno GTK dostosowuje się do wybranego trybu.

## Instalacja

Na nowej maszynie najpierw sprawdź środowisko:

```bash
../check_env.sh
```

Skrypt wskaże brakujące narzędzia i poda komendy instalacji. Następnie zbuduj pakiet (albo użyj gotowego `PorownywarkaCenAI_2.0.0_all.deb`):

```bash
./build_deb.sh
```

Następnie zainstaluj:

```bash
sudo apt install ./PorownywarkaCenAI_2.0.0_all.deb
```

`apt` sam dociągnie zależności:

- `python3`
- `python3-gi`
- `gir1.2-gtk-3.0`
- `gir1.2-webkit2-4.1` lub `gir1.2-webkit2-4.0` (Debian 12)

Po instalacji aplikacja pojawi się w menu jako **Porównywarka cen AI**. Można ją też uruchomić z terminala:

```bash
porownywarka-cen-ai
```

## Uruchomienie bez instalacji

```bash
./run.sh
```

Skrypt kopiuje aktualny `index.html` z wersji Android i uruchamia okno.

## Aktualizacja cen

Aplikacja sprawdza przy starcie, czy cache jest starszy niż 7 dni, i wtedy pobiera nowe dane. Przycisk **„Sprawdź aktualizacje”** wymusza pobranie od razu.

Ręcznie, bez uruchamiania okna:

```bash
python3 app/updater.py --check
python3 app/updater.py --output ~/.local/share/porownywarka-cen-ai/prices.json
```

## Struktura

- `app/porownywarka.py` — okno GTK + WebKit,
- `app/launcher.sh` — launcher instalowany w `/usr/bin`,
- `packaging/` — pliki metadanych Debiana,
- `build_deb.sh` — buduje pakiet `.deb`,
- `run.sh` — szybki test bez instalacji.

## Uwagi

- Aplikacja działa offline; dane są wbudowane w `index.html`.
- Kliknięcie modelu otwiera stronę providera w domyślnej przeglądarce.
- Jeśli WebKitGTK nie jest dostępny, aplikacja otworzy interfejs w przeglądarce.
