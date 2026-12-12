# Co doplnit před veřejným spuštěním

Aplikace záměrně **nevymýšlí** identifikační údaje, recenze, certifikace ani právní texty.
Všechna místa k doplnění jsou na webu vidět jako červené **[DOPLNIT: …]** a dashboard
administrace na ně upozorňuje.

## Identifikace provozovatele (Administrace → Nastavení)

- [ ] Jméno / název provozovatele, právní forma
- [ ] IČO, případně DIČ (a zda jsi plátce DPH – doplnit do obchodních podmínek)
- [ ] Sídlo / adresa (i adresa pro vrácení a reklamace zboží)
- [ ] Zápis v rejstříku (živnostenský / obchodní)
- [ ] Veřejný kontaktní e-mail, případně telefon
- [ ] Číslo bankovního účtu (zobrazí se zákazníkovi až po potvrzení objednávky)
- [ ] E-mail pro upozornění na nové objednávky

## Právní texty (pracovní šablony – nechat zkontrolovat)

Údaje do šablon se vyplňují v **Administrace → Nastavení → Právní texty**; nevyplněná pole
ukazuje dashboard i formulář.

- [ ] Obchodní podmínky (`/obchodni-podminky`) – okamžik uzavření smlouvy, splatnost, DPH, datum účinnosti, bezpečnost výrobků, verze
- [ ] Zásady ochrany osobních údajů (`/ochrana-osobnich-udaju`) – doby uchování, zpracovatelé (hosting, e-mail, Google), předávání mimo EU
- [ ] Reklamace a odstoupení (`/reklamace-a-vraceni`) – adresa pro vrácení a reklamace, případně další postup
- [ ] Doprava a platba (`/doprava-a-platba`) – skutečné možnosti a ceny zaslání
- [ ] Po kontrole zapnout v Nastavení „Právní stránky zkontrolovány“ (zmizí upozornění „pracovní šablona“)
- [ ] Rozhodnout, zda budou obchodní podmínky přikládány k potvrzovacímu e-mailu jako PDF (doporučeno – trvalý nosič dat)

## Bezpečnost výrobků (hračky)

- [ ] Rozhodnout, zda jsou figurky **hračkou** (určené pro děti do 14 let) – pak podléhají
      požadavkům na bezpečnost hraček (posouzení shody, technická dokumentace, označení CE,
      upozornění, identifikace výrobce na výrobku/obalu). **Web žádné označení CE ani
      certifikaci netvrdí** – doplň až na základě skutečného posouzení.
- [ ] Ověřit použitý materiál a doplnit pole „Materiál“ a „Bezpečnostní informace“ u každého produktu
- [ ] Ověřit a upravit věková upozornění (šablona uvádí „Nevhodné pro děti do 3 let – malé části“)
- [ ] Obecná bezpečnost výrobků (GPSR) – kontaktní údaje výrobce, identifikace výrobku

## Sortiment a obsah

- [ ] Nahradit demo produkty skutečnými (nebo u nich vypnout „Ukázkový produkt“), případně `python -m app.cli remove-demo`
- [ ] Skutečné fotografie produktů s alternativním textem (`frontend/public/images/README.md`)
- [ ] Ověřit ceny, rozměry, výrobní doby, barvy a velikosti
- [ ] Zkontrolovat balíčky (ceny, příplatky), upsell (49 Kč) a hranici dárku (399 Kč)
- [ ] Doplnit text „O nás“ (Nastavení → Stránka O nás) a obrázek na úvodní stránku (Nastavení)
- [ ] Ověřit tvrzení „Vyrobeno v Česku“ (výhody na úvodní stránce)

## Provoz a technika

- [ ] Silné `SECRET_KEY`, `ADMIN_PASSWORD` (≥ 12 znaků), `COOKIE_SECURE=true`, `ENVIRONMENT=production`
- [ ] SMTP poskytovatel, SPF/DKIM/DMARC pro doménu, zkušební objednávka na vlastní e-mail
- [ ] DNS figulici.cz + www, HTTPS ověřeno
- [ ] Zálohy běží a kopírují se mimo server; jednou vyzkoušená obnova
- [ ] `SEED_DEMO_DATA=false`, DEMO objednávky smazány
- [ ] `ALLOW_INDEXING=true` až při spuštění (do té doby robots.txt zakazuje indexaci)
- [ ] Případně Google Sheets a GA4 (jen se souhlasem, doplnit do zásad)
- [ ] Zkušební objednávky od známých: osobní předání i poptávka se zasláním (nabídka → přijetí)

## Co v první verzi záměrně není

Platební brána, automatické objednávání dopravy (Zásilkovna, PPL), zákaznické účty,
věrnostní body, automatická fakturace, sklad/ERP, mobilní aplikace, AI doporučování,
vícejazyčnost. Architektura s nimi počítá – viz [ARCHITEKTURA.md](ARCHITEKTURA.md#připraveno-na-rozšíření).
