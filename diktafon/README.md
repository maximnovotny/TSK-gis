# Diktafon

Android diktafon s widgetem na plochu, přepisem řeči na text a nahráváním telefonních hovorů.

![Náhled](nahled.png)

## Co umí

- **Dlaždice v rychlém nastavení.** Stáhneš lištu shora a jedním klepnutím spustíš nebo zastavíš nahrávání, i při hovoru a na zamčené obrazovce. Dlaždice ukazuje běžící čas.
- **Automatický přepis hovorů.** Když vestavěná aplikace Telefon uloží nahrávku hovoru, Diktafon ji sám přepíše a pošle oznámení s textem.
- **Widget na plochu.** Jedno klepnutí spustí nebo zastaví nahrávání. Ukazuje stopky, tlačítko pauzy a poslední přepis. Na výšku 1 řádek je kompaktní, od 2 řádků ukazuje i text.
- **Přepis řeči.** Po zastavení se nahrávka sama přepíše. Používá systémové rozpoznávání řeči v telefonu (obvykle od Googlu) a pokud je stažený jazyk, přepisuje bez internetu. Text jde upravit, zkopírovat a sdílet.
- **Hovory.** Při hovoru se objeví oznámení s tlačítkem *Nahrát hovor*. Widget i aplikace hovor poznají samy. Po skončení hovoru se nahrávání zastaví. Při nahrávání je na obrazovce malý ukazatel ● REC a klepnutím na něj nahrávání zastavíš.
- **Import.** Přepíše i cizí nahrávky: hlasovky z WhatsAppu, nahrávky hovorů z vestavěné aplikace Telefon, m4a, mp3, ogg/opus, amr, wav i zvuk z videa. Stačí *Sdílet → Přepsat v Diktafonu*, nebo tlačítko *Importovat*.
- **Soukromí.** Aplikace nemá oprávnění k internetu a nic nezálohuje. Nahrávky zůstávají v telefonu.

## Instalace

1. Stáhni `Diktafon-1.1.apk` do telefonu a otevři ho. Povol instalaci z tohoto zdroje.
2. Při prvním nahrávání povol mikrofon a oznámení.
3. Widget přidáš takto: podrž prst na volném místě plochy → *Widgety* → *Diktafon*.
4. Dlaždici přidáš tlačítkem *Přidat dlaždici* v aplikaci (Android 13+). Na starších verzích: stáhni lištu dvakrát → tužka (*Upravit*) → přetáhni *Diktafon* mezi dlaždice.

Novější verzi nainstaluješ přes starou, nahrávky zůstanou. Musí být podepsaná stejným klíčem.

Potřebuje Android 8 nebo novější. **Přepis nahrávek potřebuje Android 13 nebo novější.** Nahrávat a sdílet jde i na starších verzích.

## Nahrávání hovorů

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
- Když přepis selže, detail nahrávky ukáže důvod a kód chyby a jde zkusit znovu. Dole v *Nastavení → Diagnostika* je model telefonu, verze Androidu a použitá služba. To se hodí při hlášení chyby.

Nahrávky se ukládají jako WAV 16 kHz mono: minuta zabere asi 1,9 MB, hodina asi 115 MB.

## Sestavení

```
ANDROID_HOME=/cesta/k/android-sdk ./gradlew assembleRelease
```

Podpis bere klíč ze souboru `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Soubor ani klíč nejsou v repozitáři. Bez nich se release podepíše ladicím klíčem.

Rozhraní je ve WebView (`app/src/main/assets`) a jde vyzkoušet i v prohlížeči: otevři `index.html`. Bez Androidu se použije napodobený most a ukázková data. Parametry `?rec`, `?callrec&muted`, `?busy`, `?detail=a1`, `?detail=c1`, `?settings`, `?settings&ci`, `?empty`, `?sdk=31` přepínají stavy.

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
