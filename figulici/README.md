# FIGULÍCI.cz – e-shop pohyblivých 3D figurek

> *Malí kamarádi, velká dobrodružství!*

Funkční MVP e-shopu s ručním vyřizováním objednávek: Next.js frontend (mobile-first),
FastAPI backend, SQLite (připraveno na PostgreSQL), administrace, e-maily, volitelný
zápis do Google Sheets, testy a Docker.

**Než web zveřejníš, projdi [docs/PRED-SPUSTENIM.md](docs/PRED-SPUSTENIM.md)** – obsahuje
všechny údaje, které je nutné doplnit (identifikace provozovatele, obchodní podmínky,
bezpečnost výrobků, fotografie…). Nic z toho aplikace nevymýšlí.

## Rychlý start (Docker)

```bash
cd figulici
cp .env.example .env
# v .env nastav ADMIN_PASSWORD (min. 10 znaků) a SECRET_KEY
docker compose up --build
```

| Co | Adresa |
| --- | --- |
| E-shop | http://localhost:3000 |
| Administrace | http://localhost:3000/admin (uživatel/heslo z `.env`) |
| Backend API | http://localhost:8000/api/health |
| API dokumentace (OpenAPI) | http://localhost:8000/docs |

Při prvním startu se spustí migrace, vytvoří se administrátor z `ADMIN_USERNAME`/`ADMIN_PASSWORD`
a (při `SEED_DEMO_DATA=true`) ukázkový katalog a 4 DEMO objednávky. E-maily se v režimu
`EMAIL_BACKEND=console` ukládají jako `.eml` soubory do datového svazku (`/app/var/outbox`).

Produkční nasazení na figulici.cz s HTTPS jedním skriptem (`deploy/deploy.sh`, včetně režimu
„Figulíci už brzy“ a sdílení serveru s Traefikem): [docs/NASAZENI.md](docs/NASAZENI.md).

## Lokální vývoj bez Dockeru

Backend (Python 3.12+):

```bash
cd figulici/backend
uv venv .venv && uv pip install -e ".[dev,sheets]"      # nebo: python -m venv .venv && pip install -e ".[dev,sheets]"
export SEED_DEMO_DATA=true ADMIN_USERNAME=admin ADMIN_PASSWORD=dlouhe-heslo-123
.venv/bin/python -m app.cli bootstrap                   # migrace + admin + demo data
.venv/bin/uvicorn app.main:app --reload --port 8000
```

Frontend (Node 22):

```bash
cd figulici/frontend
npm install
npm run dev                                             # http://localhost:3000, /api se proxuje na :8000
```

## Testy

```bash
# backend – 68 testů (ceny, balíčky, upselly, dárky, objednávky, stavy, oprávnění, CSV, nahrávání…)
cd figulici/backend && .venv/bin/python -m pytest

# frontend – 13 end-to-end scénářů (desktop + mobil) proti skutečnému backendu
cd figulici/frontend && npx playwright install chromium   # jen poprvé
npm run test:e2e
```

E2E testy si samy spustí čistý backend (port 8100, dočasná SQLite v `figulici/.e2e/`) a produkční
build frontendu (port 3100). Pokrývají: úvodní stránku, katalog a filtry, detail s variantou a upsellem,
košík (množství, dárek, odebrání, obnovení stránky), balíček s příplatkem, neplatný formulář,
závaznou objednávku, poptávku → nabídku v administraci → přijetí zákazníkem, nedostupný produkt,
administraci a mobilní zobrazení se spodní navigací.

Typová kontrola frontendu: `npm run typecheck`. Lint backendu: `.venv/bin/ruff check app tests`.

## Struktura

```
figulici/
├── backend/                 FastAPI + SQLAlchemy + Alembic
│   ├── app/
│   │   ├── catalog/         produkty, kategorie, varianty, média, cenová historie
│   │   ├── cart/            server-side cenový engine (pricing.py) + /api/cart/quote
│   │   ├── orders/          objednávky a poptávky, číslování, stavy, CSV export
│   │   ├── marketing/       balíčky, upselly, dárky zdarma
│   │   ├── characters/      svět Figulíků – postavičky a příběhy
│   │   ├── customers/       zákazníci (bez účtů, podle e-mailu)
│   │   ├── admin/           přihlášení (session + CSRF), dashboard, zákazníci, zprávy
│   │   ├── settings/        nastavení provozovatele v DB
│   │   ├── notifications/   e-maily (HTML + text šablony), Google Sheets
│   │   ├── content/         kontaktní formulář, newsletter (vypnutý)
│   │   ├── media/           bezpečné nahrávání obrázků/videí
│   │   ├── seed.py          demonstrační data
│   │   └── cli.py           migrate / bootstrap / seed / create-admin / backup / remove-demo
│   ├── alembic/             migrace databáze
│   └── tests/               pytest
├── frontend/                Next.js 16 (App Router) + TypeScript + Tailwind CSS 4
│   ├── src/app/(shop)/      veřejné stránky
│   ├── src/app/admin/       administrace
│   ├── src/components/      design systém a komponenty
│   ├── src/lib/             API klient, košík, formátování, analytika, SEO
│   ├── public/images/       products/ banners/ characters/ icons/  (viz README tam)
│   └── e2e/                 Playwright testy
├── deploy/Caddyfile         HTTPS reverse proxy pro figulici.cz
├── docker-compose.yml       lokální spuštění
├── docker-compose.prod.yml  produkční overlay (Caddy, zálohy)
├── .env.example
└── docs/                    architektura, nasazení, checklist před spuštěním
```

## Stav podle etap zadání

| Etapa | Obsah | Stav |
| --- | --- | --- |
| 1 – Design a struktura | design tokeny, komponenty, navigace (spodní lišta na mobilu), úvod, katalog, detail, košík, objednávka | hotovo |
| 2 – Backend | databáze, REST API + OpenAPI, produkty, objednávky, výpočty cen, validace | hotovo |
| 3 – Administrace | přihlášení, produkty (varianty, média, ceny, akce), objednávky (stavy, poznámky, nabídky), CSV export, marketing, příběhy, zákazníci | hotovo |
| 4 – Integrace | e-maily (SMTP / lokální outbox), Google Sheets (volitelně), nastavení provozovatele | hotovo – SMTP a Sheets ověřeny jen testy s náhradou, skutečné odeslání vyžaduje přihlašovací údaje |
| 5 – Testování | pytest, Playwright, kontrola responzivity, zabezpečení, formulářů, výpočtů | hotovo |
| 6 – Nasazení | Dockerfile ×2, Compose, Caddy/HTTPS, zálohy, dokumentace, checklist | hotovo (ověřeno `docker compose up --build`) |

Podrobnosti v [docs/ARCHITEKTURA.md](docs/ARCHITEKTURA.md).
