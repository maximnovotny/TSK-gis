# Soukromý prohlížeč (Android)

Malý internetový prohlížeč pro Android, který nic neukládá a blokuje reklamy.
APK má asi 650 kB, nepoužívá žádné knihovny třetích stran (jen systémový WebView).

## Co umí

**Nic se neukládá**
- Při ukončení (menu → *Ukončit a smazat vše*, nebo 2× Zpět na první stránce) se smaže
  historie, cache, cookies, localStorage/IndexedDB, uložená hesla k HTTP přihlášení i formuláře.
- Při každém spuštění se navíc smažou zbytky z disku. To pro případ, že aplikaci
  zavřel systém nebo jste ji odsunuli z přehledu aplikací.
- *Nová relace (smazat vše)* vymaže všechno bez zavření aplikace.
- Žádné cookies třetích stran, žádná poloha, kamera ani mikrofon pro weby.
- Náhled v přehledu aplikací se nezobrazuje (Android 13+). Žádná záloha do cloudu,
  WebView neposílá Googlu statistiky.

**Blokování reklam**
- Seznam asi 92 000 reklamních a sledovacích domén ([StevenBlack/hosts](https://github.com/StevenBlack/hosts)),
  včetně českých (Sklik/ssp.seznam.cz, Gemius, Adform, Toplist…).
- Blokují se i subdomény. Navíc se skryjí prázdné rámečky po reklamách.
- Štít v liště ukazuje počet zablokovaných požadavků. Klepnutím blokování vypnete nebo zapnete.
- Menu → *Aktualizovat seznam reklam* stáhne nejnovější seznam.

**Vyskakovací okna a přesměrování**
- Co udělá uživatel, projde: klepnutí na odkaz, zadání adresy, přesměrování serveru.
  Co udělá stránka sama, se zablokuje.
- Okna otevřená skriptem bez klepnutí a okna, která se otevřou po klepnutí kamkoli
  na stránku (typicky reklama „pod“ stránkou), se zablokují. Odkaz s „otevřít v novém okně“
  se normálně otevře v prohlížeči.
- Stránka nesmí sama přesměrovat na cizí web (časovačem, z reklamního rámečku). Přesměrování
  na reklamní síť se zablokuje i po klepnutí.
- Nahoře se objeví lišta „Zablokováno…“ s tlačítkem *Povolit* / *Otevřít*, kdyby šlo o něco
  potřebného. Povolené okno (třeba přihlášení přes Google) se otevře v překryvném okně,
  které se po přihlášení samo zavře.
- Stránka smí ukázat nejvýš 2 hlášení (alert). Další se zablokují. Dotaz „Opravdu chcete
  odejít?“ se přeskočí.
- Vypnout jde v menu → *Blokovat vyskakovací okna a přesměrování*.
- Odkazy do jiných aplikací se otevřou jen po klepnutí a s potvrzením.

**Rychlé načítání**
- Bez reklam a sledovacích skriptů se stahuje mnohem méně dat.
- Cache funguje během relace (zpět/vpřed je okamžité). Smaže se až při ukončení.
- Menu → *Načítat obrázky* vypne obrázky, což pomáhá na pomalém připojení.
- Žádné knihovny navíc, takže aplikace startuje rychle.

**Stahování videí**
- Jakmile na stránce pustíte video, vpravo dole se objeví zelené tlačítko se šipkou
  (v režimu celé obrazovky vpravo nahoře). Případně menu → *Stáhnout video*.
- Prohlížeč zachytává videa, která si stránka stahuje: soubory MP4/WebM i HLS streamy (.m3u8),
  a to i z vložených přehrávačů.
- U streamů nabídne kvalitu (např. 1080p / 720p) s délkou a odhadem velikosti.
- Streamy se stahují na pozadí (i po zavření prohlížeče) s průběhem a tlačítkem *Zrušit*
  v oznámení. Části se stáhnou 4 najednou a spojí se do jednoho MP4 bez překódování.
  Samostatná zvuková stopa se do videa přidá.
- Video se uloží do složky *Stažené*.
- **Nejde stáhnout:** video chráněné DRM nebo šifrováním (Netflix, HBO Max, Disney+, Voyo…),
  živé vysílání a weby, které video posílají po kouscích přes vlastní přehrávač (např. YouTube)
  nebo ve formátu DASH. Ochranu videí prohlížeč záměrně neobchází. Stahujte jen videa,
  ke kterým na to máte právo.

**Další**
- Vyhledávač: Google (výchozí), DuckDuckGo, Seznam, Startpage. Změníte v menu → Vyhledávač.
- Lze nastavit jako výchozí prohlížeč.
- Stahování souborů, nahrávání souborů do formulářů, video na celou obrazovku.
- Dlouhé podržení odkazu nebo obrázku: otevřít, kopírovat, sdílet, stáhnout.
- Světlý i tmavý vzhled podle systému.

Ukládá se jen nastavení (blokování zap/vyp, obrázky, vyhledávač) a případně stažený
aktualizovaný seznam reklam. Nic z toho neobsahuje, co jste prohlíželi.

## Instalace

1. Zkopírujte `SoukromyProhlizec.apk` do telefonu.
2. Otevřete ho a povolte *Instalace z neznámých zdrojů* (Android se zeptá sám).
3. Výchozí prohlížeč: Nastavení → Aplikace → Výchozí aplikace → Prohlížeč.

Podporuje Android 7.0 a novější.

## Sestavení

Je potřeba JDK 17+ a Android SDK (platforma 36).

```
./gradlew assembleRelease
```

Výsledek je v `app/build/outputs/apk/release/app-release.apk`. Bez souboru `keystore.properties`
se release podepíše ladicím klíčem. Vlastní klíč nastavíte přes `keystore.properties`:

```
storeFile=/cesta/k/release.keystore
storePassword=...
keyAlias=...
keyPassword=...
```

Novou verzi lze nainstalovat přes starou jen se stejným podpisovým klíčem.
Jinak starou verzi nejdřív odinstalujte. Nic se tím neztratí, aplikace nic neukládá.

## Struktura

- `MainActivity.java`: lišta, WebView, menu, stahování, celá obrazovka
- `AdBlocker.java`: načtení seznamu domén a rychlé vyhledávání (HashSet, cca 0,4 µs na dotaz)
- `PopupBlocker.java`: pravidla pro vyskakovací okna a přesměrování
- `Privacy.java`: mazání dat za běhu (API WebView) i z disku při startu
- `VideoSniffer.java`, `VideoFinder.java`: zachycení videí na stránce a nabídka kvalit
- `HlsPlaylist.java`, `HlsDownloader.java`, `HttpUtil.java`: rozbor a stažení HLS streamu
- `VideoDownloadService.java`, `Remuxer.java`: stahování na pozadí a spojení do MP4
- `assets/blocklist.txt`: přibalený seznam reklamních domén
- `assets/start.html`: úvodní stránka s vyhledáváním
