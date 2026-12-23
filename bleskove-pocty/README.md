# Neuro počty

Android aplikace, která z tebe postupně udělá „lidskou kalkulačku“: adaptivní trénink
počítání z hlavy, triky na rychlé počítání a odhady, mozkové hry na pracovní paměť
a ke každému triku krátká historie, kdo a proč ho vymyslel.

![Náhled](nahled.png)

## Instalace

Stáhni [`NeuroPocty-2.2.apk`](NeuroPocty-2.2.apk) do telefonu a otevři ho.
Android se zeptá na povolení instalace z neznámého zdroje (pro prohlížeč nebo
správce souborů, ze kterého APK otevíráš). Funguje od Androidu 7.0.
Nainstaluje se přes předchozí verze (i přes původní Bleskové počty 1.0) a převezme jejich statistiky.

## Jak trénuje

- **Úroveň 1–10 pro každou dovednost.** Rychlé a správné odpovědi příklady ztěžují,
  chyby ulehčují. Držíš se na hraně svých možností.
- **Denní trénink:** 20 příkladů na míru. Míchá dovednosti (prokládání), častěji vrací
  ty slabší a dlouho necvičené (rozložené opakování). Počítají se dny v řadě 🔥.
- **Neuronová mapa:** každý trik je jeden neuron, který se tréninkem rozsvěcuje.
- **Rozbor chyby:** když dvakrát chybuješ nebo dáš „Nevím“, ukáže se postup krok za krokem.

## Triky (53 dovedností v 7 skupinách)

- **Základy:** sčítání zleva, odčítání po částech, násobení rozkladem, dělení přes násobení,
  druhé mocniny.
- **Procenta a peníze:** procenta stavebnicí, prohoď procenta (8 % z 50 = 50 % z 8),
  slevy, zdražení a DPH, pravidlo 72, sleva na slevu, dělení v poměru (3 : 7 → 30 % a 70 %).
- **Ze života:** účet a dělení (vracení, spropitné, kdo komu kolik pošle), cena za kilo
  a porovnání balení, mzda a hodinovka (přesčasy, přidání), cesta a čas (km/h ↔ m/s, tempo běhu,
  měřítko mapy), sklon a spád (%, 1 : n, rampy, stupně), auto a palivo (litry, dojezd, cena cesty,
  spotřeba z tankování, elektroauto), byt a materiál (stěny, podlaha s prořezem, barva, beton,
  cena za m²), půjčky a splátky (přeplatek, „0 %“ splátky, kreditka, RPSN), hypotéka (úrok za měsíc,
  kolik jde na dluh, přeplatek, odhad splátky: 1 milion na 30 let při 5 % ≈ 5 400 Kč).
- **Rychlé triky:** × 5, × 9 a 99, × 11, × 25 a 125, zaokrouhli a oprav, zdvojuj a půl,
  kompenzace, doplněk do 100 a 1000, čtverec čísla s pětkou, násobení kolem stovky,
  zámek 10 (63 × 67 = 42 | 21), rozdíl čtverců, zkouška devítkou, poslední číslice (i vyřazování
  odpovědí v kvízu a cykly mocnin), násobení čísel 11–19, dělení 5, 25 a 50, čtverce kolem 50 a 100.
- **Kousky mistrů:** násobení do kříže, třetí odmocnina z krychle, den v týdnu z data
  (Conwayova metoda Doomsday).
- **Odhady a převody** (počítá se s tolerancí): odhad násobení a dělení, zlomky jako desetinná
  čísla, porovnání zlomků (rozdíl od 1, polovina, do kříže), odmocnina odhadem, mocniny dvojky, míle a kilometry (přes Fibonacciho čísla),
  stupně Fahrenheita.
- Každý trik má lekci: postup, živou ukázku s rozpisem a historii (Babylon, Fibonacci,
  Pacioli, Trachtenberg, soroban, Conway, římské akvadukty, Chammurapi…).

## Mozkové hry

- **Blesková řada** (flash anzan): čísla probliknou, sčítáš je.
- **Řetězec:** operace jedna po druhé, držíš mezivýsledek.
- **Číselná paměť** a **Pozpátku:** zapamatuj si řadu číslic, pak ji napiš (i odzadu).
- **PASAT:** čísla v pevném tempu, sčítáš vždy poslední dvě. Klinický test pozornosti.
- **Odhad teček:** odhadni počet bez počítání (trénink číselné intuice).

## Závod s časem

Sprint 60 s a 20 příkladů na čas, s vlastním výběrem dovedností a rekordy.
Záložka Pokrok ukazuje dny v řadě, úroveň, přesnost, graf posledních 14 dní a úrovně
všech dovedností.

## Jak je to postavené

Jedna aktivita (`MainActivity.java`) s WebView, které načte aplikaci z `app/src/main/assets/`:
`content.js` (dovednosti, lekce a generátory příkladů), `app.js` (úrovně, denní plán,
obrazovky), `index.html` a `style.css`. Data se ukládají do SharedPreferences přes
malý JS most, který zároveň obsluhuje vibrace. Žádné knihovny ani oprávnění.

Hru jde vyzkoušet i v prohlížeči: stačí otevřít `app/src/main/assets/index.html`
(data se pak ukládají do localStorage).

## Ikona

Zdroj je `tools/logo.png`. Po jeho výměně spusť `python3 tools/make_icons.py`, vytvoří ikony
pro všechna rozlišení i logo na úvodní obrazovku. Jednobarevná ikona pro motivy Androidu 13+
se kreslí zvlášť v `res/drawable/ic_launcher_monochrome.xml`.

## Sestavení

Potřeba je JDK 17+ a Android SDK (platforma 36).

```bash
echo "sdk.dir=/cesta/k/android-sdk" > local.properties
./gradlew assembleRelease
# výsledek: app/build/outputs/apk/release/app-release.apk
```

Release se podepisuje klíčem uvedeným v `keystore.properties` (není v gitu):

```properties
storeFile=/cesta/k/klici.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Bez tohoto souboru se release podepíše debug klíčem. Aktualizace přes už
nainstalovanou verzi projde jen se stejným klíčem; jinak je potřeba starou
verzi nejdřív odinstalovat (tím se smažou i statistiky).
