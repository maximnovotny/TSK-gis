# Půdorys

Zaměření místností laserovým dálkoměrem **Leica DISTO** přes Bluetooth a kreslení
půdorysů v telefonu. Aplikace sama radí, co změřit dál, dopočítá tvar místnosti,
pozná nesedící míry, umí obrys nasnímat kamerou (AR), ukáže byt ve 3D, umístí ho
na mapu s katastrem a pošle výkres jako PDF, DXF, CSV nebo 3D model OBJ.

Android 7 a novější. APK se instaluje zkopírováním do telefonu, otevřením
a povolením instalace z neznámých zdrojů.

> **Netestováno na skutečném DISTU D8 ani na telefonu s ARCore.** Logika, obrazovky
> a ukázkové DISTO jsou ověřené automatickými testy. Spojení s D8 vychází z dokumentace
> Leica a zkušeností jiných vývojářů (viz *Zdroje*). Pokud D8 hlásí chybu 240,
> pomůže nastavení v kapitole *Chyba 240*.

## Rychlý start

1. Při prvním spuštění je připravený projekt **Ukázka – byt 2+kk**: čtyři místnosti,
   některé celé změřené, některé jen částečně. Dá se na něm všechno vyzkoušet.
2. Vpravo nahoře je čip dálkoměru. Bez přístroje zvolte **Ukázkové DISTO**: tlačítko
   **Změřit** pak „změří“ stěnu, jako by míra přišla z DISTA.
3. **+ Nový projekt** → název a adresa → **+ Místnost** → název a tvar
   (obdélník, tvar L, zkosený roh, nakreslit prstem, nebo kamerou).
4. Měřte stěny v pořadí, jak svítí oranžově. Míra z DISTA se zapíše sama
   a aplikace přejde na další stěnu.

## Spárování DISTO D8

D8 má klasický Bluetooth (SPP), ne Bluetooth Smart.

1. Na DISTU zapněte Bluetooth (v menu přístroje; na displeji se objeví symbol Bluetooth).
2. V telefonu: **Nastavení → Bluetooth → Spárovat nové zařízení → „DISTO…“**.
   Když se ptá na PIN, bývá **0000**.
3. V Půdorysu klepněte na čip dálkoměru (nebo ⋮ → **Dálkoměr**) a v části
   **Spárovaná** vyberte své DISTO. Tečka zezelená, když je spojeno.
4. Změřte tlačítkem **ON/DIST** a míru pošlete modrým tlačítkem **Bluetooth**
   (u D8 vpravo nahoře na klávesnici). Telefon pípne, zavibruje a míra se zapíše
   do cílové stěny. Když D8 pošle stejnou míru dvakrát po sobě, zapíše se jen jednou.

Výběr nabízí i novější DISTA s Bluetooth Smart (D1, D2, D110, D510, D810, X3, X4).
Ta se hledají v části **V okolí** a nepárují se v nastavení telefonu.
U nich jde měření spustit i tlačítkem **Změřit** v aplikaci.

### Měření tlačítkem v telefonu (D8)

Tlačítko **Změřit** pošle D8 povel k měření. Leica ho pro D8 nepopisuje, proto je
pokusné. Když D8 odpoví **E203** (povel nerozpoznán), aplikace sama zkusí další podoby
povelu: `g`, „zapnout laser, pak `g`“, `g` jen s CR, `g` bez konce řádku. Podobu, která
zabere, si zapamatuje. Když nezabere žádná, měření z telefonu vypne a ukáže, jak měřit
na DISTU. Zapnout nebo vybrat podobu ručně jde v
⋮ → **Nastavení měření → DISTO D8… → Měření z telefonu**.

### Záznam komunikace

Když něco nejde, otevřete **Dálkoměr → Záznam** (nebo ⋮ → Nastavení měření → DISTO D8…
→ Záznam komunikace) a tlačítkem **Sdílet** ho pošlete. Je v něm, co aplikace poslala (→)
a co DISTO odpovědělo (←), s časem na milisekundy.

### Chyba 240

Podle návodu Leica čeká D8 po odeslání míry na potvrzení, že ji telefon přijal.
Když potvrzení nedostane, ukáže **chybu 240**. Přesná podoba potvrzení není veřejně
popsaná, proto aplikace umí tři varianty:

⋮ → **Nastavení měření → DISTO D8… → Potvrzení přijetí míry**

- **cfm (doporučeno)**: výchozí,
- **Prázdný řádek**,
- **Nepotvrzovat**.

Když DISTO vrátí chybovou zprávu, aplikace sama zkusí další variantu a zapamatuje si ji.
Pokud chyba 240 přetrvává, přepněte variantu ručně a změřte znovu.
Míra se v aplikaci obvykle zapíše i při chybě 240. Chyba hlavně znamená, že DISTO
nedostalo potvrzení.

### Chybová hlášení DISTA

| Kód | Význam |
|---|---|
| E203 | povel nerozpoznán (aplikace zkusí jinou podobu povelu) |
| E240 | chyba přenosu Bluetooth (viz *Chyba 240*) |
| E252 / E253 | přístroj je přehřátý / moc studený |
| E255 | slabý odraz – zamiřte na světlejší plochu |
| E256 | příliš silný odraz – zamiřte na matnější plochu |
| E257 | moc světla v pozadí |
| E258 | mimo rozsah měření |
| E260 | paprsek byl přerušen, zopakujte |

## Měření místnosti

- **Barvy kót**:
  - černá = změřeno,
  - modrá **≈** = dopočteno z ostatních měr,
  - šedá **~** = odhad z náčrtu,
  - fialová **AR** = z kamery.
- **Uzávěr** nahoře ukazuje, o kolik se změřený obrys nesejde.
  - Zelená: do 1 cm.
  - Oranžová: do 3 cm.
  - Červená: víc, nejspíš je některá míra špatně nebo roh není pravý.
- Výpočet je vyrovnání metodou nejmenších čtverců. Délky z DISTA mají váhu ±3 mm,
  míry z kamery ±3 cm, pravé úhly z náčrtu jsou jen přibližné. Když přidáte
  **úhlopříčku**, úhly se upřesní z měr a uzávěr se rozpočítá.
- Panel dole:
  - **Stěna / Výška / Úhlopříčka / + Otvor** volí, co se měří.
  - Šipky ‹ › přepínají cíl.
  - Pod nimi je velké číslo a návod, odkud kam mířit.
- **Ručně** zapíše míru z klávesnice. **Zpět** vrátí poslední krok.
- **Otvory**: dveře, okna a průchody. Měří se postupně: šířka → výška → parapet.
  Dveře se kreslí s křídlem, okna dvojitou modrou čarou.
- **Klepnutí na stěnu** ji vybere pro měření. **Dlouhé podržení** otevře nabídku
  (ruční zadání, smazání míry, přidání dveří nebo okna). **Klepnutí na roh** zadá úhel nebo úhlopříčku.
- **Úprava tvaru** (tužka nahoře):
  - rohy jdou táhnout a přichytávají se k osám sousedů a k mřížce 5 cm;
  - **+** uprostřed stěny přidá roh;
  - dlouhé podržení rohu ho smaže.
- **Nakreslit**:
  - klepáním po rozích, směr se přichytává po 45° a délka po 5 cm;
  - klepnutí na první roh obrys uzavře.
- První změřená stěna přepočítá měřítko náčrtu, takže odhady ostatních stěn sedí
  hned od začátku.

## AR – obrys kamerou

Na telefonech s **Google Play Services for AR (ARCore)**:

1. Nová místnost → **Kamerou (AR)**.
2. Pomalu pohybujte telefonem, dokud aplikace nenajde podlahu.
3. Zaměřte středový kříž na roh u podlahy → **Přidat roh**. U dalších rohů
   se ukazuje živá délka stěny.
4. U prvního rohu se tlačítko změní na **Uzavřít**. **Hotovo** vytvoří místnost.

Stěny z kamery jsou fialové s přesností v řádu centimetrů. Aplikace je pak nabídne
k přeměření DISTEM. Telefony bez ARCore tuto volbu nenabízejí.

## Podlaží a uspořádání

- Projekt má podlaží (čipy nahoře, **+ Podlaží**). Dlouhé podržení podlaží ho
  přejmenuje, nastaví tloušťku příček nebo smaže.
- **Uspořádat**:
  - místnosti jde táhnout a otáčet (↺ 90°, ↻ 90°, **Úhel…**);
  - po puštění se místnost přichytí ke stěně souseda;
  - mezi místnostmi zůstane mezera na tloušťku příčky (výchozí 15 cm).
- Nová místnost se sama umístí vedle ostatních.
- Souhrn podlaží:
  - podlahová plocha, obvod, objem;
  - plocha stěn bez otvorů (pro malování);
  - délka lišt bez dveří.

## 3D model

Otevírá se tlačítkem **3D model**: v místnosti ikonou krychle v horní liště,
v projektu čipem vedle podlaží (celé podlaží).

- Ovládání:
  - jedním prstem otáčení;
  - dvěma prsty posun a přiblížení;
  - dvojí ťuknutí nebo ikona rámečku vrátí výchozí pohled;
  - ťuknutí na podlahu vybere místnost: nahoře se ukáže plocha, výška, objem
    a počet oken a dveří;
  - podržení místnost otevře k měření.
- Stěny:
  - **Odkrýt přední**: stěny blíž k vám se sníží na 30 cm a je vidět dovnitř.
    Při otáčení se snižují vždy ty přední;
  - **Celé stěny**: všechny stěny v plné výšce;
  - **Řez 1 m**: vodorovný řez v 1 m, jako na půdorysu.
- **Kóty** ukážou délky stěn. **Shora** přepne na pohled z ptačí perspektivy.
- Dveře, průchody a okna jsou vyřezané ve stěnách. Dveřní křídlo je otevřené
  dovnitř, stejně jako na výkresu. Stěny mají tloušťku příček podlaží.
- Neznámá výška místnosti se bere 2,60 m a v popisu je „~“.
- **Sdílet**:
  - **obrázek** aktuálního pohledu (PNG);
  - **3D model OBJ** zobrazené místnosti nebo podlaží.

### Soubor OBJ

- Otevře ho Blender, online 3D prohlížeče i slicery pro 3D tisk (PrusaSlicer,
  Cura). Vedle je soubor MTL s barvami (podlaha, stěna, sklo, dveře).
- Jednotky jsou **metry**, osa Y míří nahoru. Každá místnost má vlastní objekty
  (`3_NP_Loznice_steny`, `…_podlaha`, `…_okna`, `…_dvere`).
- Export celého projektu skládá podlaží nad sebe (výška místností + 30 cm strop).
- Tělesa jsou uzavřená (podlahová deska 10 cm, stěny v plné výšce), takže jdou
  rovnou tisknout.
- **3D tisk v měřítku 1:100**: slicer bere čísla jako milimetry, byt 10 m by měl
  10 mm. Zvětšete model na **1000 %**: 10 m bude 10 cm a příčka 15 cm bude 1,5 mm.

## Mapa a katastr

- **Mapa** na úvodní obrazovce ukazuje všechny umístěné projekty. Klepnutím
  na půdorys se projekt otevře.
- V projektu **Mapa → Přesunout** zapne umisťování:
  - posunujte mapu, půdorys zůstává uprostřed;
  - natáčí se ↺ ↻ po 5°, podržením po 1°;
  - **Uložit polohu** ho uloží.
- Hledání adresy (lupa) a vlastní poloha.
- Vrstvy:
  - **Letecká mapa** (Esri World Imagery);
  - **Základní mapa (OSM)**;
  - **Katastr nemovitostí (ČÚZK)**: hranice a čísla parcel. Katastr se ukáže až
    při velkém přiblížení, to je omezení služby ČÚZK.

Mapa potřebuje internet. Projekty zůstávají jen v telefonu. Ven jdou jen požadavky
na mapové dlaždice a hledaná adresa.

## Export

**Export** v projektu, zaškrtněte formáty, pak **Sdílet** (e-mail, WhatsApp, Disk…):

- **PDF**: A4.
  - Výkres každého podlaží s kótami, otvory, grafickým měřítkem a legendou.
  - **3D pohled** na každé podlaží s odkrytými předními stěnami.
  - **Výkaz výměr**: podlaha, obvod, výška, objem, stěny čistě, lišty; součty za
    podlaží a za projekt.
  - Seznam všech měr po místnostech.
- **DXF**: pro AutoCAD, BricsCAD, ZWCAD a podobné. Jednotky mm, vrstvy MISTNOSTI,
  OTVORY, KOTY a TEXT.
- **CSV**: tabulka pro Excel (středník, desetinná čárka, UTF-8).
- **OBJ**: 3D model celého projektu (viz *3D model*).

## Sestavení

```
cd pudorys
gradle assembleRelease testReleaseUnitTest lintRelease
```

Podpis release buildu se čte z `keystore.properties`. Ten soubor ani klíč nejsou
v repozitáři.

Testy (Robolectric) projdou:

- výpočet tvaru a vyrovnání;
- protokol DISTA (GSI, BLE);
- celé měření s ukázkovým DISTEM, včetně kroku zpět;
- AR → místnost;
- přichytávání místností a otáčení v podlaží;
- data pro mapu;
- export DXF, CSV a OBJ;
- 3D model: uzavřená tělesa se správným objemem, odkrytí předních stěn, pořadí
  kreslení zezadu dopředu, výběr místnosti ťuknutím;
- výběr dálkoměru.

`ScreenshotTest` uloží náhledy obrazovek do `app/build/screens`.

## Zdroje

- Leica: [DISTO connectivity overview](https://shop.leica-geosystems.com/sites/default/files/2019-03/disto_connectivity_overview_en.pdf),
  [Bluetooth a aplikace na Androidu](https://shop.leica-geosystems.com/sites/default/files/2019-02/leica_disto_bluetooth_and_apps_getting_started_on_android_en.pdf),
  [návod DISTO D8](https://shop.leica-geosystems.com/sites/default/files/2019-03/leica_disto_d8_user_manual_767718_en.pdf)
- Formát GSI: [Total Open Station – Leica GSI](https://totalopenstation.readthedocs.io/en/stable/input_formats/if_leica_gsi.html)
- Zkušenosti s D8 přes SPP: [B4X fórum](https://www.b4x.com/android/forum/threads/connect-leica-disto-via-bluetooth-spp.53104/),
  [dsisnero/disto](https://github.com/dsisnero/disto)
- Katastrální mapa: [ČÚZK – WMS KN](https://cuzk.gov.cz/Katastr-nemovitosti/Poskytovani-udaju-z-KN/Webove-mapove-sluzby-pro-katastralni-mapy-(WMS-KN).aspx)
