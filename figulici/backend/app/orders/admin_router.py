"""Admin: order list, detail, status changes, notes, offers, CSV export."""

from __future__ import annotations

from datetime import UTC, datetime
from typing import Literal

from fastapi import APIRouter, BackgroundTasks, HTTPException, Query
from fastapi.responses import Response
from sqlalchemy import func, or_, select
from sqlalchemy.orm import selectinload

from app.admin.deps import Admin
from app.admin.schemas import (
    EmailLogOut,
    OfferIn,
    OrderEventOut,
    OrderListOut,
    OrderPatchIn,
    OrderRowOut,
    StatusChangeIn,
)
from app.core.deps import DbSession, Now
from app.notifications import service as notify
from app.notifications.models import EmailLog
from app.orders import service
from app.orders.export import orders_csv
from app.orders.models import (
    DELIVERY_METHODS,
    INQUIRY_STATUS_LABELS,
    ORDER_STATUS_LABELS,
    PAYMENT_METHODS,
    Order,
    OrderEvent,
)
from app.orders.schemas import OrderItemOut

router = APIRouter(prefix="/api/admin/orders", tags=["Administrace – objednávky"])


def _filtered(status: str | None, kind: str | None, q: str | None, demo: str):
    stmt = select(Order)
    if status:
        stmt = stmt.where(Order.status == status)
    if kind:
        stmt = stmt.where(Order.kind == kind)
    if demo == "exclude":
        stmt = stmt.where(Order.is_demo.is_(False))
    elif demo == "only":
        stmt = stmt.where(Order.is_demo.is_(True))
    if q:
        like = f"%{q.strip()}%"
        stmt = stmt.where(
            or_(Order.number.ilike(like), Order.email.ilike(like), Order.last_name.ilike(like))
        )
    return stmt


def _row(o: Order) -> OrderRowOut:
    return OrderRowOut(
        id=o.id,
        number=o.number,
        kind=o.kind,
        status=o.status,
        status_label=ORDER_STATUS_LABELS[o.status],
        inquiry_status=o.inquiry_status,
        customer_name=o.customer_name,
        email=o.email,
        delivery_method=o.delivery_method,
        items_total=o.items_total_halere,
        total=o.total_halere,
        item_count=sum(i.quantity for i in o.items if i.kind != "bundle"),
        is_demo=o.is_demo,
        created_at=o.created_at,
    )


@router.get("", response_model=OrderListOut)
def list_orders(
    ctx: Admin,
    db: DbSession,
    status: str | None = Query(None, max_length=30),
    kind: Literal["order", "inquiry"] | None = None,
    q: str | None = Query(None, max_length=80),
    demo: Literal["include", "exclude", "only"] = "include",
    page: int = Query(1, ge=1),
    page_size: int = Query(25, ge=1, le=200),
) -> OrderListOut:
    stmt = _filtered(status, kind, q, demo)
    total = db.scalar(select(func.count()).select_from(stmt.subquery())) or 0
    rows = db.scalars(
        stmt.options(selectinload(Order.items))
        .order_by(Order.created_at.desc(), Order.id.desc())
        .offset((page - 1) * page_size)
        .limit(page_size)
    )
    return OrderListOut(items=[_row(o) for o in rows], total=total, page=page, page_size=page_size)


@router.get("/export.csv", summary="Export objednávek do CSV (oddělovač ;, UTF-8 s BOM)")
def export_csv(
    ctx: Admin,
    db: DbSession,
    status: str | None = Query(None, max_length=30),
    kind: Literal["order", "inquiry"] | None = None,
    q: str | None = Query(None, max_length=80),
    demo: Literal["include", "exclude", "only"] = "exclude",
) -> Response:
    orders = db.scalars(
        _filtered(status, kind, q, demo).options(selectinload(Order.items)).order_by(Order.created_at)
    ).all()
    stamp = datetime.now(UTC).strftime("%Y%m%d-%H%M")
    return Response(
        content=orders_csv(orders).encode("utf-8"),
        media_type="text/csv; charset=utf-8",
        headers={"Content-Disposition": f'attachment; filename="figulici-objednavky-{stamp}.csv"'},
    )


def _get(db, order_id: int) -> Order:
    order = service.load_order(db, id=order_id)
    if order is None:
        raise HTTPException(404, "Objednávka nebyla nalezena.")
    return order


def _detail(db, order: Order, now) -> dict:
    allowed = list(service.TRANSITIONS.get(order.status, ()))
    if order.kind == "inquiry" and order.inquiry_status != "accepted":
        allowed = [s for s in allowed if s == "cancelled"]
    if order.delivery_method == "personal":
        allowed = [s for s in allowed if s != "shipped"]
    else:
        allowed = [s for s in allowed if s != "handed_over"]
    logs = db.scalars(select(EmailLog).where(EmailLog.order_id == order.id).order_by(EmailLog.created_at))
    return {
        **_row(order).model_dump(),
        "public_token": order.public_token,
        "inquiry_status_label": INQUIRY_STATUS_LABELS.get(order.inquiry_status or ""),
        "first_name": order.first_name,
        "last_name": order.last_name,
        "phone": order.phone,
        "delivery_label": DELIVERY_METHODS[order.delivery_method],
        "payment_method": order.payment_method,
        "payment_label": PAYMENT_METHODS[order.payment_method],
        "customer_note": order.customer_note,
        "internal_note": order.internal_note,
        "savings": order.savings_halere,
        "shipping": order.shipping_halere,
        "offer_shipping": order.offer_shipping_halere,
        "offer_total": order.offer_total_halere,
        "offer_note": order.offer_note,
        "offer_sent_at": order.offer_sent_at,
        "offer_valid_until": order.offer_valid_until,
        "offer_accepted_at": order.offer_accepted_at,
        "offer_declined_at": order.offer_declined_at,
        "terms_accepted_at": order.terms_accepted_at,
        "terms_version": order.terms_version,
        "customer_email_status": order.customer_email_status,
        "operator_email_status": order.operator_email_status,
        "sheets_status": order.sheets_status,
        "items": [i.model_dump() for i in service.items_tree(order)],
        "events": [
            OrderEventOut(
                created_at=e.created_at,
                kind=e.kind,
                from_status=e.from_status,
                to_status=e.to_status,
                message=e.message,
                actor=e.actor,
            ).model_dump()
            for e in order.events
        ],
        "email_log": [
            EmailLogOut(
                created_at=lg.created_at,
                template=lg.template,
                recipient_type=lg.recipient_type,
                status=lg.status,
                error=lg.error,
            ).model_dump()
            for lg in logs
        ],
        "allowed_statuses": [{"value": s, "label": ORDER_STATUS_LABELS[s]} for s in allowed],
        "can_send_offer": order.kind == "inquiry" and order.inquiry_status in ("new", "offer_sent"),
    }


_ = OrderItemOut  # re-exported shape used in "items"


@router.get("/{order_id}")
def get_order(order_id: int, ctx: Admin, db: DbSession, now: Now) -> dict:
    return _detail(db, _get(db, order_id), now)


@router.post("/{order_id}/status")
def change_status(order_id: int, data: StatusChangeIn, ctx: Admin, db: DbSession, now: Now) -> dict:
    order = _get(db, order_id)
    service.change_status(db, order, data.status, ctx.actor, now, data.note)
    db.commit()
    return _detail(db, _get(db, order_id), now)


@router.patch("/{order_id}")
def patch_order(order_id: int, data: OrderPatchIn, ctx: Admin, db: DbSession, now: Now) -> dict:
    order = _get(db, order_id)
    if order.internal_note != data.internal_note:
        order.internal_note = data.internal_note
        order.events.append(OrderEvent(kind="note", message="Interní poznámka upravena.", actor=ctx.actor, created_at=now))
    db.commit()
    return _detail(db, _get(db, order_id), now)


@router.post("/{order_id}/offer")
def send_offer(order_id: int, data: OfferIn, ctx: Admin, db: DbSession, now: Now, background: BackgroundTasks) -> dict:
    order = _get(db, order_id)
    service.send_offer(db, order, data.shipping, data.note, ctx.actor, now)
    db.commit()
    background.add_task(notify.process_offer_sent, order.id)
    return _detail(db, _get(db, order_id), now)


@router.post("/{order_id}/resend-confirmation")
def resend(order_id: int, ctx: Admin, db: DbSession, now: Now, background: BackgroundTasks) -> dict:
    order = _get(db, order_id)
    background.add_task(notify.process_new_order, order.id, False)
    return _detail(db, order, now)
