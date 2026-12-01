"""Order lifecycle: creation, status changes, inquiry offers and acceptance."""

from __future__ import annotations

from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from app.cart.pricing import quote_cart
from app.cart.schemas import CartIn, QuoteLineOut, QuoteOut
from app.core.errors import ApiError
from app.core.security import new_token
from app.customers.models import Customer
from app.orders.models import (
    DELIVERY_METHODS,
    INQUIRY_STATUS_LABELS,
    ORDER_STATUS_LABELS,
    PAYMENT_METHODS,
    Order,
    OrderEvent,
    OrderItem,
)
from app.orders.numbering import next_order_number, variable_symbol
from app.orders.schemas import OrderCreateIn, OrderItemOut, OrderPublicOut
from app.settings import service as settings_service

PRAGUE = ZoneInfo("Europe/Prague")

# Allowed status transitions (admin). Anything else is rejected.
TRANSITIONS: dict[str, tuple[str, ...]] = {
    "new": ("awaiting_confirmation", "confirmed", "cancelled"),
    "awaiting_confirmation": ("confirmed", "cancelled"),
    "confirmed": ("in_production", "ready", "cancelled"),
    "in_production": ("ready", "cancelled"),
    "ready": ("handed_over", "shipped", "cancelled"),
    "handed_over": ("completed",),
    "shipped": ("completed",),
    "completed": (),
    "cancelled": (),
}


class OrderRejected(ApiError):
    pass


# --- creation -------------------------------------------------------------


def _validate_combination(data: OrderCreateIn) -> None:
    errors: list[dict] = []
    if data.delivery_method == "personal" and data.mode != "order":
        errors.append({"field": "mode", "message": "Osobní předání se objednává závazně."})
    if data.delivery_method == "shipping_arranged":
        if data.mode != "inquiry":
            errors.append(
                {
                    "field": "mode",
                    "message": "Cena zaslání zatím není známa – odešli prosím nezávaznou poptávku.",
                }
            )
        if not data.customer.phone:
            errors.append({"field": "customer.phone", "message": "Pro zaslání potřebujeme telefon."})
        if data.payment_method != "bank_transfer":
            errors.append(
                {"field": "payment_method", "message": "Při zaslání je možná jen platba převodem."}
            )
    if data.mode == "order" and not data.accept_terms:
        errors.append(
            {"field": "accept_terms", "message": "Pro závaznou objednávku je nutné souhlasit s obchodními podmínkami."}
        )
    if errors:
        raise OrderRejected(422, "invalid_order", "Objednávku nelze odeslat – zkontroluj údaje.", errors)


def _upsert_customer(db: Session, data: OrderCreateIn) -> Customer:
    email = str(data.customer.email).lower()
    customer = db.scalar(select(Customer).where(Customer.email == email))
    if customer is None:
        customer = Customer(email=email, first_name="", last_name="")
        db.add(customer)
    customer.first_name = data.customer.first_name
    customer.last_name = data.customer.last_name
    if data.customer.phone:
        customer.phone = data.customer.phone
    customer.anonymized_at = None
    db.flush()
    return customer


def _snapshot_items(order: Order, quote: QuoteOut) -> None:
    sort = 0

    def add(ql: QuoteLineOut, kind: str) -> OrderItem:
        nonlocal sort
        sort += 1
        item = OrderItem(
            kind=kind,
            product_id=ql.product_id,
            variant_id=ql.variant_id,
            bundle_id=ql.bundle_id,
            upsell_id=ql.upsell_id,
            gift_rule_id=ql.gift_rule_id,
            name=ql.title,
            variant_name=ql.variant_name,
            unit_price_halere=ql.unit_price,
            regular_unit_price_halere=ql.regular_unit_price,
            quantity=ql.quantity,
            line_total_halere=ql.line_total,
            sort_order=sort,
        )
        order.items.append(item)
        return item

    for ql in quote.lines:
        parent = add(ql, ql.type)
        if ql.type == "bundle":
            for c in ql.components:
                sort += 1
                child = OrderItem(
                    kind="bundle_component",
                    product_id=c.product_id,
                    variant_id=c.variant_id,
                    bundle_id=ql.bundle_id,
                    name=c.title,
                    variant_name=c.variant_name,
                    unit_price_halere=0,
                    regular_unit_price_halere=c.regular_unit_price,
                    surcharge_halere=c.surcharge,
                    quantity=ql.quantity,
                    line_total_halere=0,
                    sort_order=sort,
                )
                order.items.append(child)
                child.parent = parent
    if quote.gift:
        add(quote.gift, "gift")


def create_order(db: Session, data: OrderCreateIn, now: datetime, *, is_demo: bool = False) -> Order:
    if data.website.strip():
        # Honeypot filled → silently refuse with a generic error.
        raise OrderRejected(400, "rejected", "Objednávku se nepodařilo odeslat.")
    if not settings_service.get(db, "orders_enabled"):
        raise OrderRejected(503, "orders_disabled", "Objednávky jsou dočasně pozastavené.")
    _validate_combination(data)

    quote = quote_cart(db, CartIn(lines=data.lines), now)
    if not quote.can_checkout:
        problems = [
            {"line_id": ql.line_id, "title": ql.title, "errors": [e.model_dump() for e in ql.errors]}
            for ql in quote.lines
            if ql.errors
        ]
        raise OrderRejected(
            409,
            "cart_invalid",
            "Některé položky v košíku nejsou dostupné. Uprav prosím košík.",
            problems,
        )
    if data.expected_total is not None and data.expected_total != quote.items_total:
        err = OrderRejected(
            409,
            "price_changed",
            "Ceny se mezitím změnily. Zkontroluj prosím souhrn a odešli objednávku znovu.",
        )
        err.errors = [quote.model_dump()]
        raise err

    customer = _upsert_customer(db, data)
    prefix = "DEMO" if is_demo else "FIG"
    number = next_order_number(db, now.astimezone(PRAGUE).year, prefix)
    is_order = data.mode == "order"
    shipping = 0 if data.delivery_method == "personal" else None
    order = Order(
        number=number,
        public_token=new_token(24),
        kind=data.mode,
        status="new",
        inquiry_status=None if is_order else "new",
        customer_id=customer.id,
        first_name=data.customer.first_name,
        last_name=data.customer.last_name,
        email=str(data.customer.email).lower(),
        phone=data.customer.phone,
        delivery_method=data.delivery_method,
        payment_method=data.payment_method,
        customer_note=data.note.strip(),
        items_total_halere=quote.items_total,
        savings_halere=quote.savings_total,
        shipping_halere=shipping,
        total_halere=quote.items_total + shipping if shipping is not None else None,
        terms_accepted_at=now if is_order else None,
        terms_version=settings_service.get(db, "terms_version") if is_order else None,
        is_demo=is_demo,
        created_at=now,
        sheets_status="pending",
    )
    _snapshot_items(order, quote)
    order.events.append(
        OrderEvent(
            kind="created",
            to_status="new",
            message="Závazná objednávka přijata." if is_order else "Nezávazná poptávka přijata.",
            actor="customer",
            created_at=now,
        )
    )
    db.add(order)
    db.flush()
    return order


# --- status changes ---------------------------------------------------------


def change_status(db: Session, order: Order, to_status: str, actor: str, now: datetime, note: str = "") -> None:
    if to_status not in ORDER_STATUS_LABELS:
        raise ApiError(422, "unknown_status", "Neznámý stav objednávky.")
    if to_status == order.status:
        return
    if to_status not in TRANSITIONS.get(order.status, ()):
        raise ApiError(
            409,
            "invalid_transition",
            f"Stav nelze změnit z „{ORDER_STATUS_LABELS[order.status]}“ na „{ORDER_STATUS_LABELS[to_status]}“.",
        )
    if order.kind == "inquiry" and order.inquiry_status != "accepted" and to_status != "cancelled":
        raise ApiError(
            409,
            "inquiry_not_accepted",
            "Poptávka se stane objednávkou až po přijetí konečné nabídky zákazníkem.",
        )
    if to_status == "shipped" and order.delivery_method != "shipping_arranged":
        raise ApiError(409, "invalid_transition", "Osobně předávanou objednávku nelze označit jako odeslanou.")
    if to_status == "handed_over" and order.delivery_method != "personal":
        raise ApiError(409, "invalid_transition", "Zasílanou objednávku označ jako odeslanou.")
    previous = order.status
    order.status = to_status
    if to_status == "cancelled" and order.kind == "inquiry" and order.inquiry_status in ("new", "offer_sent"):
        order.inquiry_status = "cancelled"
    order.events.append(
        OrderEvent(kind="status", from_status=previous, to_status=to_status, message=note, actor=actor, created_at=now)
    )


def send_offer(
    db: Session, order: Order, shipping: int, note: str, actor: str, now: datetime
) -> None:
    if order.kind != "inquiry":
        raise ApiError(409, "not_inquiry", "Nabídku lze poslat jen k poptávce.")
    if order.inquiry_status not in ("new", "offer_sent"):
        raise ApiError(409, "offer_locked", "K této poptávce už nelze poslat novou nabídku.")
    if shipping < 0:
        raise ApiError(422, "invalid_shipping", "Cena dopravy nemůže být záporná.")
    days = int(settings_service.get(db, "offer_validity_days") or 7)
    order.offer_shipping_halere = shipping
    order.offer_total_halere = order.items_total_halere + shipping
    order.offer_note = note.strip()
    order.offer_sent_at = now
    order.offer_valid_until = now + timedelta(days=days)
    order.inquiry_status = "offer_sent"
    if order.status == "new":
        order.status = "awaiting_confirmation"
    order.events.append(
        OrderEvent(
            kind="offer",
            message=f"Nabídka odeslána, doprava {shipping / 100:.2f} Kč.",
            actor=actor,
            created_at=now,
        )
    )


def can_accept(order: Order, now: datetime) -> bool:
    return (
        order.kind == "inquiry"
        and order.inquiry_status == "offer_sent"
        and order.offer_total_halere is not None
        and (order.offer_valid_until is None or now < order.offer_valid_until)
    )


def accept_offer(db: Session, order: Order, now: datetime, accept_terms: bool) -> None:
    if not can_accept(order, now):
        raise ApiError(409, "offer_not_acceptable", "Tuto nabídku už nelze přijmout.")
    if not accept_terms:
        raise ApiError(
            422,
            "terms_required",
            "Pro závaznou objednávku je nutné souhlasit s obchodními podmínkami.",
            [{"field": "accept_terms", "message": "Souhlas s obchodními podmínkami je povinný."}],
        )
    order.inquiry_status = "accepted"
    order.offer_accepted_at = now
    order.shipping_halere = order.offer_shipping_halere
    order.total_halere = order.offer_total_halere
    order.terms_accepted_at = now
    order.terms_version = settings_service.get(db, "terms_version")
    previous = order.status
    order.status = "confirmed"
    order.events.append(
        OrderEvent(
            kind="offer",
            from_status=previous,
            to_status="confirmed",
            message="Zákazník přijal konečnou nabídku – objednávka zavazující k platbě.",
            actor="customer",
            created_at=now,
        )
    )


def decline_offer(order: Order, now: datetime) -> None:
    if not can_accept(order, now):
        raise ApiError(409, "offer_not_acceptable", "Tuto nabídku už nelze odmítnout.")
    order.inquiry_status = "declined"
    order.offer_declined_at = now
    previous = order.status
    order.status = "cancelled"
    order.events.append(
        OrderEvent(
            kind="offer",
            from_status=previous,
            to_status="cancelled",
            message="Zákazník nabídku odmítl.",
            actor="customer",
            created_at=now,
        )
    )


# --- read helpers -----------------------------------------------------------


def load_order(db: Session, **where) -> Order | None:
    stmt = select(Order).options(selectinload(Order.items), selectinload(Order.events))
    for key, value in where.items():
        stmt = stmt.where(getattr(Order, key) == value)
    return db.scalar(stmt)


def items_tree(order: Order) -> list[OrderItemOut]:
    by_parent: dict[int, list[OrderItem]] = {}
    for it in order.items:
        if it.parent_id is not None:
            by_parent.setdefault(it.parent_id, []).append(it)

    def out(it: OrderItem) -> OrderItemOut:
        return OrderItemOut(
            id=it.id,
            kind=it.kind,
            product_id=it.product_id,
            name=it.name,
            variant_name=it.variant_name,
            unit_price=it.unit_price_halere,
            regular_unit_price=it.regular_unit_price_halere,
            surcharge=it.surcharge_halere,
            quantity=it.quantity,
            line_total=it.line_total_halere,
            components=[out(c) for c in by_parent.get(it.id, [])],
        )

    return [out(it) for it in order.items if it.parent_id is None]


def public_view(db: Session, order: Order, now: datetime) -> OrderPublicOut:
    bank = settings_service.get(db, "bank_account") or None
    show_bank = order.payment_method == "bank_transfer" and order.status not in ("new", "cancelled") and (
        order.kind == "order" or order.inquiry_status == "accepted"
    )
    return OrderPublicOut(
        number=order.number,
        kind=order.kind,
        status=order.status,
        status_label=ORDER_STATUS_LABELS[order.status],
        inquiry_status=order.inquiry_status,
        inquiry_status_label=INQUIRY_STATUS_LABELS.get(order.inquiry_status or ""),
        created_at=order.created_at,
        first_name=order.first_name,
        delivery_method=order.delivery_method,
        delivery_label=DELIVERY_METHODS[order.delivery_method],
        payment_method=order.payment_method,
        payment_label=PAYMENT_METHODS[order.payment_method],
        items=items_tree(order),
        items_total=order.items_total_halere,
        savings=order.savings_halere,
        shipping=order.shipping_halere,
        total=order.total_halere,
        offer_shipping=order.offer_shipping_halere,
        offer_total=order.offer_total_halere,
        offer_note=order.offer_note,
        offer_sent_at=order.offer_sent_at,
        offer_valid_until=order.offer_valid_until,
        offer_accepted_at=order.offer_accepted_at,
        offer_declined_at=order.offer_declined_at,
        can_accept_offer=can_accept(order, now),
        variable_symbol=variable_symbol(order.number),
        bank_account=bank if show_bank else None,
        is_demo=order.is_demo,
    )
