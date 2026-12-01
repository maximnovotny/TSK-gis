"""Post-commit side effects for orders and contact messages.

Every function opens its own DB session (they run as background tasks after
the HTTP response) and never raises: an order is already safely stored.
"""

from __future__ import annotations

import logging
from urllib.parse import urlparse

from sqlalchemy.orm import Session

from app.content.models import ContactMessage
from app.core.config import get_settings
from app.core.db import session_factory
from app.notifications.email import get_backend, render
from app.notifications.models import EmailLog
from app.notifications.sheets import get_exporter
from app.orders.export import order_row
from app.orders.models import DELIVERY_METHODS, PAYMENT_METHODS, Order
from app.orders.numbering import variable_symbol
from app.orders.service import items_tree, load_order
from app.settings import service as settings_service

log = logging.getLogger("figulici.notifications")


def _operator_email(db: Session) -> str | None:
    return settings_service.get(db, "operator_notification_email") or get_settings().operator_notification_email


def _context(db: Session, order: Order, subject: str) -> dict:
    s = get_settings()
    site = s.site_url.rstrip("/")
    days = [
        (it.product_id) for it in order.items if it.kind in ("product", "bundle_component")
    ]
    production = ""
    if days:
        from app.catalog.models import Product

        maxima = [
            p.production_days_max
            for pid in set(days)
            if pid and (p := db.get(Product, pid)) is not None and p.production_days_max
        ]
        if maxima:
            production = f"do {max(maxima)} dnů"
    return {
        "subject": subject,
        "order": order,
        "items": items_tree(order),
        "delivery_label": DELIVERY_METHODS.get(order.delivery_method, ""),
        "payment_label": PAYMENT_METHODS.get(order.payment_method, ""),
        "status_url": f"{site}/poptavka/{order.public_token}"
        if order.kind == "inquiry"
        else f"{site}/objednavka/stav/{order.public_token}",
        "terms_url": f"{site}/obchodni-podminky",
        "admin_url": f"{site}/admin/objednavky/{order.id}",
        "site_url": site,
        "site_host": urlparse(site).netloc or site,
        "op": settings_service.get_all(db),
        "vs": variable_symbol(order.number),
        "production": production,
    }


def _send(db: Session, template: str, subject: str, to: str | None, ctx: dict, order_id: int | None, recipient: str) -> str:
    if not to:
        db.add(EmailLog(order_id=order_id, template=template, recipient_type=recipient, status="skipped", error="no recipient configured"))
        return "skipped"
    try:
        mail = render(template, subject, to, {**ctx, "subject": subject})
        get_backend().send(mail)
    except Exception as exc:  # noqa: BLE001 - never break the order flow
        # Only the exception type goes to logs – no addresses, no content.
        log.warning("email %s for order_id=%s failed: %s", template, order_id, type(exc).__name__)
        db.add(EmailLog(order_id=order_id, template=template, recipient_type=recipient, status="failed", error=type(exc).__name__[:300]))
        return "failed"
    db.add(EmailLog(order_id=order_id, template=template, recipient_type=recipient, status="sent"))
    return "sent"


def process_new_order(order_id: int, export_sheets: bool = True) -> None:
    db = session_factory()()
    try:
        order = load_order(db, id=order_id)
        if order is None:
            return
        if order.kind == "order":
            customer_subject = f"Figulíci – potvrzení objednávky {order.number}"
            operator_subject = "Nová objednávka Figulíci"
        else:
            customer_subject = f"Figulíci – přijali jsme tvou poptávku {order.number}"
            operator_subject = "Nová poptávka Figulíci"
        ctx = _context(db, order, customer_subject)
        order.customer_email_status = _send(db, "order_customer", customer_subject, order.email, ctx, order.id, "customer")
        order.operator_email_status = _send(
            db, "order_operator", operator_subject, _operator_email(db), ctx, order.id, "operator"
        )
        exporter = get_exporter() if export_sheets else None
        if not export_sheets:
            pass
        elif exporter is None:
            order.sheets_status = "disabled"
        else:
            try:
                exporter.append_rows([order_row(order)])
                order.sheets_status = "sent"
            except Exception as exc:  # noqa: BLE001
                log.warning("sheets export for order_id=%s failed: %s", order.id, type(exc).__name__)
                order.sheets_status = "failed"
        db.commit()
    except Exception:  # noqa: BLE001
        log.exception("post-order processing failed for order_id=%s", order_id)
        db.rollback()
    finally:
        db.close()


def process_offer_sent(order_id: int) -> None:
    db = session_factory()()
    try:
        order = load_order(db, id=order_id)
        if order is None:
            return
        subject = f"Figulíci – konečná nabídka k poptávce {order.number}"
        _send(db, "offer_customer", subject, order.email, _context(db, order, subject), order.id, "customer")
        db.commit()
    finally:
        db.close()


def process_offer_accepted(order_id: int) -> None:
    db = session_factory()()
    try:
        order = load_order(db, id=order_id)
        if order is None:
            return
        subject = f"Figulíci – potvrzení objednávky {order.number}"
        ctx = _context(db, order, subject)
        _send(db, "offer_accepted_customer", subject, order.email, ctx, order.id, "customer")
        _send(db, "offer_accepted_operator", f"Zákazník přijal nabídku {order.number}", _operator_email(db), ctx, order.id, "operator")
        db.commit()
    finally:
        db.close()


def process_contact_message(message_id: int) -> None:
    db = session_factory()()
    try:
        message = db.get(ContactMessage, message_id)
        if message is None:
            return
        s = get_settings()
        ctx = {
            "message": message,
            "site_url": s.site_url,
            "site_host": urlparse(s.site_url).netloc,
            "op": settings_service.get_all(db),
        }
        to = _operator_email(db)
        subject = "Figulíci – nová zpráva z webu"
        if to:
            try:
                get_backend().send(render("contact_operator", subject, to, {**ctx, "subject": subject}, reply_to=message.email))
            except Exception as exc:  # noqa: BLE001
                log.warning("contact email failed: %s", type(exc).__name__)
        db.commit()
    finally:
        db.close()
