from __future__ import annotations

import os
from datetime import UTC, datetime

import pytest

os.environ.update(
    {
        "ENVIRONMENT": "test",
        "EMAIL_BACKEND": "console",
        "SEED_DEMO_DATA": "false",
        "RATE_LIMIT_ORDERS": "1000/60",
        "RATE_LIMIT_ORDERS_HOURLY": "1000/3600",
        "RATE_LIMIT_LOGIN": "1000/60",
        "RATE_LIMIT_CONTACT": "1000/60",
        "OPERATOR_NOTIFICATION_EMAIL": "provozovatel@example.com",
    }
)

from fastapi.testclient import TestClient  # noqa: E402

from app import models  # noqa: E402,F401
from app.admin.models import AdminUser  # noqa: E402
from app.core import config  # noqa: E402
from app.core.db import Base, configure_engine, session_factory  # noqa: E402
from app.core.deps import get_now  # noqa: E402
from app.core.ratelimit import limiter  # noqa: E402
from app.core.security import hash_password  # noqa: E402
from app.notifications import email as email_module  # noqa: E402
from app.notifications import sheets  # noqa: E402
from app.seed import seed_catalog  # noqa: E402

NOW = datetime(2026, 12, 1, 10, 0, tzinfo=UTC)
ADMIN_PASSWORD = "spravne-heslo-123"


class FakeMailer:
    def __init__(self) -> None:
        self.sent = []
        self.fail = False

    def send(self, mail) -> None:
        if self.fail:
            raise ConnectionError("smtp down")
        self.sent.append(mail)

    def subjects(self) -> list[str]:
        return [m.subject for m in self.sent]


@pytest.fixture(autouse=True)
def _env(tmp_path, monkeypatch):
    monkeypatch.setenv("DATABASE_URL", f"sqlite:///{tmp_path / 'test.db'}")
    monkeypatch.setenv("MEDIA_ROOT", str(tmp_path / "media"))
    monkeypatch.setenv("EMAIL_OUTBOX_DIR", str(tmp_path / "outbox"))
    monkeypatch.setenv("BACKUP_DIR", str(tmp_path / "backups"))
    config.get_settings.cache_clear()
    engine = configure_engine(f"sqlite:///{tmp_path / 'test.db'}")
    Base.metadata.create_all(engine)
    limiter.reset()
    yield
    sheets.set_exporter(None)
    email_module.set_backend(None)
    engine.dispose()
    config.get_settings.cache_clear()


@pytest.fixture
def mailer() -> FakeMailer:
    m = FakeMailer()
    email_module.set_backend(m)
    return m


@pytest.fixture
def db():
    session = session_factory()()
    yield session
    session.close()


@pytest.fixture
def catalog(db):
    seed_catalog(db, now=NOW)
    db.commit()
    return db


@pytest.fixture
def app():
    from app.main import create_app

    application = create_app()
    application.dependency_overrides[get_now] = lambda: NOW
    return application


@pytest.fixture
def client(app, mailer) -> TestClient:
    return TestClient(app)


@pytest.fixture
def admin_client(app, db, mailer) -> TestClient:
    db.add(AdminUser(username="admin", password_hash=hash_password(ADMIN_PASSWORD)))
    db.commit()
    c = TestClient(app)
    r = c.post("/api/admin/auth/login", json={"username": "admin", "password": ADMIN_PASSWORD})
    assert r.status_code == 200, r.text
    c.headers["X-CSRF-Token"] = r.json()["csrf_token"]
    return c


# --- helpers ----------------------------------------------------------------


def products_by_slug(db):
    from sqlalchemy import select

    from app.catalog.models import Product

    return {p.slug: p for p in db.scalars(select(Product))}


def default_variant_id(product):
    for v in product.variants:
        if v.is_default:
            return v.id
    return product.variants[0].id if product.variants else None


def product_line(product, qty=1, line_id=None, variant_id=None):
    return {
        "type": "product",
        "id": line_id or f"p{product.id}-{variant_id or default_variant_id(product)}",
        "product_id": product.id,
        "variant_id": variant_id if variant_id is not None else default_variant_id(product),
        "quantity": qty,
    }


def order_payload(lines, **overrides):
    payload = {
        "mode": "order",
        "lines": lines,
        "customer": {"first_name": "Jana", "last_name": "Nováková", "email": "jana@example.com", "phone": ""},
        "delivery_method": "personal",
        "payment_method": "cash_on_handover",
        "note": "",
        "accept_terms": True,
    }
    payload.update(overrides)
    return payload
