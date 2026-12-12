"""Admin: authentication, authorization, status workflow, catalog editing, exports."""

from __future__ import annotations

import io

import pytest
from PIL import Image
from sqlalchemy import select

from app.catalog.models import PriceHistory, Product
from app.core.money import kc
from app.orders.models import Order
from app.seed import seed_demo_orders
from tests.conftest import ADMIN_PASSWORD, NOW, order_payload, product_line, products_by_slug


def _admin_paths(app):
    schema = app.openapi()
    for path, ops in schema["paths"].items():
        if not path.startswith("/api/admin") or path.startswith("/api/admin/auth/login"):
            continue
        for method in ops:
            yield method.upper(), path.replace("{product_id}", "1").replace("{order_id}", "1").replace(
                "{media_id}", "1"
            ).replace("{category_id}", "1").replace("{bundle_id}", "1").replace("{upsell_id}", "1").replace(
                "{gift_id}", "1"
            ).replace("{character_id}", "1").replace("{customer_id}", "1").replace("{message_id}", "1")


def test_every_admin_endpoint_requires_login(client, app, catalog):
    paths = list(_admin_paths(app))
    assert len(paths) > 30
    for method, path in paths:
        r = client.request(method, path, json={})
        assert r.status_code == 401, f"{method} {path} -> {r.status_code}"


def test_login_rejects_wrong_password(client, admin_client):
    r = client.post("/api/admin/auth/login", json={"username": "admin", "password": "spatne"})
    assert r.status_code == 401
    r = client.post("/api/admin/auth/login", json={"username": "nikdo", "password": ADMIN_PASSWORD})
    assert r.status_code == 401


def test_session_cookie_flags(app, db, mailer):
    from fastapi.testclient import TestClient

    from app.admin.models import AdminUser
    from app.core.security import hash_password

    db.add(AdminUser(username="admin", password_hash=hash_password(ADMIN_PASSWORD)))
    db.commit()
    r = TestClient(app).post("/api/admin/auth/login", json={"username": "admin", "password": ADMIN_PASSWORD})
    cookies = r.headers.get_list("set-cookie")
    session = next(c for c in cookies if c.startswith("fig_admin="))
    assert "HttpOnly" in session and "SameSite=strict" in session


def test_csrf_required_for_writes(admin_client, catalog):
    token = admin_client.headers.pop("X-CSRF-Token")
    assert admin_client.get("/api/admin/dashboard").status_code == 200
    assert admin_client.put("/api/admin/settings", json={"announcement": "x"}).status_code == 403
    admin_client.headers["X-CSRF-Token"] = "spatny-token"
    assert admin_client.put("/api/admin/settings", json={"announcement": "x"}).status_code == 403
    admin_client.headers["X-CSRF-Token"] = token
    assert admin_client.put("/api/admin/settings", json={"announcement": "x"}).status_code == 200


def test_logout_invalidates_session(admin_client):
    assert admin_client.post("/api/admin/auth/logout").status_code == 204
    assert admin_client.get("/api/admin/dashboard").status_code == 401


def _order(client, catalog, **kw):
    p = products_by_slug(catalog)
    r = client.post("/api/orders", json=order_payload([product_line(p["bubu-kouzelna-opicka"])], **kw))
    assert r.status_code == 201, r.text
    return catalog.scalar(select(Order).where(Order.number == r.json()["number"]))


def test_status_workflow(admin_client, catalog):
    order = _order(admin_client, catalog)
    url = f"/api/admin/orders/{order.id}/status"
    # Invalid jump.
    r = admin_client.post(url, json={"status": "completed"})
    assert r.status_code == 409
    # Personal hand-over cannot be "shipped".
    for status in ("confirmed", "in_production", "ready"):
        assert admin_client.post(url, json={"status": status}).status_code == 200
    assert admin_client.post(url, json={"status": "shipped"}).status_code == 409
    r = admin_client.post(url, json={"status": "handed_over", "note": "Předáno v parku"})
    assert r.status_code == 200
    r = admin_client.post(url, json={"status": "completed"})
    detail = r.json()
    assert detail["status"] == "completed"
    assert detail["allowed_statuses"] == []
    assert [e["to_status"] for e in detail["events"] if e["kind"] == "status"] == [
        "confirmed",
        "in_production",
        "ready",
        "handed_over",
        "completed",
    ]
    assert admin_client.post(url, json={"status": "cancelled"}).status_code == 409
    assert admin_client.post(url, json={"status": "neexistuje"}).status_code == 422


def test_internal_note_and_filters(admin_client, catalog):
    order = _order(admin_client, catalog)
    r = admin_client.patch(f"/api/admin/orders/{order.id}", json={"internal_note": "Zavolat v pátek"})
    assert r.json()["internal_note"] == "Zavolat v pátek"
    listing = admin_client.get("/api/admin/orders", params={"q": order.number}).json()
    assert listing["total"] == 1
    assert admin_client.get("/api/admin/orders", params={"status": "completed"}).json()["total"] == 0


def test_dashboard_excludes_demo_orders(admin_client, catalog):
    seed_demo_orders(catalog, now=NOW)
    catalog.commit()
    dash = admin_client.get("/api/admin/dashboard").json()
    assert dash["revenue"] == 0
    assert dash["counts"]["demo_orders"] == 4

    order = _order(admin_client, catalog)
    admin_client.post(f"/api/admin/orders/{order.id}/status", json={"status": "confirmed"})
    dash = admin_client.get("/api/admin/dashboard").json()
    assert dash["revenue"] == kc(149)
    assert dash["average_order_value"] == kc(149)
    assert dash["top_products"][0]["name"].startswith("Bubu")
    assert any("Chybí identifikační údaje" in w for w in dash["warnings"])


def test_csv_export(admin_client, catalog):
    order = _order(admin_client, catalog)
    order.customer_note = "=HYPERLINK(\"http://zle\")"
    catalog.commit()
    seed_demo_orders(catalog, now=NOW)
    catalog.commit()
    r = admin_client.get("/api/admin/orders/export.csv")
    assert r.status_code == 200
    assert r.headers["content-type"].startswith("text/csv")
    text = r.content.decode("utf-8")
    assert text.startswith("﻿Číslo objednávky;Datum;Jméno;E-mail;Telefon;Produkty;Varianty;Počet kusů;Celková cena;Předání;Stav;Poznámka")
    assert order.number in text
    assert "DEMO-" not in text  # demo orders excluded by default
    assert "'=HYPERLINK" in text  # formula injection neutralised
    with_demo = admin_client.get("/api/admin/orders/export.csv", params={"demo": "include"}).content.decode()
    assert "DEMO-" in with_demo


def _product_payload(**overrides):
    data = {
        "slug": "kocicka-micka",
        "name": "Micka – kočička",
        "price": kc(159),
        "availability": "made_to_order",
        "placeholder_kind": "generic",
        "placeholder_color": "#F45AB5",
        "variants": [
            {"name": "Růžová", "color_name": "Růžová", "color_hex": "#F45AB5", "size_label": "Standard", "is_default": True},
            {"name": "Černá", "color_name": "Černá", "color_hex": "#222222", "size_label": "Standard"},
        ],
    }
    data.update(overrides)
    return data


def test_product_crud_and_price_history(admin_client, client, catalog, app):
    from datetime import timedelta

    from app.core.deps import get_now

    r = admin_client.post("/api/admin/products", json=_product_payload())
    assert r.status_code == 201, r.text
    pid = r.json()["id"]
    assert len(r.json()["variants"]) == 2
    assert len(r.json()["price_history"]) == 1
    assert client.get("/api/products/kocicka-micka").json()["price"] == kc(159)

    # Duplicate slug.
    assert admin_client.post("/api/admin/products", json=_product_payload()).status_code == 409

    # A few hours later (session still valid): change price + add a sale → history grows, public price follows.
    app.dependency_overrides[get_now] = lambda: NOW + timedelta(hours=6)
    product = admin_client.get(f"/api/admin/products/{pid}").json()
    payload = _product_payload(price=kc(169), sale_price=kc(139))
    payload["variants"] = [{**v, "id": product["variants"][i]["id"]} for i, v in enumerate(payload["variants"])]
    r = admin_client.put(f"/api/admin/products/{pid}", json=payload)
    assert r.status_code == 200, r.text
    assert r.json()["current_price"] == kc(139)
    assert r.json()["sale_starts_at"] is not None
    assert len(r.json()["price_history"]) == 2
    public = client.get("/api/products/kocicka-micka").json()
    assert public["price"] == kc(139) and public["sale_active"]
    assert public["reference_price"] == kc(159)

    # Saving without price change doesn't add history.
    payload["sale_starts_at"] = r.json()["sale_starts_at"]
    r = admin_client.put(f"/api/admin/products/{pid}", json=payload)
    assert len(r.json()["price_history"]) == 2

    # Invalid sale.
    bad = _product_payload(price=kc(100), sale_price=kc(120))
    assert admin_client.put(f"/api/admin/products/{pid}", json=bad).status_code == 422

    # Archive hides it from the shop.
    assert admin_client.post(f"/api/admin/products/{pid}/archive").status_code == 200
    assert client.get("/api/products/kocicka-micka").status_code == 404
    # Delete works when not referenced by orders.
    assert admin_client.delete(f"/api/admin/products/{pid}").status_code == 204


def test_product_in_orders_can_only_be_archived(admin_client, catalog):
    order = _order(admin_client, catalog)
    pid = next(i.product_id for i in order.items if i.kind == "product")
    r = admin_client.delete(f"/api/admin/products/{pid}")
    assert r.status_code == 409
    assert catalog.get(Product, pid) is not None


def test_availability_change_reflects_in_shop(admin_client, client, catalog):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    data = admin_client.get(f"/api/admin/products/{bubu.id}").json()
    payload = {k: data[k] for k in (
        "slug", "name", "short_description", "description", "story", "category_id", "character_id",
        "collector_number", "price", "sale_price", "sale_starts_at", "sale_ends_at", "production_days_min",
        "production_days_max", "max_per_order", "dimensions", "material", "production_info", "safety_info",
        "placeholder_kind", "placeholder_color", "status", "is_featured", "is_demo", "sort_order",
        "recommended_ids", "accessory_ids",
    )}
    payload["availability"] = "unavailable"
    payload["variants"] = [
        {k: v[k] for k in ("id", "name", "color_name", "color_hex", "size_label", "price_delta", "sku", "is_default", "is_active", "sort_order")}
        | {"availability": None}
        for v in data["variants"]
    ]
    r = admin_client.put(f"/api/admin/products/{bubu.id}", json=payload)
    assert r.status_code == 200, r.text
    assert client.get("/api/products/bubu-kouzelna-opicka").json()["availability"] == "unavailable"
    r = client.post("/api/orders", json=order_payload([product_line(bubu)]))
    assert r.status_code == 409


def _png(size=(40, 30)) -> bytes:
    buf = io.BytesIO()
    Image.new("RGB", size, (84, 33, 166)).save(buf, "PNG")
    return buf.getvalue()


def test_image_upload_is_reencoded(admin_client, catalog, tmp_path):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    r = admin_client.post(
        f"/api/admin/products/{bubu.id}/media",
        files={"file": ("bubu.png", _png(), "image/png")},
        data={"alt": "Bubu na poličce"},
    )
    assert r.status_code == 201, r.text
    media = r.json()
    assert media["url"].startswith("/media/products/") and media["url"].endswith(".webp")
    assert (media["width"], media["height"]) == (40, 30)
    stored = admin_client.get(media["url"])
    assert stored.status_code == 200
    assert client_image_is_primary(admin_client, media["url"])

    assert admin_client.delete(f"/api/admin/products/{bubu.id}/media/{media['id']}").status_code == 204
    assert admin_client.get(media["url"]).status_code == 404


def client_image_is_primary(c, url):
    return c.get("/api/products/bubu-kouzelna-opicka").json()["image"]["url"] == url


@pytest.mark.parametrize(
    ("payload", "ctype", "status"),
    [
        (b"<?php echo 'x'; ?>", "image/png", 415),
        (b"GIF89a" + b"\x00" * 20, "image/gif", 415),
        (b"not a video", "video/mp4", 415),
    ],
)
def test_upload_rejects_invalid_files(admin_client, catalog, payload, ctype, status):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    r = admin_client.post(f"/api/admin/products/{bubu.id}/media", files={"file": ("x", payload, ctype)})
    assert r.status_code == status


def test_upload_size_limit(admin_client, catalog, monkeypatch):
    monkeypatch.setenv("MAX_UPLOAD_MB", "1")
    from app.core import config

    config.get_settings.cache_clear()
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    big = b"\x89PNG\r\n\x1a\n" + b"0" * (1024 * 1024 + 10)
    r = admin_client.post(f"/api/admin/products/{bubu.id}/media", files={"file": ("big.png", big, "image/png")})
    assert r.status_code == 413


def test_media_link_only_allows_safe_urls(admin_client, catalog):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    url = f"/api/admin/products/{bubu.id}/media/link"
    assert admin_client.post(url, json={"url": "javascript:alert(1)"}).status_code == 422
    r = admin_client.post(url, json={"url": "/images/products/bubu-1.webp", "alt": "Bubu"})
    assert r.status_code == 201


def test_marketing_admin(admin_client, client, catalog):
    upsells = admin_client.get("/api/admin/upsells").json()
    u = upsells[0]
    u["price"] = kc(45)
    u["headline"] = "Přidej malého kamaráda za 45 Kč."
    r = admin_client.put(f"/api/admin/upsells/{u['id']}", json={k: v for k, v in u.items() if k != "id"})
    assert r.status_code == 200
    assert client.get("/api/products/drako-maly-dracek").json()["upsells"][0]["price"] == kc(45)

    gifts = admin_client.get("/api/admin/gifts").json()
    g = gifts[0] | {"threshold": kc(500)}
    assert admin_client.put(f"/api/admin/gifts/{g['id']}", json={k: v for k, v in g.items() if k != "id"}).status_code == 200
    assert client.get("/api/gifts").json()[0]["threshold"] == kc(500)

    bundles = admin_client.get("/api/admin/bundles").json()
    b = bundles[0] | {"price": kc(259)}
    assert admin_client.put(f"/api/admin/bundles/{b['id']}", json={k: v for k, v in b.items() if k != "id"}).status_code == 200
    assert client.get("/api/bundles/balicek-2").json()["price"] == kc(259)


def test_characters_admin(admin_client, client, catalog):
    chars = admin_client.get("/api/admin/characters").json()
    bubu = next(c for c in chars if c["slug"] == "bubu")
    bubu["story"] = "Nový příběh."
    r = admin_client.put(f"/api/admin/characters/{bubu['id']}", json={k: v for k, v in bubu.items() if k != "id"})
    assert r.status_code == 200
    assert client.get("/api/characters/bubu").json()["story"] == "Nový příběh."


def test_settings_and_public_settings(admin_client, client, catalog):
    r = admin_client.put("/api/admin/settings", json={"operator_name": "Jan Novák", "bank_account": "123/0100"})
    assert r.status_code == 200
    public = client.get("/api/settings/public").json()
    assert public["operator_name"] == "Jan Novák"
    assert "bank_account" not in public
    assert admin_client.put("/api/admin/settings", json={"neznamy": 1}).status_code == 422


LEGAL_TEXTS = {
    "terms_effective_date": "1. 1. 2027",
    "vat_payer": "no",
    "contract_formation": "on_confirmation",
    "payment_due": "7 dní od potvrzení objednávky",
    "product_safety_statement": "Výsledek posouzení.",
    "retention_orders": "10 let",
    "retention_messages": "1 rok",
    "processor_hosting": "Hosting s.r.o.",
    "processor_email": "Mail s.r.o.",
    "third_country_transfers": "Údaje nepředáváme mimo EU.",
}


def test_legal_texts_are_editable_and_public(admin_client, client, catalog):
    data = {**LEGAL_TEXTS, "terms_extra": "Další ustanovení.", "returns_address": "Ulice 1, Praha",
            "complaints_extra": "Postup.", "about_story": "Odstavec 1.\n\nOdstavec 2."}
    r = admin_client.put("/api/admin/settings", json=data)
    assert r.status_code == 200
    public = client.get("/api/settings/public").json()
    for key, value in data.items():
        assert public[key] == value


def test_choice_settings_reject_unknown_values(admin_client, catalog):
    assert admin_client.put("/api/admin/settings", json={"vat_payer": "mozna"}).status_code == 422
    assert admin_client.put("/api/admin/settings", json={"contract_formation": "hned"}).status_code == 422
    assert admin_client.put("/api/admin/settings", json={"vat_payer": "yes"}).status_code == 200
    assert admin_client.put("/api/admin/settings", json={"vat_payer": ""}).status_code == 200


def test_dashboard_warns_about_missing_legal_texts(admin_client, catalog):
    def legal_warnings():
        warnings = admin_client.get("/api/admin/dashboard").json()["warnings"]
        return [w for w in warnings if w.startswith("Právní texty") or "O nás" in w]

    before = legal_warnings()
    assert len(before) == 2 and "datum účinnosti" in before[0]
    admin_client.put("/api/admin/settings", json={**LEGAL_TEXTS, "payment_due": "   "})
    after = legal_warnings()
    assert after[0] == "Právní texty mají nevyplněná pole: splatnost."
    admin_client.put("/api/admin/settings", json={"payment_due": "7 dní", "about_story": "Příběh."})
    assert legal_warnings() == []


def test_customer_anonymization(admin_client, catalog):
    order = _order(admin_client, catalog)
    customers = admin_client.get("/api/admin/customers").json()
    assert customers[0]["email"] == "jana@example.com" and customers[0]["order_count"] == 1
    r = admin_client.post(f"/api/admin/customers/{customers[0]['id']}/anonymize")
    assert r.status_code == 200
    catalog.expire_all()
    stored = catalog.get(Order, order.id)
    assert stored.email.endswith("@example.invalid") and stored.last_name == ""


def test_price_history_is_kept_for_seeded_products(catalog):
    assert catalog.scalar(select(PriceHistory.id)) is not None
