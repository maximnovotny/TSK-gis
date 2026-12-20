# Diktafon

Android diktafon s widgetem na plochu, přepisem řeči na text a nahráváním telefonních hovorů.

![Náhled](nahled.png)

## Co umí

- **Dlaždice v rychlém nastavení.** Stáhneš lištu shora a jedním klepnutím spustíš nebo zastavíš nahrávání, i při hovoru a na zamčené obrazovce. Dlaždice ukazuje běžící čas.
- **Automatický přepis hovorů.** Když vestavěná aplikace Telefon uloží nahrávku hovoru, Diktafon ji sám přepíše a pošle oznámení s textem.
- **Widget na plochu.** Jedno klepnutí spustí nebo zastaví nahrávání. Ukazuje stopky, tlačítko pauzy a poslední přepis. Na výšku 1 řádek je kompaktní, od 2 řádků ukazuje i text.
- **Přepis řeči.** Po zastavení se nahrávka sama přepíše. Používá systémové rozpoznávání řeči v telefonu (obvykle od Googlu) a pokud je stažený jazyk, přepisuje bez internetu. Text jde upravit, zkopírovat a sdílet.
- **Hovory (plná verze).** Při hovoru se objeví oznámení s tlačítkem *Nahrát hovor*. Widget i aplikace hovor poznají samy. Po skončení hovoru se nahrávání zastaví. Při nahrávání je na obrazovce malý ukazatel ● REC a klepnutím na něj nahrávání zastavíš.
- **Import.** Přepíše i cizí nahrávky: hlasovky z WhatsAppu, nahrávky hovorů z vestavěné aplikace Telefon, m4a, mp3, ogg/opus, amr, wav i zvuk z videa. Stačí *Sdílet → Přepsat v Diktafonu*, nebo tlačítko *Importovat*.
- **Soukromí.** Aplikace nemá oprávnění k internetu a nic nezálohuje. Nahrávky zůstávají v telefonu.

## Instalace

Jsou dvě verze. Obě mají stejný podpis i data, takže jde kdykoli přejít z jedné na druhou.

| | `Diktafon-1.5.apk` | `Diktafon-1.5-plna.apk` |
|---|---|---|
| Diktát, přepis, widget, dlaždice, import | ano | ano |
| Automatický přepis nahrávek z aplikace Telefon | ano | ano |
| Nahrávání hovoru mikrofonem (služba přístupnosti, ● REC) | ne | ano |
| Instalace ze souboru v telefonu | ano | **zablokuje Play Protect** |

### Základní verze (doporučená)

1. Stáhni `Diktafon-1.5.apk` do telefonu a otevři ho. Povol instalaci z tohoto zdroje.
2. Když se Play Protect zeptá, zvol *Instalovat i tak* (případně *Další podrobnosti → Instalovat i tak*).
3. Při prvním nahrávání povol mikrofon a oznámení.
4. Widget přidáš takto: podrž prst na volném místě plochy → *Widgety* → *Diktafon*.
5. Dlaždici přidáš tlačítkem *Přidat dlaždici* v aplikaci (Android 13+). Na starších verzích: stáhni lištu dvakrát → tužka (*Upravit*) → přetáhni *Diktafon* mezi dlaždice.

### Plná verze (jen přes počítač)

Google Play Protect blokuje instalaci ze souboru u aplikací se službou přístupnosti, které nejsou z Obchodu Play. Ukáže hlášku *„Aplikace byla za účelem ochrany zařízení zablokována“* a instalaci nejde povolit. Instalace z počítače přes `adb` tímto blokem neprochází:

1. V telefonu zapni *Možnosti pro vývojáře*: *Nastavení → Informace o telefonu → 7× klepni na Číslo sestavení*.
2. V *Možnostech pro vývojáře* zapni *Ladění přes USB*.
3. Do počítače nainstaluj [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools) a telefon připoj kabelem. Na telefonu potvrď *Povolit ladění USB*.
4. V příkazové řádce ve složce s APK spusť:
   ```
   adb install -r Diktafon-1.5-plna.apk
   ```
5. *Ladění přes USB* pak můžeš zase vypnout.

Potřebuje Android 8 nebo novější. **Přepis nahrávek potřebuje Android 13 nebo novější.** Nahrávat a sdílet jde i na starších verzích.

Novější verzi nainstaluješ přes starou a nahrávky zůstanou. Musí být podepsaná stejným klíčem.

## Nahrávání hovorů mikrofonem (plná verze)

V základní verzi nahraj hovor vestavěným nahráváním v aplikaci Telefon a zapni automatický přepis (níže). Když během diktování začne hovor, mikrofon si vezme telefon: nahrávání počká (*Čekám na mikrofon*, čas stojí) a po hovoru pokračuje do stejné nahrávky. Hovor samotný se nenahraje.

Od Androidu 10 telefon aplikacím během hovoru mikrofon obvykle ztlumí. Diktafon to obchází službou přístupnosti, stejně jako jiné nahrávače hovorů:

1. *Nastavení* v aplikaci → *Služba přístupnosti* → *Zapnout*.
   Na Androidu 13 a novějším je volba u aplikací nainstalovaných mimo Obchod Play šedá. V tom případě otevři *Informace o aplikaci → ⋮ → Povolit omezená nastavení* a službu zapni znovu.
2. Během hovoru zapni **hlasitý odposlech**, jinak se nahraje jen tvůj hlas.
3. Klepni na *Nahrát hovor* (v oznámení, ve widgetu nebo v aplikaci).

Nefunguje to na každém telefonu. Když nahrávka obsahuje jen ticho, aplikace to pozná a upozorní tě. Tehdy:
- v *Nastavení → Zdroj zvuku při hovoru* zkus jiný zdroj, nebo
- nahraj hovor vestavěným nahráváním v telefonu (Samsung, Xiaomi, Google Telefon…) a nahrávku pošli přes *Sdílet → Přepsat v Diktafonu*.

Služba přístupnosti nečte obsah obrazovky ani to, co píšeš. Slouží jen k povolení mikrofonu během hovoru, k rozpoznání začátku a konce hovoru a k ukazateli ● REC.

**Právně:** Nahrát hovor, kterého se účastníš, pro vlastní potřebu je v Česku obecně v pořádku. Zveřejnit nebo předat záznam dál bez souhlasu druhé strany v pořádku být nemusí. Nejjistější je druhou stranu upozornit.

## Dlaždice

- Klepnutí spustí nahrávání. Když zrovna běží hovor, nahrává se rovnou hovor. Druhé klepnutí nahrávání zastaví a spustí přepis.
- Při nahrávání dlaždice svítí a ukazuje čas, při přepisu ukazuje procenta.
- Podržení dlaždice otevře nastavení aplikace.
- Na zamčeném telefonu si Android nejdřív řekne o odemčení.
- Android povolí mikrofon jen aplikaci, která je na obrazovce. Proto se po klepnutí na zlomek vteřiny otevře neviditelné okno a hned zavře. Lišta se při tom zasune.

## Automatický přepis nahrávek hovorů

Hodí se, když telefon umí nahrávat hovory sám (Samsung, Xiaomi, OnePlus, Oppo, Realme, Honor…). Takové nahrávky jsou kvalitnější než nahrávání přes službu přístupnosti, protože obsahují obě strany bez hlasitého odposlechu.

Zapnutí:
1. V aplikaci Telefon zapni automatické nahrávání hovorů (u Samsungu: *Telefon → ⋮ → Nastavení → Nahrávat hovory*).
2. V Diktafonu: *Nastavení → Nahrávky hovorů z aplikace Telefon → Automaticky přepisovat*. Povol přístup k *Hudbě a zvuku*.
3. Doporučeno: *Přepis bez klepnutí → Povolit*. Vypne pro Diktafon úsporu baterie. Bez toho může Android chtít, abys přepis spustil klepnutím na oznámení *Nová nahrávka hovoru → Přepsat*.

Jak to funguje:
- Diktafon hlídá nové zvukové soubory ve složkách, které mají v názvu *call*, *hovor*, *Anruf*, *appel* a podobně (například `Recordings/Call`). V nastavení vidíš, které složky našel a kolik je v nich nahrávek.
- Přepisují se jen nahrávky pořízené po zapnutí. Starší nahrávku přepíšeš tlačítkem *Přepsat poslední hovor*, nebo přes *Sdílet → Přepsat v Diktafonu*.
- Zvuk se nekopíruje. Diktafon přehrává a sdílí původní soubor aplikace Telefon. Když nahrávku v Diktafonu smažeš, zmizí jen ze seznamu a znovu se nepřidá. Originál v telefonu zůstane.
- Název se vezme z názvu souboru, takže obvykle obsahuje jméno nebo číslo volajícího.

Omezení:
- Potřebuje Android 13 nebo novější.
- **Telefon od Googlu** (Pixel, Motorola, Nothing a další) ukládá nahrávky hovorů jen pro sebe. Jiné aplikace je nevidí, takže automatický přepis s ním nefunguje. Nahrávku jde přepsat jen ručně, pokud ji aplikace dovolí sdílet.
- Na některých telefonech je potřeba povolit spouštění na pozadí (Xiaomi: *Automatické spouštění*, Huawei/Honor: *Spouštění aplikací*).

## Přepis: jak to funguje

- Aplikace pošle nahrávku systémové službě rozpoznávání řeči. Nejdřív zkusí přepis v telefonu (offline), pak výchozí službu, a pokud služba neumí delší soubor najednou, přepisuje ho po částech.
- Jazyk pro přepis bez internetu stáhneš v *Nastavení → Přepisovat v telefonu → Stáhnout*. Dokud stažený není, může služba poslat zvuk na servery Googlu.
- Na Pixelu umí přepis v zařízení jen pár jazyků (češtinu ne). Tlačítko *Stáhnout* pak stáhne češtinu do služby *Rozpoznávání řeči od Googlu* a přepis ji zkusí v režimu offline. Bez staženého jazyka tahle služba přepis souboru nezvládne a spadne (kód 11).
- Když výchozí služba přepis souboru neumí (na některých telefonech *Rozpoznávání řeči od Googlu* spadne s kódem 11), zkusí Diktafon další nainstalované služby, nejdřív aplikaci Google.
- Když přepis selže, detail nahrávky ukáže důvod, kód chyby a co všechno se zkoušelo. Přepis jde spustit znovu. Dole v *Nastavení → Diagnostika* je model telefonu, verze Androidu a použitá služba. To se hodí při hlášení chyby.

Nahrávky se ukládají jako WAV 16 kHz mono: minuta zabere asi 1,9 MB, hodina asi 115 MB.

## Sestavení

```
ANDROID_HOME=/cesta/k/android-sdk ./gradlew assembleStandardRelease assembleFullRelease
```

Verze `standard` nemá službu přístupnosti ani oprávnění ke stavu telefonu. Verze `full` je přidává ze `src/full/AndroidManifest.xml`. Kód je společný, rozdíl se pozná podle `BuildConfig.CALL_A11Y`.

Podpis bere klíč ze souboru `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Soubor ani klíč nejsou v repozitáři. Bez nich se release podepíše ladicím klíčem.

Rozhraní je ve WebView (`app/src/main/assets`) a jde vyzkoušet i v prohlížeči: otevři `index.html`. Bez Androidu se použije napodobený most a ukázková data. Parametry `?rec`, `?callrec&muted`, `?busy`, `?detail=a1`, `?detail=c1`, `?settings`, `?settings&ci`, `?empty`, `?sdk=31`, `?lite` (základní verze) přepínají stavy.

## Struktura

| Soubor | Co dělá |
|---|---|
| `DictaService` | služba v popředí: nahrávání (AudioRecord → WAV), fronta přepisů, import, oznámení |
| `Transcriber` | přepis souboru přes `SpeechRecognizer` s `EXTRA_AUDIO_SOURCE` (Android 13+) |
| `AudioDecoder` | převod importovaných souborů (MediaCodec) na WAV 16 kHz |
| `CallService` | služba přístupnosti: mikrofon při hovoru, začátek a konec hovoru, ukazatel ● REC |
| `DictaWidget` | widget na plochu |
| `RecTile` + `QuickActivity` | dlaždice v rychlém nastavení a okno, přes které se spustí mikrofon |
| `CallImport` + `CallScanJob` | hledání nových nahrávek hovorů v MediaStore a jejich přepis |
| `BootReceiver` | po restartu nebo aktualizaci znovu zapne hlídání nahrávek |
| `ShareProvider` | sdílení nahrávek jiným aplikacím jen pro čtení |
| `MainActivity` + `assets/` | rozhraní aplikace |
