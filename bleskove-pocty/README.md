# Bleskové počty

Android aplikace na trénink rychlého počítání z hlavy.

![Náhled](nahled.png)

## Instalace

Stáhni [`BleskovePocty-1.0.apk`](BleskovePocty-1.0.apk) do telefonu a otevři ho.
Android se zeptá na povolení instalace z neznámého zdroje (pro prohlížeč nebo
správce souborů, ze kterého APK otevíráš). Funguje od Androidu 7.0.

## Co umí

- **Operace:** sčítání, odčítání, násobení, dělení, libovolně kombinované.
  Výsledky jsou vždy kladná celá čísla, dělení vychází beze zbytku.
- **Obtížnost:**
  - Lehká: sčítání a odčítání do 20, malá násobilka
  - Střední: dvouciferná čísla, násobení až do 12 × 19
  - Těžká: trojciferná čísla, násobení dvouciferných čísel
- **Režimy:**
  - 60 s: kolik příkladů stihneš za minutu
  - 20 příkladů: za jak dlouho jich vyřešíš dvacet
  - Volně: bez limitu, nepočítá se do rekordů
- Odpověď se kontroluje sama: jakmile napíšeš správné číslo, jde se dál. Když má
  odpověď stejný počet číslic jako výsledek a nesedí, počítá se jako chyba a zkoušíš
  znovu. „Přeskočit“ ukáže správný výsledek.
- Po hře: přesnost, průměrný čas na příklad, nejdelší série, příklady s chybou
  a příklady, které ti trvaly nejdéle.
- Rekordy pro každé nastavení zvlášť, souhrnné statistiky, posledních 15 her.
- Pauza tlačítkem nebo systémovým Zpět; při odchodu z aplikace se hra sama pozastaví.

## Jak je to postavené

Jedna aktivita (`MainActivity.java`) s WebView, které načte hru z `app/src/main/assets/`
(`index.html`, `style.css`, `app.js`). Data se ukládají do SharedPreferences přes
malý JS most, který zároveň obsluhuje vibrace. Žádné knihovny ani oprávnění.

Hru jde vyzkoušet i v prohlížeči: stačí otevřít `app/src/main/assets/index.html`
(data se pak ukládají do localStorage).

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
