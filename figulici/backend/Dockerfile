# syntax=docker/dockerfile:1
# Figulíci backend – FastAPI + Uvicorn
FROM python:3.12-slim AS base

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1

WORKDIR /app

# Install dependencies first (better layer caching).
COPY pyproject.toml ./
# Optional build secret "extra_ca": CA bundle for networks behind a TLS-inspecting proxy.
RUN --mount=type=secret,id=extra_ca,required=false \
    if [ -s /run/secrets/extra_ca ]; then export PIP_CERT=/run/secrets/extra_ca; fi \
    && mkdir -p app && touch app/__init__.py \
    && pip install ".[postgres,sheets]" \
    && rm -rf app

COPY alembic.ini ./
COPY alembic ./alembic
COPY app ./app
# The app runs from /app (python -m app.cli / uvicorn app.main:app).
RUN useradd --create-home --uid 10001 figulici \
    && mkdir -p /app/var && chown -R figulici:figulici /app/var

USER figulici
ENV DATABASE_URL=sqlite:////app/var/figulici.db \
    MEDIA_ROOT=/app/var/media \
    EMAIL_OUTBOX_DIR=/app/var/outbox \
    BACKUP_DIR=/app/var/backups

VOLUME ["/app/var"]
EXPOSE 8000

HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD python -c "import urllib.request,sys; sys.exit(0 if urllib.request.urlopen('http://127.0.0.1:8000/api/health', timeout=4).status == 200 else 1)"

# Migrations + optional admin bootstrap/seed, then the API.
CMD ["sh", "-c", "python -m app.cli bootstrap && exec uvicorn app.main:app --host 0.0.0.0 --port 8000 --proxy-headers --forwarded-allow-ips='*'"]
