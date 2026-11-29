# GeoFoto RTK

Android aplikace pro **fotogrammetrický záznam (ARTrack režim)** s **RTK přesností**:
spustíte záznam, projdete trajektorii a telefon průběžně ukládá fotky (2–4 za
sekundu) s přesnou polohou ze **SparkFun GPS-RTK2 (u-blox ZED-F9P)** přes USB-C a
orientací z **interních senzorů**. Výstup je přímo **georeferencovaná trajektorie
fotek pro RealityScan / RealityCapture**. Určeno i pro negeodety – přesnost je
vysvětlená barvou a jednoduchým textem.

> Hotové, podepsané APK: **`GeoFoto-RTK-1.1.apk`** (nainstalujte do telefonu).

Appka se otevře **rovnou do ARTrack kamery**. Vpravo nahoře jsou ikony **Mapa** a
**Nastavení ⚙**; klepnutím na složku otevřete **Záznamy** (export).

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
- **ARTrack záznam:** velké červené tlačítko → průběžně ukládá 1080p snímky v
  intervalu **0,25 / 0,5 / 1 / 2 s** (nebo vyp). Každý snímek má přesnou RTK polohu
  v **EXIF** (GPS lat/lon/výška + přesnost + směr) a zapisuje se do **flight-logu
  pro RealityScan**. Přepínač **Video** navíc nahraje 1080p MP4, **Autofocus** řídí
  ostření (pro fotogrammetrii vypnuto = pevné ostření). Přijímač běží na **5 Hz**,
  aby poloha stíhala rychlost focení; orientace (yaw/pitch/roll) z **interních
  senzorů** se ukládá ke každému snímku.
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

## Jak natočit trajektorii (ARTrack)

1. Připojte SparkFun ZED-F9P k telefonu **USB-C kabelem**. Appka ho pozná a přihlásí
   se k RTK; vlevo nahoře uvidíte přesnost (zelená = centimetry).
2. Dole zvolte **interval fotek** (např. 0,5 s = 2 snímky/s) a případně **Video**.
3. Počkejte na **zelenou přesnost** a zmáčkněte **červené tlačítko**. Projděte/projeďte
   trajektorii – appka ukládá snímky a hustou dráhu. Počet snímků vidíte dole.
4. Znovu zmáčkněte tlačítko pro **konec záznamu**. Trajektorii si prohlédnete v **Mapě**.

## Export pro RealityScan / RealityCapture

Každý záznam je složka (`…/projects/<datum_čas>/`). V **Záznamy → ⋯ → Exportovat**
nebo přímo ze složky dostanete:

- **`realityscan.csv`** – *flight log* se sloupci
  `name;latitude;longitude;altitude;yaw;pitch;roll;horizontal_accuracy;vertical_accuracy`,
  kde `name` = **název souboru fotky**. V RealityCapture/RealityScan ho naimportujete jako
  georeferenci snímků (přiřazení podle jména obrázku). Výška je elipsoidická (WGS84),
  orientace z IMU.
- **`trajectory.csv`** – hustý záznam celé dráhy (čas, lat, lon, výška, typ fixu).
- **`IMG_*.jpg`** – snímky, každý s **EXIF GPS** (poloha, výška, směr), takže je většina
  fotogrammetrie umí georeferencovat i přímo. (+ `video.mp4`, pokud bylo Video zapnuté.)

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
  core/      Rtk (jádro, vysokofrekv. feed poloh), GnssState/PositionSample, FixType, AccuracyFormat, Prefs
  usb/       CdcAcmSerial (CDC-ACM ovladač), UsbGnss (detekce + čtení/zápis)
  gnss/      NmeaParser (GGA/GST/RMC), GnssFix, UbxConfig (zapne věty na USB + 5 Hz)
  ntrip/     NtripClient (stream korekcí + GGA), NtripSourcetable (mountpointy)
  map/       TileMapView (vlastní slippy-map, OSM/Esri, bez API klíče, trajektorie)
  capture/   OrientationTracker (IMU), TrajectoryRecorder (trajectory.csv + flight log)
  photo/     PhotoTagger (EXIF GPS + směr)
  data/      Project, ProjectStore, MeasuredPoint
  ui/        ArtrackCaptureActivity (úvodní ARTrack kamera), MapActivity/MapFragment,
             SettingsActivity/SettingsFragment, RecordingsActivity/ProjectsFragment
```
