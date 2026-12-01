#!/usr/bin/env bash
# Fresh, seeded backend for end-to-end tests (port 8100, throw-away SQLite DB).
set -euo pipefail
cd "$(dirname "$0")/../../backend"
PY="${E2E_PYTHON:-}"
if [ -z "$PY" ]; then
  if [ -x .venv/bin/python ]; then PY=.venv/bin/python; else PY=python3; fi
fi
DATA_DIR="$(pwd)/../.e2e"
rm -rf "$DATA_DIR" && mkdir -p "$DATA_DIR"
export ENVIRONMENT=test
export DATABASE_URL="sqlite:///$DATA_DIR/e2e.db"
export MEDIA_ROOT="$DATA_DIR/media"
export EMAIL_BACKEND=console
export EMAIL_OUTBOX_DIR="$DATA_DIR/outbox"
export OPERATOR_NOTIFICATION_EMAIL=provozovatel@example.com
export SEED_DEMO_DATA=true
export ADMIN_USERNAME=admin
export ADMIN_PASSWORD=e2e-admin-heslo
export TRUSTED_PROXY_HOPS=1
export RATE_LIMIT_ORDERS=1000/60 RATE_LIMIT_ORDERS_HOURLY=10000/3600 RATE_LIMIT_LOGIN=1000/60 RATE_LIMIT_QUOTE=10000/60 RATE_LIMIT_CONTACT=1000/60
export SITE_URL=http://127.0.0.1:3100
"$PY" -m app.cli bootstrap
exec "$PY" -m uvicorn app.main:app --host 127.0.0.1 --port 8100
