# Sklony – měření příčných sklonů pro frézování

Aplikace pro Android. Stavbyvedoucí jde po vozovce s latí, na které je Bluetooth
sklonoměr, a body zapisuje do telefonu místo sprejování na asfalt. Ke každému bodu
se uloží:

- sklon,
- poloha z GPS,
- staničení,
- čas,
- poznámka.

Data se potom pošlou do počítače, kde je stavbyvedoucí zkontroluje a připraví z nich
podklad pro frézu.

```
lať + Bluetooth sklonoměr ──► telefon (sklon + GPS + staničení) ──► počítač ──► fréza
```

APK se sestavuje příkazem `assembleRelease` (viz *Sestavení*). Instalace na telefon:
zkopírovat soubor do telefonu, otevřít ho a povolit instalaci z neznámých zdrojů.
Android 7 a novější.

## Rychlý start

1. **Nový úsek**: zadáte název, komunikaci a staničení začátku (např. `12,350`).
2. Zdroj sklonu nastavíte v **Nastavení**:
   - **Demo**: simulace na vyzkoušení bez hardwaru.
   - **Senzor v telefonu**: telefon položený displejem nahoru na lati, horní hranou
     (reproduktorem) k pravému okraji vozovky. Pro první zkoušky to stačí.
   - **Bluetooth LE / klasický**: sklonoměr na lati (viz níže).
3. Před měřením udělejte **kalibraci** (⋮ → Kalibrace lati).
4. Položte lať a počkejte, až ručka na stupnici a semafor pod číslem zezelenají
   (**✓ USTÁLENO – ULOŽ BOD**, telefon krátce pípne). Pak uložíte bod jedním z těchto
   způsobů:
   - tlačítkem **ULOŽIT BOD**,
   - tlačítkem hlasitosti,
   - levnou Bluetooth spouští na selfie připevněnou na lať,
   - tlačítkem na lati (sklonoměr pošle `BTN`).
5. **AUTO** (tlačítko vlevo dole): bod se zapíše sám, když lať položíte, hodnota se ustálí a jste
   nejméně 10 m (nastavitelné) od posledního bodu.
6. **Body, graf a odeslání**: profil sklonu, úpravy bodů a odeslání do počítače.

## Displej do terénu

- **Vzhled přístroje**: nahoře grafitový pruh (úsek, kontrolky sklonoměru a GPS),
  uprostřed bílá plocha s mapou a stupnicí, dole grafitový pult s ovládáním.
  Čísla úzkým tučným písmem, popisky velkými písmeny.
- **Stupnice sklonu**: oblouk −6 … +6 % (u větších sklonů se sám rozšíří na ±10
  a ±20 %). Od nuly se vybarví k aktuální hodnotě: červeně klesá vpravo, modře
  klesá vlevo, stejně jako body na mapě a štítky v seznamu bodů. Ručka je zelená,
  když je lať ustálená, žlutá, když se hýbe.
- **Slunce** (výchozí): bílé pozadí, čistě černý text, signální oranžová tlačítka
  s černým písmem. Na poledním slunci je světlý displej čitelnější než tmavý,
  ten se leskne jako zrcadlo.
- **Noc**: pravá černá a tlumená červená, mapa ztlumená. Neoslňuje a nekazí oči
  přivyklé tmě, třeba při nočních uzavírkách.
- **CRT**: světle zelená na tmavě zelené, jako starý monitor.
  - Písmo a stupnice jemně září, velké číslo sklonu víc.
  - Přes obrazovku jsou jemné vodorovné řádky a rohy jsou ztmavené.
  - Hlavní tlačítko je inverzní: tmavé písmo na svítící zelené.
  - Semafor zůstává zelená / jantarová / červená. Sklony jsou jednou barvou jako v noci
    (směr ukazuje šipka a text KLESÁ VLEVO / VPRAVO).
  - Mapa je zelená a jednobarevná. Letecký snímek je ztmavený, OSM je obrácená
    (tmavý podklad, svítící ulice). Body na mapě si nechávají modrou a červenou.
- Přepínání ikonou v záhlaví měření:
  - klepnutí přepne mezi Sluncem a naposledy zvoleným tmavým motivem (Noc, nebo CRT);
  - podržení nabídne všechny tři motivy;
  - v nastavení (*Režim displeje*) jde zvolit i „podle telefonu“. Když má telefon
    tmavý režim, použije se naposledy zvolená Noc, nebo CRT.
- **Semafory** místo vět, s ikonou (✓, přesýpací hodiny, vykřičník), takže se dají
  rozlišit i bez rozeznávání barev: zelená = v pořádku (lať ustálená, sklonoměr posílá data,
  GPS do 5 m), žlutá = pozor/čekej (lať se hýbe, GPS 5–15 m, připojuje se),
  červená = stop (bez dat ze sklonoměru, bez GPS nebo horší než 15 m). Přesnost
  pod metr (RTK přijímač) se ukazuje v centimetrech.
- **Do rukavic**: hlavní tlačítko ULOŽIT BOD je 88 dp vysoké, ostatní ovládání
  nejméně 56–64 dp. Všechno, co se mačká, je v dolní třetině obrazovky, nahoře se
  jen čte. Mezi Uložit a ostatním ovládáním je mezera, smazání bodu se navíc
  potvrzuje.
- **Číslo sklonu se nehýbe**: číslice mají stejnou šířku a hodnota je zarovnaná
  vpravo, takže desetinná čárka stojí pořád na stejném místě, i se znaménkem minus.
- **Bez koukání na displej**: krátké pípnutí, když se lať ustálí; pípnutí a
  vibrace po uložení; dlouhý tón a vibrace, když sklonoměr přestane posílat data.
  Volitelně telefon řekne uložený sklon nahlas („Bod 15. 2,11 procenta, klesá
  vpravo“; potřebuje českou syntézu řeči v telefonu).

- **Seznam úseků**: karty s počtem bodů, délkou, průměrným sklonem a malým průběhem
  sklonu. **Body úseku**: profil s barevnou plochou nad a pod nulou, dlaždice
  s počtem, délkou, minimem, maximem a průměrem, sklon každého bodu v barevném štítku.

## Mapa při měření

- Na obrazovce měření je mapa s vaší polohou (modrá tečka, kruh přesnosti GPS a
  kužel ve směru chůze) a se změřenými body úseku.
- Body jsou obarvené podle sklonu (modrá = klesá vlevo, šedá = vodorovně,
  červená = klesá vpravo) a u každého je hodnota v %. Popisky, které by se
  překrývaly, se při oddálení schovají. Klepnutím na bod uvidíte číslo bodu,
  staničení a poznámku. Poslední bod je větší.
- Mapa sleduje vaši polohu. Když s ní posunete prstem, sledování se vypne a
  tlačítko ◎ ho vrátí. Tlačítko s vrstvami přepíná letecký snímek a mapu OSM.
- **Jen to nejdůležitější**: po 10 s bez dotyku (nastavitelné: nikdy, 5, 10,
  20 s) se schová záhlaví, stavové štítky, staničení, poznámka i poslední bod.
  Zůstane mapa, sklon se semaforem a tlačítko **ULOŽIT BOD**, na mapě navíc
  semafor GPS. Vrátí se tlačítkem se čtyřmi rohy na mapě nebo tlačítkem Zpět. Při psaní poznámky nebo v otevřeném dialogu se nic
  neschová. Zápis hlasitostí, spouští a Auto funguje dál.
- Podklad mapy se stahuje z internetu, řádově pár MB na kilometr. Bez signálu
  zůstane pozadí šedé, poloha a body se kreslí dál. Knihovna mapy (Leaflet) je
  přibalená v aplikaci. Mapu jde v nastavení úplně vypnout.

## Znaménko a kalibrace

- **Kladný sklon = vozovka klesá vpravo** ve směru staničení, záporný = klesá vlevo.
  Displej ukazuje směr šipkou. Jeden konec lati označte „P“ a pokládejte ho vždy
  vpravo. Když aplikace ukazuje opačný směr, zapněte v nastavení *Obrátit znaménko*.
- **Kalibrace obrácením**: sklonoměr nikdy není na lati přimontovaný úplně přesně.
  1. Lať položte na pevné místo a označte si konce.
  2. Změřte polohu A.
  3. Lať otočte o 180° na stejné značky.
  4. Změřte polohu B.

  Aplikace spočítá chybu uchycení `(A + B) / 2` a od té doby ji odečítá. Každý
  sklonoměr má svou korekci. Kalibraci zopakujte po každém přimontování a občas
  pro kontrolu.

## Cílový sklon a tolerance

Projektovaný příčný sklon úseku, např. 2,5 % klesá vpravo, s tolerancí ±0,5 %
(výchozí). Zadává se při založení úseku, klepnutím na *Cíl* na pultu měření, v nabídce
⋮ nebo na pruhu s cílem v seznamu bodů. Sklon se píše kladně a směr spádu se vybere.

- **Stupnice**: zelené pásmo = cíl ± tolerance, příčná čárka = cíl.
- **Odchylka** = naměřený sklon − cíl. Kladná znamená, že vozovka klesá vpravo víc
  (nebo vlevo méně), než má. Štítek *ODCHYLKA* je zelený v toleranci, červený mimo ni.
  Porovnává se na setiny procenta, tak jak se zobrazuje: odchylka 0,50 při toleranci
  ±0,5 je ještě v pořádku.
- **Uložení bodu mimo toleranci**: dvojité pípnutí, delší vibrace, hlášení
  *ULOŽENO · BOD n · MIMO TOLERANCI* a hlas řekne odchylku.
- Každý bod si cíl pamatuje. Změna cíle v půlce úseku (oblouk, přechodnice) platí
  jen pro další body. Pro dodatečné nastavení i u změřených bodů zaškrtněte *Použít
  i na už změřené body*. Je to předvolené, když zatím žádný bod cíl nemá.
- V seznamu bodů je u každého bodu odchylka (✓ / !). Profil ukazuje pás tolerance,
  body mimo toleranci mají červený kroužek. Na mapě mají červený kruh a popisek.
  Karta úseku hlásí *Vše v toleranci* nebo *n mimo toleranci*.
- *Bez cíle* cíl úseku zruší. Změřené body si svůj cíl nechají, pokud není zaškrtnuté
  *Použít i na už změřené body*.

## Staničení

- **Podle GPS**: k předchozímu bodu se přičte vzdálenost mezi body. Bez GPS se
  přičte pevný krok.
- **Pevný krok**: např. každých 10 m.
- U staničníku klepněte na *Staničení bodu* a zadejte skutečnou hodnotu. Další body
  na ni navážou. Staničení lze opravit i dodatečně u bodu, s posunem následujících
  bodů.
- *Jdu proti staničení*: staničení během měření klesá.

GPS v telefonu má přesnost asi 3–5 m. Přesnější poloha je možná s externím GNSS/RTK
přijímačem: připojí se přes aplikaci, která ho v Androidu nastaví jako zdroj
(simulované) polohy, a tato aplikace ho pak použije sama.

## Export do počítače

V úseku stiskněte **Odeslat**. Soubory pošlete e-mailem, přes Disk, Teams
a podobně, nebo je uložte do telefonu (složka `Download/Sklony`, dostupná
kabelem z počítače).

| Soubor | K čemu |
| --- | --- |
| CSV (Excel) | všechny údaje; středník a desetinná čárka pro český Excel (lze přepnout); na konci sloupce Cíl, Tolerance, Odchylka, V toleranci (ano/ne) |
| HTML protokol | souhrn, mapa s body (letecký snímek / OSM), profil sklonu s pásem tolerance, tabulka (body mimo toleranci zvýrazněné); otevře se v prohlížeči, bez internetu se místo mapy ukáže náčrt trasy |
| Tabulka pro frézu | jen `staničení [m]; sklon [%]`, seřazeno podle staničení; s cílem navíc `cíl [%]; odchylka [%]` |
| GeoJSON | GIS (QGIS a další); vlastnosti `cil_pct`, `tolerance_pct`, `odchylka_pct`, `v_toleranci` |
| KML | Google Earth |
| GPX | navigace, GPS přístroje |

Protokol s mapou jde zobrazit i přímo v telefonu (tlačítko **Mapa**).

> Formát pro konkrétní řízení frézy (Wirtgen, MOBA, Leica, Trimble…) zatím není
> doplněný. Až bude jasné, co fréza načítá, přidá se jako další export.

## Sklonoměr na lati

Aplikace umí čtyři druhy sklonoměrů:

1. **WitMotion přes Bluetooth LE** (např. WT901BLECL). Funguje bez úprav: aplikace
   pozná službu `FFE5` a čte úhly Roll/Pitch. V nastavení zvolte, který úhel je
   podél lati; oba se ukazují pod hodnotou na obrazovce měření.
2. **Vlastní lať s ESP32 nebo jiným BLE čipem**. Používá službu Nordic UART
   (`6E400001-B5A3-F393-E0A9-E50E24DCCA9E`, notifikace na
   `6E400003-B5A3-F393-E0A9-E50E24DCCA9E`) a posílá text (viz *Protokol*).
3. **Modul HM-10 / HC-08 / JDY** (BLE, služba `FFE0`, charakteristika `FFE1`),
   posílá text.
4. **Klasický Bluetooth SPP** (HC-05/HC-06, sériový WitMotion). Zařízení je potřeba
   předem spárovat v nastavení Bluetooth telefonu.

Pro frézování je potřeba přesnost řádově **0,1 %** (≈ 0,06°). Levné sklonoměry
s MEMS akcelerometrem (MPU-6050 apod.) toho většinou nedosáhnou. Lepší je
inklinometr typu Murata **SCL3300** nebo hotový přesný sklonoměr. Kalibrace
obrácením odstraní chybu uchycení, ne šum a teplotní drift senzoru.

### Protokol (text, jeden údaj na řádek, ukončený `\n`)

| Řádek | Význam |
| --- | --- |
| `S:2.45` | sklon v % (lze i `SLOPE=`, `SKLON:`, `2,45 %`) |
| `D:1.403` | úhel ve stupních (lze i `DEG:`, `ANGLE:`, `1.403°`) |
| `2.45` | číslo bez jednotky: % (v nastavení lze přepnout na °) |
| `BTN` | stisk tlačítka na lati: zapíše bod |

- Neznámé údaje na řádku se přeskočí, např. `T:23.5 BAT:88 D:1.403`.
- Doporučená frekvence je 5–20 hodnot za sekundu.
- Bod je průměr hodnot za 1,5 s (nastavitelné).
- Řádek bez `\n` se zpracuje, když 150 ms nic dalšího nepřijde.

### Vzor firmwaru pro ESP32 (Arduino)

Jen kostra pro komunikaci. Čtení konkrétního senzoru doplňte do `readAngleDeg()`.
Kód nebyl přeložen ani vyzkoušen na hardwaru.

```cpp
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLE2902.h>

#define NUS_SERVICE "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define NUS_RX      "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
#define NUS_TX      "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"
#define BUTTON_PIN  0

static BLECharacteristic *tx;
static bool connected = false;

class Callbacks : public BLEServerCallbacks {
  void onConnect(BLEServer *s) override { connected = true; }
  void onDisconnect(BLEServer *s) override { connected = false; s->getAdvertising()->start(); }
};

float readAngleDeg() {
  // Úhel podél lati ve stupních z inklinometru (např. SCL3300 přes SPI).
  return 0.0f;
}

static void send(const char *line) {
  tx->setValue((uint8_t *)line, strlen(line));
  tx->notify();
}

void setup() {
  pinMode(BUTTON_PIN, INPUT_PULLUP);
  BLEDevice::init("Lat-Sklon");
  BLEServer *server = BLEDevice::createServer();
  server->setCallbacks(new Callbacks());
  BLEService *svc = server->createService(NUS_SERVICE);
  tx = svc->createCharacteristic(NUS_TX, BLECharacteristic::PROPERTY_NOTIFY);
  tx->addDescriptor(new BLE2902());
  svc->createCharacteristic(NUS_RX, BLECharacteristic::PROPERTY_WRITE);
  svc->start();
  server->getAdvertising()->addServiceUUID(NUS_SERVICE);
  server->getAdvertising()->start();
}

void loop() {
  static int lastButton = HIGH;
  if (connected) {
    char line[24];
    snprintf(line, sizeof line, "D:%.3f\n", readAngleDeg());
    send(line);
    int b = digitalRead(BUTTON_PIN);
    if (b == LOW && lastButton == HIGH) send("BTN\n");
    lastButton = b;
  }
  delay(100); // 10 hodnot za sekundu
}
```

## Data a soukromí

- Úseky a body jsou v databázi v telefonu (SQLite) a nezálohují se do cloudu.
  Po odinstalování aplikace zmizí, proto úseky odesílejte průběžně.
- Aplikace sama nic nikam neposílá. Internet potřebuje jen podklad mapy (dlaždice
  od Esri nebo OpenStreetMap). Servery map přitom vidí, kterou oblast si stahujete.

## Sestavení

Čistá Java, Android SDK 36, minimum Android 7 (API 24). Jediná přibalená knihovna
je Leaflet 1.9.4 pro mapy (`app/src/main/assets/leaflet`, licence BSD-2).

```bash
./gradlew assembleRelease          # APK v app/build/outputs/apk/release/
./gradlew testReleaseUnitTest      # testy (JUnit + Robolectric)
```

Podpisový klíč se čte z `keystore.properties` (není v gitu). Bez něj se release
podepíše ladicím klíčem.

Testy pokrývají:

- dekodéry protokolů (text i WitMotion),
- kalibraci, staničení a exporty,
- obrazovky v Robolectricu: měření s demo latí, automatický zápis, úpravy bodů,
  odeslání souborů, mapa (data bodů, poloha), schovávání ovládání, režimy
  Slunce/Noc/CRT a hlasové hlášení,
- Bluetooth LE přes simulovaný GATT.

Na skutečném telefonu se sklonoměrem aplikace zatím nebyla vyzkoušená.
