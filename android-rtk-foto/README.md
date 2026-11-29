# GeoFoto RTK

Android aplikace pro **měření přesných bodů a geotagování fotek** pomocí telefonu
a **SparkFun GPS-RTK2 (u-blox ZED-F9P)** připojeného přes USB-C. Slouží k
**georeferenci trajektorie fotek pro RealityScan / RealityCapture**. Určeno i pro
negeodety – přesnost je vysvětlená barvou a jednoduchým textem.

> Hotové, podepsané APK: **`GeoFoto-RTK-1.0.apk`** (nainstalujte do telefonu).

---

## Co to umí

- **Rozpozná SparkFun na USB-C** (u-blox ZED-F9P, nativní USB) a automaticky se spustí.
- **Připojí se k RTK službě pro ČR** (např. CZEPOS `czeposr.cuzk.cz:2101`) a streamuje
  korekce do přijímače. Posílá GGA zpět na caster, takže funguje i **VRS / iMAX**.
- **Heslo a jméno zadáte jen jednou** – aplikace si je pamatuje a při příštím připojení
  USB se přihlásí sama.
- **Načte seznam mountpointů** ze serveru (kliknutím), stejně jako referenční apka.
- **Ukazuje aktuální přesnost srozumitelně**:
  - 🟢 **Přesné** – centimetry (RTK fixed), vhodné k měření
  - 🟠 **Zpřesňuji…** – RTK float, chvíli počkejte
  - 🟡 **Zhruba** – desítky cm (DGPS)
  - 🔴 **Běžná GPS** – metry (bez korekcí)
  - 🟡 **Záložní GPS (telefon)** – když SparkFun není připojený
- **Fotí body** (jako referenční apka): každá fotka dostane přesné RTK souřadnice do
  **EXIF** (GPS lat/lon/výška + přesnost) a zapíše se do **flight-logu pro RealityScan**.
- **Mapový podklad zdarma bez API klíče**: OpenStreetMap + letecká Esri World Imagery,
  s posouváním a zoomem, modrou tečkou polohy a kružnicí přesnosti.
- **Projekty**, seznam bodů a **export** (`body.csv` + `realityscan.csv`).
- Jednoduché, světlé, Apple-like UI v češtině.

---

## Instalace

1. Zkopírujte `GeoFoto-RTK-1.0.apk` do telefonu.
2. Povolte instalaci z neznámých zdrojů a nainstalujte.
3. Při prvním spuštění povolte **Fotoaparát** a **Polohu**.

Telefon musí umět **USB-OTG (host režim)** – drtivá většina novějších Androidů ano.

---

## První nastavení RTK (jen jednou)

1. Otevřete **Nastavení**.
2. Adresa serveru je přednastavená na `czeposr.cuzk.cz`, port `2101` (lze změnit).
3. Zadejte **Uživatelské jméno** a **Heslo** k vaší RTK službě.
4. Klepněte na **Vysílací bod (mountpoint)** nebo **Načíst seznam ze serveru** – zobrazí se
   seznam. Doporučeno **VirtualRS3C-MSM** / **iMAX3C-MSM** (síťové řešení pro celou ČR).
5. **Uložit**. Hotovo – od teď se to pamatuje.

(Volitelně: *Výška antény nad bodem* v metrech – odečte se od výšky; *Mapa*: letecká / OSM.)

---

## Jak se měří

1. Připojte SparkFun ZED-F9P k telefonu **USB-C kabelem**. Appka ho pozná,
   přihlásí se k RTK a nahoře uvidíte stav **„SparkFun připojen“**.
2. Sledujte **pilulku přesnosti** dole. Počkejte, až bude **zelená „Přesné“** (centimetry).
3. Zamiřte telefon a klepněte na **kulaté tlačítko fotoaparátu**. Vyfotíte bod – uloží se
   foto + přesné souřadnice.
4. Pokračujte po trajektorii. Body vidíte na mapě i v záložce **Body**.

## Export pro RealityScan / RealityCapture

V záložce **Body → Exportovat** (nebo Projekty → ⋯ → Exportovat) dostanete:

- **`body.csv`** – všechny body (jméno, lat, lon, výška MSL i elipsoidická, přesnost, typ fixu).
- **`realityscan.csv`** – *flight log* se sloupci
  `name;latitude;longitude;altitude;horizontal_accuracy;vertical_accuracy`,
  kde `name` = **název souboru fotky**. V RealityCapture/RealityScan ho naimportujete jako
  georeferenci snímků (přiřazení podle jména obrázku). Výška je elipsoidická (WGS84).

Fotky samotné mají souřadnice i v **EXIF GPS**, takže je většina fotogrammetrie umí
georeferencovat i přímo.

---

## Zdroj dat / přesnost (pro negeodety)

Přijímač ZED-F9P počítá polohu sám; telefon mu jen dodává korekce z internetu a čte
výsledek. Číslo „±X cm/m“ je odhad vodorovné přesnosti z přijímače (NMEA GST). Zelené
**Přesné** znamená, že měříte na centimetry – teprve pak foťte důležité body.

---

## Hranice / co vědět

- Počítá se s **nativním USB u-blox** (VID `0x1546`) – přesně tak je zapojená deska
  *SparkFun GPS-RTK2*. Driver je obecný CDC-ACM, takže zvládne i podobné přijímače.
- **NTRIP běží po TCP** přímo z telefonu (mobilní data / Wi-Fi), ne přes žádnou bránu.
- Odečítá se jen svislá **výška antény**; vodorovný offset fázového centra se nemodeluje.
- Družicové dlaždice jsou **Esri World Imagery** (zdarma, v mapě je uvedena atribuce).

---

## Sestavení ze zdrojů

Vyžaduje JDK 17+ a Android SDK (platform 35, build-tools 35).

```bash
cd android-rtk-foto
echo "sdk.dir=/cesta/k/Android/sdk" > local.properties
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

- Jazyk: **Java**, UI klasické View/XML, **bez externích knihoven** mimo androidx/Material
  (USB CDC ovladač i mapa jsou napsané přímo zde – žádný osmdroid, žádný JitPack).
- Min. Android 8.0 (API 26), cíl API 35.

### Pozn. k buildu v omezené síti
Pokud je přístup na Maven Central nespolehlivý, stáhněte chybějící artefakty jednou do
`~/.m2` (např. `mvn dependency:get` nebo `curl` do `~/.m2/repository/...`) a v
`settings.gradle` je `mavenLocal()` už jako první repozitář.

---

## Struktura

```
app/src/main/java/cz/tskgis/rtkfoto/
  core/     Rtk (jádro), GnssState, FixType, AccuracyFormat, Prefs
  usb/      CdcAcmSerial (CDC-ACM ovladač), UsbGnss (detekce + čtení/zápis)
  gnss/     NmeaParser (GGA/GST/RMC), GnssFix, UbxConfig (zapnutí vět na USB)
  ntrip/    NtripClient (stream korekcí + GGA), NtripSourcetable (mountpointy)
  map/      TileMapView (vlastní slippy-map, OSM/Esri, bez API klíče)
  data/     MeasuredPoint, Project, ProjectStore (CSV + RealityScan export)
  photo/    PhotoTagger (EXIF GPS)
  ui/       MapFragment, PointsFragment, ProjectsFragment, SettingsFragment, CaptureActivity
```
