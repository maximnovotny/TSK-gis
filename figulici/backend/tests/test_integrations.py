"""Rate limiting, Google Sheets mirror, backups, migrations."""

from __future__ import annotations

from pathlib import Path

from sqlalchemy import select

from app.notifications import sheets
from app.orders.models import Order
from tests.conftest import order_payload, product_line, products_by_slug


class FakeSheets:
    def __init__(self, fail=False):
        self.rows = []
        self.fail = fail

    def append_rows(self, rows):
        if self.fail:
            raise TimeoutError("google down")
        self.rows.extend(rows)


def test_sheets_row_is_appended(client, catalog):
    fake = FakeSheets()
    sheets.set_exporter(fake)
    p = products_by_slug(catalog)
    r = client.post("/api/orders", json=order_payload([product_line(p["bubu-kouzelna-opicka"], 2)], note="Pozn."))
    assert r.status_code == 201
    row = fake.rows[0]
    assert len(row) == 12
    assert row[0] == r.json()["number"]
    assert row[2] == "Jana Nováková"
    assert "2× Bubu" in row[5]
    assert row[7] == "2"
    assert row[9] == "Osobní předání po domluvě"
    assert row[11] == "Pozn."


def test_sheets_failure_keeps_order(client, catalog):
    sheets.set_exporter(FakeSheets(fail=True))
    p = products_by_slug(catalog)
    r = client.post("/api/orders", json=order_payload([product_line(p["bubu-kouzelna-opicka"])]))
    assert r.status_code == 201
    order = catalog.scalar(select(Order).where(Order.number == r.json()["number"]))
    catalog.refresh(order)
    assert order.sheets_status == "failed"


def test_sheets_disabled_without_configuration(client, catalog):
    assert sheets.get_exporter() is None
    p = products_by_slug(catalog)
    r = client.post("/api/orders", json=order_payload([product_line(p["bubu-kouzelna-opicka"])]))
    order = catalog.scalar(select(Order).where(Order.number == r.json()["number"]))
    catalog.refresh(order)
    assert order.sheets_status == "disabled"


def test_order_rate_limit(client, catalog, monkeypatch):
    from app.core import config

    monkeypatch.setenv("RATE_LIMIT_ORDERS", "2/60")
    config.get_settings.cache_clear()
    p = products_by_slug(catalog)
    payload = order_payload([product_line(p["axi-axolotl"])])
    codes = [client.post("/api/orders", json=payload).status_code for _ in range(3)]
    assert codes == [201, 201, 429]


def test_login_rate_limit(client, monkeypatch):
    from app.core import config

    monkeypatch.setenv("RATE_LIMIT_LOGIN", "3/600")
    config.get_settings.cache_clear()
    codes = [
        client.post("/api/admin/auth/login", json={"username": "x", "password": "y"}).status_code for _ in range(4)
    ]
    assert codes == [401, 401, 401, 429]


def test_client_ip_uses_trusted_proxy_hops(monkeypatch):
    from starlette.requests import Request

    from app.core import config
    from app.core.security import client_ip

    def req(xff):
        headers = [(b"x-forwarded-for", xff.encode())] if xff else []
        return Request({"type": "http", "headers": headers, "client": ("10.0.0.1", 1234)})

    assert client_ip(req("1.2.3.4")) == "10.0.0.1"  # proxies not trusted by default
    monkeypatch.setenv("TRUSTED_PROXY_HOPS", "1")
    config.get_settings.cache_clear()
    assert client_ip(req("6.6.6.6, 1.2.3.4")) == "1.2.3.4"  # spoofed first entry ignored


def test_backup_creates_sqlite_snapshot(catalog):
    from app.cli import backup

    target = backup()
    assert (Path(target) / "figulici.db").stat().st_size > 0


def test_alembic_migration_matches_models(tmp_path, monkeypatch):
    from alembic.autogenerate import compare_metadata
    from alembic.config import Config
    from alembic.migration import MigrationContext
    from sqlalchemy import create_engine

    from alembic import command
    from app.core import config
    from app.core.db import Base, configure_engine

    url = f"sqlite:///{tmp_path / 'migrated.db'}"
    monkeypatch.setenv("DATABASE_URL", url)
    config.get_settings.cache_clear()
    configure_engine(url)
    backend = Path(__file__).resolve().parents[1]
    cfg = Config(str(backend / "alembic.ini"))
    cfg.set_main_option("script_location", str(backend / "alembic"))
    command.upgrade(cfg, "head")
    engine = create_engine(url)
    with engine.connect() as conn:
        diff = compare_metadata(MigrationContext.configure(conn), Base.metadata)
    assert diff == []


def test_production_settings_guards(monkeypatch):
    import pytest

    from app.core.config import Settings

    with pytest.raises(ValueError):
        Settings(environment="production", cookie_secure=True)
    with pytest.raises(ValueError):
        Settings(environment="production", secret_key="x" * 40, cookie_secure=False)
    ok = Settings(environment="production", secret_key="x" * 40, cookie_secure=True)
    assert ok.environment == "production"
