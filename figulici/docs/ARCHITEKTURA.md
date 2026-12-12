# Architektura

## Přehled

```
prohlížeč ──► Next.js (SSR + React)  ──► FastAPI ──► SQLite / PostgreSQL
             /api/*, /media/* rewrite ┘        └──► SMTP, Google Sheets (volitelně)
```

* **Frontend** (`frontend/`) vykresluje stránky na serveru (aktuální ceny a dostupnost z API),
  interaktivní části (košík, varianty, formuláře, administrace) jsou klientské komponenty.
  Prohlížeč volá API na stejné doméně (`/api/...`) – v produkci je směruje Caddy přímo na backend,
  lokálně Next.js rewrite. Žádné CORS, žádné cookies třetích stran.
* **Backend** (`backend/`) je jediný zdroj pravdy pro ceny, dostupnost i objednávky. REST API s
  OpenAPI dokumentací (`/docs`, `/redoc`, `/openapi.json`).

## Peníze a ceny

* Všechny částky jsou **celá čísla v haléřích** (`14900` = 149 Kč) v databázi, API i frontendu.
  Nikde se nepočítá s binárním floating pointem.
* Klient posílá jen identifikátory a množství (`POST /api/cart/quote`, `POST /api/orders`);
  pole s cenou API odmítne (`extra="forbid"`).
* Cenový engine `app/cart/pricing.py`:
  * cena varianty = (akční cena v platném okně, jinak běžná) + příplatek varianty,
  * **balíček** = cena balíčku + příplatky dražších Figulíků (jasně zobrazené); balíček nikdy
    nestojí víc než stejné figurky zvlášť,
  * **upsell** (např. Mini Figulík za 49 Kč) jen k objednávce Figulíka, maximálně tolik kusů,
    kolik je v košíku kvalifikujících figurek; zákazník ho musí aktivně zaškrtnout,
  * **dárek zdarma** se přidá automaticky při dosažení hranice (např. 399 Kč) a v košíku se
    zobrazuje „Do dárku zdarma ti zbývá …“,
  * nedostupné / archivované produkty a varianty se označí chybou a objednávku nelze odeslat.
* Při odeslání objednávky server cenu přepočítá znovu; pokud se mezitím změnila oproti
  částce, kterou zákazník viděl, vrátí `409 price_changed` a nový souhrn.
* **Akční ceny a cenová historie:** každá změna ceny se ukládá do `price_history`. U akce
  se jako přeškrtnutá zobrazuje nejnižší cena za 30 dní před začátkem slevy (§ 12a ZOS).

## Objednávky vs. poptávky

| | Osobní předání | Zaslání po domluvě |
| --- | --- | --- |
| Cena předem známa | ano (předání zdarma) | ne |
| Režim | **závazná objednávka** – tlačítko „Objednávka zavazující k platbě“ | **nezávazná poptávka** – „Odeslat nezávaznou poptávku“ |
| Další krok | potvrzení provozovatelem, výroba, předání | provozovatel pošle konečnou nabídku s dopravou → zákazník ji na odkazu výslovně přijme („Objednávka zavazující k platbě“) |

Režimy se nemíchají – server odmítne nekonzistentní kombinace (např. zaslání jako závaznou
objednávku). U poptávek se eviduje `inquiry_status` (`new`, `offer_sent`, `accepted`,
`declined`, `cancelled`) a okamžiky `offer_sent_at`, `offer_accepted_at`, `offer_declined_at`.

**Stavy objednávky:** Nová → Čeká na potvrzení → Potvrzená → Ve výrobě → Připravená →
Předaná / Odeslaná → Dokončená, kdykoli před dokončením Zrušená. Povolené přechody jsou
definované v `orders/service.py::TRANSITIONS` a vynucené serverem.

**Číslování** `FIG-RRRR-NNNNNN`: čítač pro každý rok se zvyšuje `UPDATE … RETURNING` v transakci
objednávky (řádkový zámek v PostgreSQL, zápisový zámek v SQLite) + UNIQUE index na čísle.
Demo objednávky mají vlastní řadu `DEMO-RRRR-…` a nezapočítávají se do tržeb ani exportu.

**Po uložení** (až po commitu, na pozadí): e-mail zákazníkovi, e-mail provozovateli, zápis do
Google Sheets. Selhání čehokoli z toho objednávku neohrozí – stav je vidět v administraci
(`customer_email_status`, `operator_email_status`, `sheets_status`, tabulka `email_log`).

Zákazník vidí stav objednávky přes tajný odkaz `/objednavka/stav/<token>` (poptávka `/poptavka/<token>`);
token je náhodný 32znakový řetězec, odkaz se neindexuje a z přístupových logů se maskuje.

## Bezpečnost

| Oblast | Řešení |
| --- | --- |
| SQL injection | výhradně SQLAlchemy ORM / parametrizované dotazy |
| XSS | React escapuje výstup; texty z administrace se vykreslují jako prostý text (žádné HTML); JSON-LD escapuje `<`; CSP hlavička |
| CSRF | admin: cookie `SameSite=Strict` + double-submit token (`X-CSRF-Token`); veřejné formuláře nepoužívají cookies |
| Přihlášení | Argon2 hashe, serverové sessions (v DB jen HMAC digest tokenu), konstantní čas ověření, rate limit, HttpOnly + Secure cookies v produkci |
| Autorizace | každý `/api/admin/*` endpoint vyžaduje platnou session (test prochází všechny endpointy) |
| Spam | honeypot pole, rate limit objednávek/kontaktu, validace vstupů (Pydantic) |
| Nahrávání | max. 5 MB obrázek / 50 MB video, ověření obsahu (Pillow / magic bytes), přeformátování do WebP (odstraní EXIF/GPS), náhodné názvy, jen do `MEDIA_ROOT` |
| CSV export | ochrana proti „formula injection“; Google Sheets zápis v režimu RAW |
| Tajné údaje | jen proměnné prostředí; produkční start selže bez silného `SECRET_KEY` a `COOKIE_SECURE=true` |
| Logy | žádné osobní údaje (e-mail log ukládá jen stav a typ chyby), tokeny maskované |
| Hlavičky | CSP, HSTS (Caddy), X-Frame-Options, nosniff, Referrer-Policy, Permissions-Policy |

Rate limiter je v paměti procesu (jedna instance API). Při škálování na více instancí jej
nahraď implementací nad Redisem se stejným rozhraním (`app/core/ratelimit.py`).

## Datový model (zkráceně)

`categories`, `products`, `product_variants`, `product_media`, `product_relations`
(doporučené / příslušenství), `price_history`, `characters`, `bundles`, `bundle_eligibility`,
`upsells`, `gift_rules`, `customers`, `orders`, `order_items` (snapshot názvů a cen, položky
balíčku jako podřízené řádky), `order_events`, `order_sequences`, `email_log`,
`admin_users`, `admin_sessions`, `site_settings`, `contact_messages`, `newsletter_subscribers`.

Migrace: `alembic/versions/`. Nová migrace po změně modelů:
`alembic revision --autogenerate -m "popis"`; test `test_alembic_migration_matches_models`
hlídá, že migrace odpovídají modelům.

## Frontend

* Design tokeny v `src/app/globals.css` (`@theme`: barvy dle zadání, Paytone One pro nadpisy,
  Nunito pro texty – self-hosted přes Fontsource, s českou diakritikou).
* Komponenty: `components/shop` (Header, Footer, BottomNav, ProductCard, ProductGallery,
  VariantSelector, AddToCartButton, CartDrawer, CartSummary, BundleSelector, GiftProgress,
  UpsellCard, OrderForm, OrderStatus, StoryCard, …) a `components/ui` (PriceDisplay,
  QuantitySelector, FAQAccordion, NotificationToast, LoadingSkeleton, EmptyState, ErrorState, …).
* Košík v `localStorage` (`figulici.cart.v1`) – jen ID a množství; ceny vždy z API.
* SEO: unikátní title/description, canonical, Open Graph, `sitemap.xml`, `robots.txt`
  (indexace vypnutá, dokud `ALLOW_INDEXING=true`), JSON-LD Organization, Product (skutečná cena
  a dostupnost, žádné recenze), BreadcrumbList, FAQPage.
* Analytika: události `view_item`, `add_to_cart`, `remove_from_cart`, `begin_checkout`,
  `purchase` (jen závazná objednávka), `view_promotion`, `select_promotion`. GA4 se načte jen
  při nastaveném `NEXT_PUBLIC_GA_ID` **a** souhlasu návštěvníka (cookie lišta s rovnocenným
  „Odmítnout“).
* Fonty jsou self-hosted v `public/fonts` (latin + latin-ext) a přednačítané – CLS 0.
* Měření (Lighthouse 12, simulovaný mobil na pomalém 4G, lokální server, 8 stránek):
  výkon 90–97, přístupnost 100, best practices 100. SEO skóre je před spuštěním nižší jen
  kvůli záměrnému `Disallow: /` v robots.txt (`ALLOW_INDEXING=false`). Skutečné hodnoty na
  produkčním serveru je potřeba změřit po nasazení.

## Připraveno na rozšíření

* **Platební brána:** objednávka má `payment_method` a samostatné stavy; stačí přidat metodu
  (např. `card_online`), endpoint pro vytvoření platby a webhook, který objednávku potvrdí.
* **Dopravci (Zásilkovna, PPL):** `delivery_method` + `shipping_halere`; nový způsob předání
  s pevnou cenou může jít rovnou jako závazná objednávka.
* **PostgreSQL:** `DATABASE_URL=postgresql+psycopg://…` (extra `postgres` je v image), migrace jsou
  přenositelné.
* **Objektové úložiště obrázků:** `app/media/service.py` je jediné místo, které zapisuje soubory.
* **Zákaznické účty, věrnostní body, fakturace, vícejazyčnost** – oddělené moduly lze přidat
  bez zásahu do cenového enginu.
