# Diktafon

Android diktafon s widgetem na plochu, přepisem řeči na text a nahráváním telefonních hovorů.

![Náhled](nahled.png)

## Co umí

- **Widget na plochu.** Jedno klepnutí spustí nebo zastaví nahrávání. Ukazuje stopky, tlačítko pauzy a poslední přepis. Na výšku 1 řádek je kompaktní, od 2 řádků ukazuje i text.
- **Přepis řeči.** Po zastavení se nahrávka sama přepíše. Používá systémové rozpoznávání řeči v telefonu (obvykle od Googlu) a pokud je stažený jazyk, přepisuje bez internetu. Text jde upravit, zkopírovat a sdílet.
- **Hovory.** Při hovoru se objeví oznámení s tlačítkem *Nahrát hovor*. Widget i aplikace hovor poznají samy. Po skončení hovoru se nahrávání zastaví. Při nahrávání je na obrazovce malý ukazatel ● REC a klepnutím na něj nahrávání zastavíš.
- **Import.** Přepíše i cizí nahrávky: hlasovky z WhatsAppu, nahrávky hovorů z vestavěné aplikace Telefon, m4a, mp3, ogg/opus, amr, wav i zvuk z videa. Stačí *Sdílet → Přepsat v Diktafonu*, nebo tlačítko *Importovat*.
- **Soukromí.** Aplikace nemá oprávnění k internetu a nic nezálohuje. Nahrávky zůstávají v telefonu.

## Instalace

1. Stáhni `Diktafon-1.0.apk` do telefonu a otevři ho. Povol instalaci z tohoto zdroje.
2. Při prvním nahrávání povol mikrofon a oznámení.
3. Widget přidáš takto: podrž prst na volném místě plochy → *Widgety* → *Diktafon*.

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

Rozhraní je ve WebView (`app/src/main/assets`) a jde vyzkoušet i v prohlížeči: otevři `index.html`. Bez Androidu se použije napodobený most a ukázková data. Parametry `?rec`, `?callrec&muted`, `?busy`, `?detail=a1`, `?settings`, `?empty` přepínají stavy.

## Struktura

| Soubor | Co dělá |
|---|---|
| `DictaService` | služba v popředí: nahrávání (AudioRecord → WAV), fronta přepisů, import, oznámení |
| `Transcriber` | přepis souboru přes `SpeechRecognizer` s `EXTRA_AUDIO_SOURCE` (Android 13+) |
| `AudioDecoder` | převod importovaných souborů (MediaCodec) na WAV 16 kHz |
| `CallService` | služba přístupnosti: mikrofon při hovoru, začátek a konec hovoru, ukazatel ● REC |
| `DictaWidget` | widget na plochu |
| `ShareProvider` | sdílení nahrávek jiným aplikacím jen pro čtení |
| `MainActivity` + `assets/` | rozhraní aplikace |
