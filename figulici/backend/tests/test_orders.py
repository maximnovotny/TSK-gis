"""Order and inquiry creation, validation, numbering and e-mails."""

from __future__ import annotations

import re
import threading
from datetime import timedelta

from sqlalchemy import select

from app.core.db import session_factory
from app.core.money import kc
from app.notifications.models import EmailLog
from app.orders.models import Order, OrderItem
from app.orders.numbering import next_order_number, variable_symbol
from tests.conftest import NOW, order_payload, product_line, products_by_slug


def test_create_binding_order(client, catalog, mailer):
    p = products_by_slug(catalog)
    lines = [
        product_line(p["bubu-kouzelna-opicka"], 2),
        product_line(p["drako-maly-dracek"]),
        {"type": "upsell", "id": "u1", "upsell_id": 1, "quantity": 1},
    ]
    r = client.post("/api/orders", json=order_payload(lines, note="Předání v Brně"))
    assert r.status_code == 201, r.text
    body = r.json()
    assert re.fullmatch(r"FIG-2026-\d{6}", body["number"])
    assert body["number"] == "FIG-2026-000001"
    assert body["kind"] == "order"
    assert body["items_total"] == kc(149 * 2 + 179 + 49)
    assert body["total"] == body["items_total"]  # personal hand-over is free

    order = catalog.scalar(select(Order).where(Order.number == body["number"]))
    assert order.status == "new"
    assert order.terms_accepted_at is not None
    kinds = sorted(i.kind for i in order.items)
    assert kinds == ["gift", "product", "product", "upsell"]  # 526 Kč ≥ 399 Kč → gift
    gift = next(i for i in order.items if i.kind == "gift")
    assert gift.line_total_halere == 0

    # E-mails: customer + operator, with the required subjects.
    assert f"Figulíci – potvrzení objednávky {body['number']}" in mailer.subjects()
    assert "Nová objednávka Figulíci" in mailer.subjects()
    customer_mail = next(m for m in mailer.sent if m.to == "jana@example.com")
    assert body["number"] in customer_mail.text and "Bubu" in customer_mail.html
    catalog.expire_all()
    assert catalog.get(Order, order.id).customer_email_status == "sent"

    # Public status page by token.
    r = client.get(f"/api/orders/public/{body['public_token']}")
    assert r.status_code == 200
    assert r.json()["status_label"] == "Nová"
    assert "email" not in r.json()


def test_order_numbers_increment(client, catalog):
    p = products_by_slug(catalog)
    numbers = [
        client.post("/api/orders", json=order_payload([product_line(p["axi-axolotl"])])).json()["number"]
        for _ in range(3)
    ]
    assert numbers == ["FIG-2026-000001", "FIG-2026-000002", "FIG-2026-000003"]
    assert variable_symbol(numbers[2]) == "2026000003"


def test_order_numbering_is_duplicate_safe_under_concurrency(catalog):
    results: list[str] = []
    errors: list[Exception] = []

    def worker():
        db = session_factory()()
        try:
            for _ in range(10):
                results.append(next_order_number(db, 2026))
                db.commit()
        except Exception as exc:  # noqa: BLE001
            errors.append(exc)
        finally:
            db.close()

    threads = [threading.Thread(target=worker) for _ in range(5)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    assert not errors
    assert len(results) == 50
    assert len(set(results)) == 50


def test_bundle_order_snapshots_components(client, catalog):
    p = products_by_slug(catalog)
    bundle = {
        "type": "bundle",
        "id": "b",
        "bundle_id": 1,
        "items": [
            {"product_id": p["bubu-kouzelna-opicka"].id, "variant_id": None},
            {"product_id": p["zelu-zelena-opicka"].id, "variant_id": p["zelu-zelena-opicka"].variants[0].id},
        ],
        "quantity": 1,
    }
    # Bubu has two variants → variant must be chosen.
    r = client.post("/api/orders", json=order_payload([bundle]))
    assert r.status_code == 409
    assert r.json()["code"] == "cart_invalid"

    bundle["items"][0]["variant_id"] = p["bubu-kouzelna-opicka"].variants[0].id
    r = client.post("/api/orders", json=order_payload([bundle]))
    assert r.status_code == 201, r.text
    assert r.json()["items_total"] == kc(269 + 20)
    order = catalog.scalar(select(Order).where(Order.number == r.json()["number"]))
    parent = next(i for i in order.items if i.kind == "bundle")
    children = [i for i in order.items if i.kind == "bundle_component"]
    assert len(children) == 2 and all(c.parent_id == parent.id for c in children)
    assert sorted(c.surcharge_halere for c in children) == [0, kc(20)]


def test_validation_errors(client, catalog):
    p = products_by_slug(catalog)
    lines = [product_line(p["bubu-kouzelna-opicka"])]

    bad_email = order_payload(lines)
    bad_email["customer"]["email"] = "neni-email"
    r = client.post("/api/orders", json=bad_email)
    assert r.status_code == 422
    assert any(e["field"] == "customer.email" for e in r.json()["errors"])

    no_name = order_payload(lines)
    no_name["customer"]["first_name"] = "  "
    assert client.post("/api/orders", json=no_name).status_code == 422

    bad_phone = order_payload(lines)
    bad_phone["customer"]["phone"] = "abc"
    assert client.post("/api/orders", json=bad_phone).status_code == 422

    no_terms = client.post("/api/orders", json=order_payload(lines, accept_terms=False))
    assert no_terms.status_code == 422
    assert no_terms.json()["errors"][0]["field"] == "accept_terms"

    empty = client.post("/api/orders", json=order_payload([]))
    assert empty.status_code == 422

    assert catalog.scalar(select(Order.id)) is None


def test_mode_must_match_delivery(client, catalog):
    p = products_by_slug(catalog)
    lines = [product_line(p["bubu-kouzelna-opicka"])]
    # Shipping price unknown → a binding order is not allowed.
    r = client.post("/api/orders", json=order_payload(lines, delivery_method="shipping_arranged", payment_method="bank_transfer"))
    assert r.status_code == 422
    assert any(e["field"] == "mode" for e in r.json()["errors"])
    # Personal hand-over cannot be sent as an inquiry.
    r = client.post("/api/orders", json=order_payload(lines, mode="inquiry"))
    assert r.status_code == 422


def test_inquiry_requires_phone_and_bank_transfer(client, catalog):
    p = products_by_slug(catalog)
    payload = order_payload(
        [product_line(p["bubu-kouzelna-opicka"])],
        mode="inquiry",
        delivery_method="shipping_arranged",
        payment_method="cash_on_handover",
        accept_terms=False,
    )
    r = client.post("/api/orders", json=payload)
    assert r.status_code == 422
    fields = {e["field"] for e in r.json()["errors"]}
    assert {"customer.phone", "payment_method"} <= fields


def test_unavailable_product_is_rejected(client, catalog):
    p = products_by_slug(catalog)
    rexi = p["rexi-dinosaurus"]
    orange = next(v for v in rexi.variants if v.color_name == "Oranžová")
    r = client.post("/api/orders", json=order_payload([product_line(rexi, variant_id=orange.id)]))
    assert r.status_code == 409
    body = r.json()
    assert body["code"] == "cart_invalid"
    assert body["errors"][0]["errors"][0]["code"] == "variant_unavailable"
    assert catalog.scalar(select(Order.id)) is None


def test_price_changed_is_detected(client, catalog):
    p = products_by_slug(catalog)
    lines = [product_line(p["bubu-kouzelna-opicka"])]
    r = client.post("/api/orders", json=order_payload(lines, expected_total=kc(100)))
    assert r.status_code == 409
    assert r.json()["code"] == "price_changed"
    assert r.json()["errors"][0]["items_total"] == kc(149)
    r = client.post("/api/orders", json=order_payload(lines, expected_total=kc(149)))
    assert r.status_code == 201


def test_honeypot_blocks_bots(client, catalog):
    p = products_by_slug(catalog)
    r = client.post("/api/orders", json=order_payload([product_line(p["bubu-kouzelna-opicka"])], website="http://spam"))
    assert r.status_code == 400
    assert catalog.scalar(select(Order.id)) is None


def test_order_is_saved_when_email_fails(client, catalog, mailer):
    mailer.fail = True
    p = products_by_slug(catalog)
    r = client.post("/api/orders", json=order_payload([product_line(p["bubu-kouzelna-opicka"])]))
    assert r.status_code == 201
    order = catalog.scalar(select(Order).where(Order.number == r.json()["number"]))
    catalog.refresh(order)
    assert order.customer_email_status == "failed"
    logs = catalog.scalars(select(EmailLog).where(EmailLog.order_id == order.id)).all()
    assert {lg.status for lg in logs} == {"failed"}
    # The log never contains the address or content.
    assert all("@" not in lg.error for lg in logs)


def test_orders_can_be_disabled(admin_client, catalog):
    admin_client.put("/api/admin/settings", json={"orders_enabled": False})
    p = products_by_slug(catalog)
    r = admin_client.post("/api/orders", json=order_payload([product_line(p["bubu-kouzelna-opicka"])]))
    assert r.status_code == 503


def _inquiry(client, catalog):
    p = products_by_slug(catalog)
    payload = order_payload(
        [product_line(p["drako-maly-dracek"])],
        mode="inquiry",
        delivery_method="shipping_arranged",
        payment_method="bank_transfer",
        accept_terms=False,
    )
    payload["customer"]["phone"] = "+420 777 123 456"
    r = client.post("/api/orders", json=payload)
    assert r.status_code == 201, r.text
    return r.json()


def test_inquiry_offer_and_acceptance(admin_client, catalog, mailer):
    created = _inquiry(admin_client, catalog)
    assert created["kind"] == "inquiry"
    assert created["total"] is None
    assert "Nová poptávka Figulíci" in mailer.subjects()
    order = catalog.scalar(select(Order).where(Order.number == created["number"]))

    # Not acceptable before an offer exists.
    token = created["public_token"]
    r = admin_client.post(f"/api/orders/public/{token}/accept", json={"accept_terms": True})
    assert r.status_code == 409

    # Cannot move to production before acceptance.
    r = admin_client.post(f"/api/admin/orders/{order.id}/status", json={"status": "confirmed"})
    assert r.status_code == 409

    r = admin_client.post(f"/api/admin/orders/{order.id}/offer", json={"shipping": kc(89), "note": "Zásilkovna"})
    assert r.status_code == 200, r.text
    assert r.json()["offer_total"] == kc(179 + 89)
    assert any("konečná nabídka" in s for s in mailer.subjects())

    view = admin_client.get(f"/api/orders/public/{token}").json()
    assert view["can_accept_offer"] and view["total"] is None

    r = admin_client.post(f"/api/orders/public/{token}/accept", json={"accept_terms": False})
    assert r.status_code == 422

    r = admin_client.post(f"/api/orders/public/{token}/accept", json={"accept_terms": True})
    assert r.status_code == 200
    view = r.json()
    assert view["inquiry_status"] == "accepted"
    assert view["status"] == "confirmed"
    assert view["total"] == kc(268)
    assert view["offer_accepted_at"] is not None
    assert view["can_accept_offer"] is False
    catalog.expire_all()
    stored = catalog.get(Order, order.id)
    assert stored.offer_accepted_at is not None and stored.terms_accepted_at is not None


def test_inquiry_decline_and_expired_offer(admin_client, catalog, app):
    from app.core.deps import get_now

    created = _inquiry(admin_client, catalog)
    order = catalog.scalar(select(Order).where(Order.number == created["number"]))
    admin_client.post(f"/api/admin/orders/{order.id}/offer", json={"shipping": kc(99)})

    app.dependency_overrides[get_now] = lambda: NOW + timedelta(days=30)
    r = admin_client.post(f"/api/orders/public/{created['public_token']}/accept", json={"accept_terms": True})
    assert r.status_code == 409
    app.dependency_overrides[get_now] = lambda: NOW

    r = admin_client.post(f"/api/orders/public/{created['public_token']}/decline")
    assert r.status_code == 200
    assert r.json()["inquiry_status"] == "declined"
    assert r.json()["status"] == "cancelled"


def test_unknown_token_is_404(client, catalog):
    assert client.get("/api/orders/public/neexistujici-token-xyz-123").status_code == 404
    assert client.get("/api/orders/public/kratky").status_code == 404


def test_demo_orders_use_separate_series(catalog):
    from app.seed import seed_demo_orders

    created = seed_demo_orders(catalog, now=NOW)
    catalog.commit()
    assert created == 4
    numbers = catalog.scalars(select(Order.number)).all()
    assert all(n.startswith("DEMO-2026-") for n in numbers)
    assert catalog.scalar(select(OrderItem.id)) is not None


def test_contact_form(client, mailer):
    r = client.post(
        "/api/contact",
        json={"name": "Petr", "email": "petr@example.com", "subject": "Dotaz", "message": "Máte i modrou opičku?"},
    )
    assert r.status_code == 201
    assert any("nová zpráva" in s for s in mailer.subjects())
    r = client.post("/api/contact", json={"name": "Bot", "email": "b@example.com", "message": "spam spam", "website": "x"})
    assert r.status_code == 400


def test_newsletter_disabled_by_default(client):
    r = client.post("/api/newsletter", json={"email": "a@example.com", "consent": True})
    assert r.status_code == 409


def test_newsletter_requires_explicit_consent(admin_client):
    admin_client.put("/api/admin/settings", json={"newsletter_enabled": True})
    r = admin_client.post("/api/newsletter", json={"email": "a@example.com", "consent": False})
    assert r.status_code == 422
    r = admin_client.post("/api/newsletter", json={"email": "a@example.com", "consent": True})
    assert r.status_code == 201
