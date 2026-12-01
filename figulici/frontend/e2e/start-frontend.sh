#!/usr/bin/env bash
# Production build of the frontend wired to the e2e backend (port 3100).
set -euo pipefail
cd "$(dirname "$0")/.."
export API_INTERNAL_URL=http://127.0.0.1:8100
export SITE_URL=http://127.0.0.1:3100
export NEXT_DIST_DIR=.next-e2e
export NEXT_TELEMETRY_DISABLED=1
if [ "${E2E_SKIP_BUILD:-0}" != "1" ] || [ ! -f .next-e2e/standalone/server.js ]; then
  npx next build
fi
rm -rf .next-e2e/standalone/public .next-e2e/standalone/.next-e2e/static
cp -r public .next-e2e/standalone/public
mkdir -p .next-e2e/standalone/.next-e2e
cp -r .next-e2e/static .next-e2e/standalone/.next-e2e/static
cd .next-e2e/standalone
PORT=3100 HOSTNAME=127.0.0.1 exec node server.js
