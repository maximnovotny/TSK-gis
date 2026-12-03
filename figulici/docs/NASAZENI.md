# Nasazení na figulici.cz

> Veřejné nasazení a přijímání skutečných objednávek proveď až po projití
> [PRED-SPUSTENIM.md](PRED-SPUSTENIM.md).

## 0. Nejrychlejší cesta – jeden skript

Na serveru (Ubuntu, jako root) ve složce `figulici/`:

```bash
sudo DOMAIN=figulici.cz bash deploy/deploy.sh
# na serveru bez Traefiku navíc:  ACME_EMAIL=ty@example.com
```

Skript nainstaluje Docker (pokud chybí), při prvním spuštění vytvoří `.env` s nově
vygenerovanými tajnými klíči (nikdy ho nepřepíše), sám pozná, jestli na serveru už běží
**Traefik** (např. ELYS) a připojí se k němu (`docker-compose.traefik.yml`), jinak spustí
vlastní Caddy (`docker-compose.prod.yml`). Volbu uloží do `.env` (`COMPOSE_FILE`), takže
další příkazy stačí psát jako `docker compose …`. Při každém dalším spuštění nejdřív udělá
zálohu a pak aplikaci aktualizuje.

Pozor: Traefik **v3.2** (verze z ELYS) se nedomluví s Docker Engine 29+ („client version
1.24 is too old“) a nevidí pak žádné kontejnery. Na takovém serveru je potřeba Traefik
aktualizovat (ověřeno s v3.8).

### Režim „Figulíci už brzy“

Při prvním nasazení je zapnutý `COMING_SOON=true`: veřejnost vidí stránku „Figulíci už brzy“,
administrace funguje normálně. Ty a známí otevřete celý e-shop odkazem
`https://figulici.cz/nahled?t=<PREVIEW_TOKEN>` (hodnota v `.env`, platí 30 dní v daném
prohlížeči; `/nahled?konec=1` náhled ukončí). Ostrý start = v `.env` nastavit
`COMING_SOON=false` (a případně `ALLOW_INDEXING=true`) a spustit `docker compose up -d`.

První administrátor (heslo se zadává skrytě):

```bash
docker compose exec backend python -m app.cli create-admin --username admin
```

## 1. Server

* Linuxový VPS (1 vCPU, 1–2 GB RAM stačí), Docker Engine + Docker Compose v2.24+.
* Otevřené porty 80 a 443 (Caddy získá certifikát Let's Encrypt automaticky).
* DNS: záznamy `A`/`AAAA` pro `figulici.cz` i `www.figulici.cz` na IP serveru.

## 2. Konfigurace

```bash
git clone <repozitář> && cd <repozitář>/figulici
cp .env.example .env
```

V `.env` nastav minimálně:

| Proměnná | Hodnota |
| --- | --- |
| `ENVIRONMENT` | `production` (overlay ji nastaví i sám) |
| `SECRET_KEY` | náhodný řetězec ≥ 32 znaků: `python3 -c "import secrets; print(secrets.token_urlsafe(48))"` |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | první administrátor (heslo ≥ 12 znaků); po prvním startu lze z `.env` odstranit |
| `DOMAIN`, `ACME_EMAIL` | `figulici.cz`, e-mail pro Let's Encrypt |
| `SITE_URL` | `https://figulici.cz` |
| `SEED_DEMO_DATA` | `false` pro ostrý provoz (nebo nech `true` a demo data později odstraň) |
| `EMAIL_BACKEND=smtp`, `SMTP_*`, `EMAIL_FROM`, `OPERATOR_NOTIFICATION_EMAIL` | údaje od poskytovatele e-mailu |
| `ALLOW_INDEXING` | `true` až při veřejném spuštění |

Soubor `.env` nikdy necommituj (je v `.gitignore`).

## 3. Spuštění

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
docker compose -f docker-compose.yml -f docker-compose.prod.yml logs -f backend
```

Produkční overlay:

* publikuje porty jen pro **Caddy** (HTTPS, HSTS, přesměrování `www` → bez `www`),
* `/api/*` a `/media/*` posílá rovnou na backend, ostatní na Next.js,
* API dokumentace (`/docs`) není v produkci veřejně dostupná,
* backend běží s `ENVIRONMENT=production` – bez silného `SECRET_KEY` a `COOKIE_SECURE=true` nenastartuje,
* služba `backup` dělá každých 24 h zálohu databáze a médií.

Pokud server stojí za firemní proxy s vlastním certifikátem, předej při sestavení build secret
`extra_ca` (cesta k CA bundle) – viz komentáře v Dockerfilech.

## 4. Zálohování

Záloha = konzistentní snímek databáze (SQLite online backup API, u PostgreSQL `pg_dump`) +
archiv nahraných médií. Ukládá se do `/app/var/backups/<datum-čas>/` v datovém svazku;
uchovává se posledních `BACKUP_KEEP` (výchozí 14).

Ruční záloha:

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml exec backend python -m app.cli backup
```

**Kopíruj zálohy i mimo server** (jiný disk / cloud), např. cronem na hostiteli:

```bash
docker run --rm -v figulici_figulici-data:/data -v /srv/zalohy:/out alpine \
  sh -c 'cp -r /data/backups/. /out/'
```

Obnova (SQLite):

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml stop backend frontend
docker run --rm -v figulici_figulici-data:/data alpine sh -c \
  'cp /data/backups/<SNÍMEK>/figulici.db /data/figulici.db && rm -f /data/figulici.db-wal /data/figulici.db-shm && \
   cd /data && tar xzf backups/<SNÍMEK>/media.tar.gz && chown -R 10001:10001 /data'
docker compose -f docker-compose.yml -f docker-compose.prod.yml start backend frontend
```

Obnovu si jednou za čas vyzkoušej na testovacím stroji.

## 5. Aktualizace

```bash
cd <repozitář> && git pull
cd figulici
docker compose -f docker-compose.yml -f docker-compose.prod.yml exec backend python -m app.cli backup   # nejdřív záloha
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
```

Migrace databáze se spustí automaticky při startu backendu (`python -m app.cli bootstrap`
→ `alembic upgrade head`). Ověř `https://figulici.cz/api/health`.

## 6. Užitečné příkazy (CLI backendu)

```bash
EXEC="docker compose -f docker-compose.yml -f docker-compose.prod.yml exec backend"
$EXEC python -m app.cli create-admin --username jana          # nový admin (heslo se zeptá)
$EXEC python -m app.cli create-admin --username admin --reset # reset hesla
$EXEC python -m app.cli remove-demo                           # archivuje demo produkty, smaže DEMO objednávky
$EXEC python -m app.cli seed                                  # demo katalog (jen do prázdné DB)
```

## 7. Volitelné integrace

### E-mail (SMTP)

Nastav `EMAIL_BACKEND=smtp`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`,
`SMTP_SECURITY` (`starttls`/`ssl`). Pro doručitelnost nastav u domény SPF, DKIM a DMARC podle
poskytovatele. Stav odeslání každého e-mailu je vidět v detailu objednávky v administraci.

### Google Sheets

1. V Google Cloud vytvoř servisní účet a stáhni JSON klíč.
2. Vytvoř tabulku s listem `Objednávky` (hlavička: Číslo objednávky, Datum, Jméno, E-mail,
   Telefon, Produkty, Varianty, Počet kusů, Celková cena, Předání, Stav, Poznámka) a nasdílej
   ji e-mailu servisního účtu (Editor).
3. JSON připoj do kontejneru (např. `./secrets/sheets.json:/run/secrets/sheets.json:ro`
   v override souboru) a nastav `GOOGLE_SHEETS_SPREADSHEET_ID` a
   `GOOGLE_SHEETS_CREDENTIALS_FILE=/run/secrets/sheets.json`.

Databáze zůstává hlavním zdrojem pravdy; Sheets je jen pomocná evidence. Bez konfigurace
aplikace funguje normálně. Kdykoli lze stáhnout i CSV export z administrace.

### Google Analytics 4

`NEXT_PUBLIC_GA_ID=G-XXXXXXX` je potřeba nastavit **při sestavení** frontendu (build arg).
Skript se načte až po souhlasu návštěvníka. Doplň informaci do zásad ochrany osobních údajů.

### PostgreSQL

Přidej službu `postgres` do override souboru a nastav
`DATABASE_URL=postgresql+psycopg://figulici:<heslo>@postgres:5432/figulici`. Migrace se
spustí automaticky; záloha použije `pg_dump` (v image backendu by pak bylo potřeba doinstalovat
`postgresql-client`).
