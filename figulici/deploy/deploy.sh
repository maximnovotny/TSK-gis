#!/usr/bin/env bash
# Figulíci – deploy / update on an Ubuntu server (run as root from the figulici/ directory):
#
#   sudo DOMAIN=figulici.cz bash deploy/deploy.sh
#
# * installs Docker if missing,
# * creates .env with freshly generated secrets on the first run (never overwrites it),
# * detects an existing Traefik (e.g. ELYS) and plugs into it; otherwise starts Caddy
#   (then ACME_EMAIL must be set),
# * starts in "coming soon" mode with a private preview link,
# * on later runs: backup first, then rebuild and restart.
set -euo pipefail
cd "$(dirname "$0")/.."

DOMAIN="${DOMAIN:-figulici.cz}"
log() { printf '\n\033[1;35m> %s\033[0m\n' "$*"; }

# --- 1. Docker ---------------------------------------------------------------
if ! command -v docker >/dev/null 2>&1; then
  log "Instaluji Docker"
  apt-get update -y
  apt-get install -y docker.io docker-compose-v2
  systemctl enable --now docker
fi
docker compose version >/dev/null

# --- 2. .env (first run only) ------------------------------------------------
set_kv() {  # set_kv KEY VALUE  – replace or append in .env
  if grep -q "^$1=" .env; then sed -i "s|^$1=.*|$1=$2|" .env; else echo "$1=$2" >> .env; fi
}
FIRST_RUN=0
if [ ! -f .env ]; then
  FIRST_RUN=1
  log "Vytvářím .env s nově vygenerovanými tajnými klíči"
  cp .env.example .env
  chmod 600 .env
  set_kv ENVIRONMENT production
  set_kv COOKIE_SECURE true
  set_kv SECRET_KEY "$(openssl rand -hex 32)"
  set_kv DOMAIN "$DOMAIN"
  set_kv SITE_URL "https://$DOMAIN"
  set_kv COMING_SOON true
  set_kv PREVIEW_TOKEN "$(openssl rand -hex 16)"
  set_kv SEED_DEMO_DATA true
  set_kv ALLOW_INDEXING false
  if [ -n "${ACME_EMAIL:-}" ]; then set_kv ACME_EMAIL "$ACME_EMAIL"; fi
fi

# --- 3. Reverse proxy: existing Traefik or our own Caddy -----------------------
if ! grep -q "^COMPOSE_FILE=" .env; then
  TRAEFIK_ID="$(docker ps --format '{{.ID}} {{.Image}}' | awk '$2 ~ /^traefik/ {print $1; exit}')"
  if [ -n "$TRAEFIK_ID" ]; then
    NET="${TRAEFIK_NETWORK:-$(docker inspect -f '{{range $k, $v := .NetworkSettings.Networks}}{{$k}} {{end}}' "$TRAEFIK_ID" | awk '{print $1}')}"
    log "Nalezen běžící Traefik – připojuji Figulíky do sítě '$NET'"
    set_kv TRAEFIK_NETWORK "$NET"
    set_kv COMPOSE_FILE "docker-compose.yml:docker-compose.traefik.yml"
  else
    if ! grep -q "^ACME_EMAIL=." .env; then
      echo "Chybí ACME_EMAIL (e-mail pro Let's Encrypt). Spusť znovu s ACME_EMAIL=... nebo ho doplň do .env." >&2
      exit 1
    fi
    log "Traefik nenalezen – spouštím vlastní Caddy na portech 80/443"
    set_kv COMPOSE_FILE "docker-compose.yml:docker-compose.prod.yml"
  fi
fi

# --- 4. Backup before an update, then build & start ---------------------------
if [ "$FIRST_RUN" = 0 ] && docker compose ps --status running --services 2>/dev/null | grep -q '^backend$'; then
  log "Záloha před aktualizací"
  docker compose exec -T backend python -m app.cli backup || true
fi
log "Sestavuji a spouštím"
docker compose up -d --build --remove-orphans

log "Čekám na backend"
for _ in $(seq 1 40); do
  if docker compose exec -T backend python -c "import urllib.request;urllib.request.urlopen('http://127.0.0.1:8000/api/health',timeout=3)" >/dev/null 2>&1; then
    break
  fi
  sleep 3
done
docker compose ps

PREVIEW="$(grep '^PREVIEW_TOKEN=' .env | cut -d= -f2-)"
cat <<INFO

Hotovo.
  Web:          https://$DOMAIN   (režim „už brzy“, dokud je COMING_SOON=true)
  Náhled:       https://$DOMAIN/nahled?t=$PREVIEW
  Administrace: https://$DOMAIN/admin

Pokud ještě nemáš administrátora, vytvoř ho (heslo zadáš skrytě, nikam se neposílá):
  docker compose exec backend python -m app.cli create-admin --username admin
INFO
