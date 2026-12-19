# Hlukoměr

Měření hluku mikrofonem telefonu, s widgetem na plochu. Ukazuje okamžitou hladinu
v dB(A), ekvivalentní hladinu LAeq, maximum, minimum a průběh. Měřit jde spustit
i zastavit přímo z widgetu, bez otevírání aplikace.

APK se sestavuje příkazem `assembleRelease` (viz *Sestavení*). Instalace na telefon:
zkopírovat soubor do telefonu, otevřít ho a povolit instalaci z neznámých zdrojů.
Android 7 a novější.

## Rychlý start

1. Otevřete aplikaci a klepněte na **● MĚŘIT**. Poprvé povolte mikrofon
   (a na Androidu 13+ oznámení, jinak nebude vidět oznámení o měření).
2. Velké barevné číslo je okamžitá hladina, pod ní stupnice 20–120 dB s pásmy
   TICHO / KLID / HLUK / SILNÝ HLUK / ŠKODLIVÝ. Bílý trojúhelník pod stupnicí je
   LAeq, červená čárka maximum.
3. **■ ZASTAVIT** měření ukončí. Výsledek zůstane na obrazovce i ve widgetu.
4. **SDÍLET** pošle souhrn a tabulku CSV (e-mail, WhatsApp, Disk…).

## Widget

Přidání: ⋮ → **Přidat widget na plochu**. Pokud to launcher neumí, dlouze podržte
prázdné místo na ploše → Widgety → Hlukoměr.

- **●** ve widgetu spustí měření. Na okamžik se otevře průhledná obrazovka.
  Android pustí mikrofon jen aplikaci, která je v popředí, a tohle je nejkratší
  cesta, jak to splnit.
- **■** měření zastaví. Zastavit jde i tlačítkem **Zastavit** v oznámení.
- Klepnutí jinam na widget otevře aplikaci.
- Pokud aplikace ještě nemá povolený mikrofon, ● otevře aplikaci a požádá o něj.
- **Velký widget** (výchozí 4 × 2): stav a doba měření, hladina, kategorie,
  graf poslední minuty a souhrn LAeq / max / min.
- **Malý widget** (když ho zmenšíte na úzký nebo jen jeden řádek vysoký):
  hladina, tlačítko a řádek „● 2:30 · LAeq 66,9“.
- Po skončení widget ukazuje poslední výsledek: LAeq, dobu, datum a čas, max,
  min a L90.
- Widget se obnovuje jednou za sekundu, jen když svítí displej. Se zhasnutým
  displejem měření běží dál, jen se nepřekresluje (šetří baterii).

## Zamčená obrazovka

Během měření jsou hodnoty vidět i bez odemykání:

- **Oznámení na zamčené obrazovce**: nahoře hladina a kategorie („63,7 dB(A) ·
  HLUK“), pod tím LAeq a maximum, vedle běžící doba měření. Tlačítko **Zastavit**
  funguje i na zamčeném telefonu. Obnovuje se po 2 s, se zhasnutým displejem po
  15 s (Always-On displej).
- **Android 16: Live Update**: měření se ukáže jako průběžná aktivita (jako
  navigace nebo minutka): ve stavové liště čip s hladinou („64 dB“) a oznámení
  na přednějším místě zamčené obrazovky. Kde to telefon ještě neumí, zůstane
  běžné oznámení. Live Update jde vypnout v nastavení oznámení aplikace.
- **Klepnutí na oznámení** otevře měření přímo nad zámkem, bez odemykání
  (Android 8.1+). Když necháte aplikaci otevřenou a telefon se zamkne, po
  rozsvícení se během měření ukáže místo zámku, podobně jako navigace.
- Bez měření se aplikace chová normálně: zámek ji zakryje. Po stisku ■ nad
  zámkem zůstane výsledek vidět, dokud displej nezhasne.
- Nad zámkem jde měřit, zastavit a kalibrovat. **Sdílet**, nastavení a přidání
  widgetu chtějí nejdřív odemknout.

Pokud oznámení na zámku nevidíte, zkontrolujte nastavení telefonu: Oznámení →
Oznámení na zamčené obrazovce → zobrazovat (u Samsungu i „obsah“, nejen ikony).
Klasické widgety na zamčené obrazovce telefony od Androidu 5 nepodporují. Widget je
připravený i pro zámek tam, kde to systém nabízí (tablety s Androidem 15+).

## Co znamenají hodnoty

| Údaj | Význam |
|---|---|
| **Teď** | okamžitá hladina s časovým vážením Fast (125 ms) nebo Slow (1 s) |
| **LAeq** | ekvivalentní hladina: „průměrná“ energie hluku za celou dobu měření; základní údaj pro posouzení hluku |
| **LAFmax / LAFmin** | nejvyšší a nejnižší okamžitá hladina |
| **LA10 · špičky** | hladina překročená 10 % doby: typické špičky (projíždějící auta) |
| **LA90 · pozadí** | hladina překročená 90 % doby: hluk pozadí, když zrovna nic nejede |

Prvních 0,25 s po startu se do statistik nepočítá (ustálení filtru).

### Volby (dole na obrazovce)

- **Vážení A / Z**: A odpovídá citlivosti lidského ucha (běžné pro hluk z dopravy,
  hygienické limity). Z je bez vážení, ukáže i hluboké hučení.
- **Odezva FAST / SLOW**: Fast sleduje rychlé změny, Slow je klidnější.
- **Doba ∞ / 1 min / 5 min / 15 min / 1 h**: měření se po uplynutí samo zastaví.
  Bez omezení měří až 24 hodin.
- Vážení, odezva a doba jdou měnit jen při zastaveném měření.

## Kalibrace

⋮ → **Kalibrace** (nebo dlaždice Kalibrace). Výchozí nastavení vychází z
požadavku Androidu na mikrofon (90 dB SPL při 1 kHz dává pevnou úroveň signálu),
telefony se ale liší o několik dB.

- Postavte telefon vedle **referenčního hlukoměru** (nebo nasaďte akustický
  kalibrátor 94 dB / 1 kHz) a tlačítky −1 / −0,1 / +0,1 / +1 dorovnejte
  hodnotu na displeji.
- Rozsah ±30 dB, **Výchozí** vrátí 0.
- Korekce platí hned a přepočítá i právě běžící měření.

## Přesnost

Je to orientační měření, ne úřední:

- po kalibraci obvykle **±2–3 dB**, bez kalibrace i 3–6 dB podle telefonu,
- pod asi **30–35 dB(A)** měří spíš šum mikrofonu (tichá ložnice vyjde výš),
- nad asi **100–110 dB** se mikrofon telefonu přebudí (koncert, sbíječka vyjde níž),
- telefony ořezávají hluboké a velmi vysoké tóny; vážení A je od 10 kHz výš
  o 1–3 dB nižší, na hluk z dopravy to vliv nemá,
- nezakrývejte mikrofon (spodní hrana telefonu), držte telefon volně, ne u těla;
  vítr do mikrofonu ukazuje nesmyslně vysoké hodnoty,
- pro měření, která mají platit před úřadem nebo soudem, je potřeba hlukoměr
  třídy 1 s ověřením a měření podle metodiky (autorizovaná laboratoř).

Když mikrofon nedává žádný signál (blokovaný v nastavení soukromí, používá ho
jiná aplikace), aplikace i widget to hlásí.

## Sdílení

**SDÍLET** pošle text se souhrnem a soubor `hluk-RRRRMMDD-HHMM.csv`:

- hlavička: začátek, doba, vážení, odezva, kalibrace, LAeq, max, min, L10, L50, L90,
- pak řádek za každou sekundu: čas, LAeq,1s a max za tu sekundu.

CSV je se středníky a desetinnou čárkou, v Excelu se otevře rovnou.
Po restartu aplikace zůstane jen uložený souhrn posledního měření (bez tabulky).

## Soukromí

Zvuk se nikam neukládá ani neodesílá. Aplikace z mikrofonu počítá jen hladiny
v dB a do paměti telefonu uloží souhrn posledního měření. Nemá oprávnění k
internetu. Soubor CSV se vytvoří až při sdílení.

## Sestavení

Čistá Java, Android SDK 36, minimum Android 7 (API 24), žádné knihovny v APK.

```bash
./gradlew assembleRelease          # APK v app/build/outputs/apk/release/
./gradlew testReleaseUnitTest      # testy (JUnit + Robolectric)
```

Podpisový klíč se čte z `keystore.properties` (není v gitu). Bez něj se release
podepíše ladicím klíčem.

Testy pokrývají:

- vážení A proti vzorci normy, kalibraci, LAeq, max/min, percentily, Fast/Slow,
- widget: spuštění z widgetu, velký a malý widget, zastavení z widgetu,
  uložený výsledek, chybějící oprávnění,
- aplikaci: měření, kalibraci, sdílení CSV, zablokovaný mikrofon,
- zamčenou obrazovku (na Androidu 16): oznámení s hodnotami a Live Update, zobrazení
  nad zámkem jen během měření, sdílení až po odemknutí,
- náhledy obrazovek a widgetů (`app/build/screens`).

Mikrofon v testech nahrazuje simulovaný signál. Na skutečném telefonu aplikace
zatím nebyla vyzkoušená.
