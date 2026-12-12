"""Admin: dashboard, operator settings, customers, contact messages."""

from __future__ import annotations

from datetime import datetime
from typing import Any

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel
from sqlalchemy import func, select

from app.admin.deps import Admin
from app.catalog.models import Product
from app.content.models import ContactMessage, NewsletterSubscriber
from app.core.config import get_settings
from app.core.deps import DbSession, Now
from app.customers.models import Customer
from app.orders.models import ORDER_STATUS_LABELS, REVENUE_STATUSES, Order, OrderEvent, OrderItem
from app.settings import service as settings_service

router = APIRouter(prefix="/api/admin", tags=["Administrace – přehled a nastavení"])


@router.get("/dashboard")
def dashboard(ctx: Admin, db: DbSession, now: Now) -> dict[str, Any]:
    real = Order.is_demo.is_(False)

    def count(*where) -> int:
        return db.scalar(select(func.count(Order.id)).where(real, *where)) or 0

    revenue_where = (real, Order.status.in_(REVENUE_STATUSES), Order.total_halere.is_not(None))
    revenue = db.scalar(select(func.coalesce(func.sum(Order.total_halere), 0)).where(*revenue_where)) or 0
    revenue_orders = db.scalar(select(func.count(Order.id)).where(*revenue_where)) or 0

    top = db.execute(
        select(OrderItem.name, func.sum(OrderItem.quantity).label("qty"))
        .join(Order, Order.id == OrderItem.order_id)
        .where(
            real,
            Order.status.in_(REVENUE_STATUSES),
            OrderItem.kind.in_(("product", "bundle_component", "upsell")),
        )
        .group_by(OrderItem.name)
        .order_by(func.sum(OrderItem.quantity).desc())
        .limit(5)
    ).all()
    recent = db.scalars(select(Order).order_by(Order.created_at.desc()).limit(8)).all()

    settings = settings_service.get_all(db)
    app_settings = get_settings()
    warnings: list[str] = []
    missing = [
        label
        for key, label in (
            ("operator_name", "název provozovatele"),
            ("operator_ico", "IČO"),
            ("operator_address", "adresa"),
            ("contact_email", "kontaktní e-mail"),
        )
        if not settings.get(key)
    ]
    if missing:
        warnings.append("Chybí identifikační údaje provozovatele: " + ", ".join(missing) + ".")
    missing_legal = settings_service.missing_legal(settings)
    if missing_legal:
        warnings.append("Právní texty mají nevyplněná pole: " + ", ".join(missing_legal) + ".")
    if not settings.get("legal_pages_reviewed"):
        warnings.append("Právní stránky jsou pracovní šablony – nech je zkontrolovat a pak to potvrď v Nastavení.")
    if not str(settings.get("about_story") or "").strip():
        warnings.append("Chybí text stránky O nás (příběh značky).")
    demo_products = db.scalar(
        select(func.count(Product.id)).where(Product.is_demo.is_(True), Product.status == "active")
    ) or 0
    if demo_products:
        warnings.append(f"V nabídce je {demo_products} ukázkových (demo) produktů.")
    if app_settings.email_backend != "smtp":
        warnings.append("E-maily se neodesílají skutečně (EMAIL_BACKEND není smtp).")
    if not (settings.get("operator_notification_email") or app_settings.operator_notification_email):
        warnings.append("Není nastaven e-mail pro upozornění na nové objednávky.")

    return {
        "counts": {
            "new": count(Order.status.in_(("new", "awaiting_confirmation"))),
            "in_production": count(Order.status == "in_production"),
            "ready": count(Order.status == "ready"),
            "completed": count(Order.status == "completed"),
            "open_inquiries": count(Order.kind == "inquiry", Order.inquiry_status.in_(("new", "offer_sent"))),
            "demo_orders": db.scalar(select(func.count(Order.id)).where(Order.is_demo.is_(True))) or 0,
        },
        "revenue": revenue,
        "revenue_orders": revenue_orders,
        "average_order_value": revenue // revenue_orders if revenue_orders else 0,
        "top_products": [{"name": n, "quantity": int(q)} for n, q in top],
        "recent_orders": [
            {
                "id": o.id,
                "number": o.number,
                "kind": o.kind,
                "status": o.status,
                "status_label": ORDER_STATUS_LABELS[o.status],
                "customer_name": o.customer_name,
                "total": o.total_halere,
                "items_total": o.items_total_halere,
                "is_demo": o.is_demo,
                "created_at": o.created_at,
            }
            for o in recent
        ],
        "warnings": warnings,
        "integrations": {
            "email_backend": app_settings.email_backend,
            "google_sheets": app_settings.sheets_enabled,
            "environment": app_settings.environment,
        },
    }


@router.get("/settings")
def get_site_settings(ctx: Admin, db: DbSession) -> dict[str, Any]:
    return settings_service.get_all(db)


@router.put("/settings")
def put_site_settings(data: dict[str, Any], ctx: Admin, db: DbSession) -> dict[str, Any]:
    unknown = set(data) - set(settings_service.DEFAULTS)
    if unknown:
        raise HTTPException(422, f"Neznámá nastavení: {', '.join(sorted(unknown))}")
    for key, value in data.items():
        if isinstance(value, str) and len(value) > 5000:
            raise HTTPException(422, f"Hodnota {key} je příliš dlouhá.")
        allowed = settings_service.CHOICES.get(key)
        if allowed is not None and (value or "") not in allowed:
            raise HTTPException(422, f"Neplatná hodnota {key}: povoleno {', '.join(repr(a) for a in allowed)}.")
    values = settings_service.update(db, data)
    db.commit()
    return values


class CustomerRowOut(BaseModel):
    id: int
    email: str
    first_name: str
    last_name: str
    phone: str | None
    order_count: int
    created_at: datetime
    anonymized_at: datetime | None


@router.get("/customers", response_model=list[CustomerRowOut])
def customers(ctx: Admin, db: DbSession, q: str | None = None) -> list[CustomerRowOut]:
    counts = dict(db.execute(select(Order.customer_id, func.count(Order.id)).group_by(Order.customer_id)).all())
    stmt = select(Customer).order_by(Customer.created_at.desc())
    if q:
        like = f"%{q.strip()}%"
        stmt = stmt.where(Customer.email.ilike(like) | Customer.last_name.ilike(like))
    return [
        CustomerRowOut(
            id=c.id,
            email=c.email,
            first_name=c.first_name,
            last_name=c.last_name,
            phone=c.phone,
            order_count=counts.get(c.id, 0),
            created_at=c.created_at,
            anonymized_at=c.anonymized_at,
        )
        for c in db.scalars(stmt.limit(500))
    ]


@router.post("/customers/{customer_id}/anonymize", response_model=CustomerRowOut)
def anonymize(customer_id: int, ctx: Admin, db: DbSession, now: Now) -> CustomerRowOut:
    """GDPR erasure request: replaces personal data in the customer and their orders.

    Před použitím ověř, zda údaje nemusíš uchovat kvůli účetnictví nebo reklamacím.
    """
    c = db.get(Customer, customer_id)
    if c is None:
        raise HTTPException(404, "Zákazník nebyl nalezen.")
    placeholder = f"anonymizovano-{c.id}@example.invalid"
    for o in db.scalars(select(Order).where(Order.customer_id == c.id)):
        o.first_name, o.last_name, o.email, o.phone = "Anonymizováno", "", placeholder, None
        o.customer_note = ""
        o.events.append(OrderEvent(kind="note", message="Osobní údaje anonymizovány.", actor=ctx.actor, created_at=now))
    c.first_name, c.last_name, c.email, c.phone = "Anonymizováno", "", placeholder, None
    c.anonymized_at = now
    db.commit()
    return CustomerRowOut(
        id=c.id,
        email=c.email,
        first_name=c.first_name,
        last_name=c.last_name,
        phone=c.phone,
        order_count=db.scalar(select(func.count(Order.id)).where(Order.customer_id == c.id)) or 0,
        created_at=c.created_at,
        anonymized_at=c.anonymized_at,
    )


@router.get("/messages")
def messages(ctx: Admin, db: DbSession) -> list[dict[str, Any]]:
    rows = db.scalars(select(ContactMessage).order_by(ContactMessage.created_at.desc()).limit(200))
    return [
        {
            "id": m.id,
            "name": m.name,
            "email": m.email,
            "subject": m.subject,
            "message": m.message,
            "is_handled": m.is_handled,
            "created_at": m.created_at,
        }
        for m in rows
    ]


@router.post("/messages/{message_id}/handled")
def message_handled(message_id: int, ctx: Admin, db: DbSession) -> dict[str, bool]:
    m = db.get(ContactMessage, message_id)
    if m is None:
        raise HTTPException(404, "Zpráva nebyla nalezena.")
    m.is_handled = True
    db.commit()
    return {"ok": True}


@router.get("/newsletter")
def newsletter(ctx: Admin, db: DbSession) -> list[dict[str, Any]]:
    return [
        {"email": s.email, "consent_at": s.consent_at, "unsubscribed_at": s.unsubscribed_at}
        for s in db.scalars(select(NewsletterSubscriber).order_by(NewsletterSubscriber.consent_at.desc()))
    ]
