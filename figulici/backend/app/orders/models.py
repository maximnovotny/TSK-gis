"""Orders (binding) and inquiries (non-binding), their items and history."""

from __future__ import annotations

from datetime import datetime

from sqlalchemy import Boolean, ForeignKey, Integer, String, Text
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.core.db import Base, UTCDateTime, utcnow

ORDER_KINDS = ("order", "inquiry")

ORDER_STATUSES = (
    "new",
    "awaiting_confirmation",
    "confirmed",
    "in_production",
    "ready",
    "handed_over",
    "shipped",
    "completed",
    "cancelled",
)

ORDER_STATUS_LABELS = {
    "new": "Nová",
    "awaiting_confirmation": "Čeká na potvrzení",
    "confirmed": "Potvrzená",
    "in_production": "Ve výrobě",
    "ready": "Připravená",
    "handed_over": "Předaná",
    "shipped": "Odeslaná",
    "completed": "Dokončená",
    "cancelled": "Zrušená",
}

INQUIRY_STATUSES = ("new", "offer_sent", "accepted", "declined", "cancelled")
INQUIRY_STATUS_LABELS = {
    "new": "Nová poptávka",
    "offer_sent": "Nabídka odeslána",
    "accepted": "Nabídka přijata",
    "declined": "Nabídka odmítnuta",
    "cancelled": "Zrušená",
}

DELIVERY_METHODS = {
    "personal": "Osobní předání po domluvě",
    "shipping_arranged": "Zaslání po individuální domluvě",
}

PAYMENT_METHODS = {
    "cash_on_handover": "Platba při osobním předání",
    "bank_transfer": "Bankovní převod po potvrzení objednávky",
}

# Statuses whose orders count as revenue (binding and not cancelled).
REVENUE_STATUSES = ("confirmed", "in_production", "ready", "handed_over", "shipped", "completed")


class OrderSequence(Base):
    """Counter per prefix and year (e.g. "FIG-2026"); see orders/numbering.py."""

    __tablename__ = "order_sequences"

    scope: Mapped[str] = mapped_column(String(20), primary_key=True)
    last_value: Mapped[int] = mapped_column(Integer, default=0)


class Order(Base):
    __tablename__ = "orders"

    id: Mapped[int] = mapped_column(primary_key=True)
    number: Mapped[str] = mapped_column(String(32), unique=True, index=True)
    public_token: Mapped[str] = mapped_column(String(64), unique=True, index=True)
    kind: Mapped[str] = mapped_column(String(10), default="order", index=True)
    status: Mapped[str] = mapped_column(String(30), default="new", index=True)
    inquiry_status: Mapped[str | None] = mapped_column(String(20), nullable=True)

    customer_id: Mapped[int | None] = mapped_column(
        ForeignKey("customers.id", ondelete="SET NULL"), nullable=True, index=True
    )
    first_name: Mapped[str] = mapped_column(String(80))
    last_name: Mapped[str] = mapped_column(String(80))
    email: Mapped[str] = mapped_column(String(254), index=True)
    phone: Mapped[str | None] = mapped_column(String(40), nullable=True)

    delivery_method: Mapped[str] = mapped_column(String(30))
    payment_method: Mapped[str] = mapped_column(String(30))
    customer_note: Mapped[str] = mapped_column(Text, default="")
    internal_note: Mapped[str] = mapped_column(Text, default="")

    items_total_halere: Mapped[int] = mapped_column(Integer)
    savings_halere: Mapped[int] = mapped_column(Integer, default=0)
    shipping_halere: Mapped[int | None] = mapped_column(Integer, nullable=True)
    total_halere: Mapped[int | None] = mapped_column(Integer, nullable=True)

    # Inquiry → offer → explicit acceptance.
    offer_shipping_halere: Mapped[int | None] = mapped_column(Integer, nullable=True)
    offer_total_halere: Mapped[int | None] = mapped_column(Integer, nullable=True)
    offer_note: Mapped[str] = mapped_column(Text, default="")
    offer_sent_at: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)
    offer_valid_until: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)
    offer_accepted_at: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)
    offer_declined_at: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)

    terms_accepted_at: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)
    terms_version: Mapped[str | None] = mapped_column(String(40), nullable=True)

    is_demo: Mapped[bool] = mapped_column(Boolean, default=False, index=True)
    created_at: Mapped[datetime] = mapped_column(UTCDateTime, default=utcnow, index=True)
    updated_at: Mapped[datetime] = mapped_column(UTCDateTime, default=utcnow, onupdate=utcnow)

    customer_email_status: Mapped[str] = mapped_column(String(20), default="pending")
    operator_email_status: Mapped[str] = mapped_column(String(20), default="pending")
    sheets_status: Mapped[str] = mapped_column(String(20), default="disabled")

    items: Mapped[list[OrderItem]] = relationship(
        back_populates="order", cascade="all, delete-orphan", order_by="OrderItem.sort_order"
    )
    events: Mapped[list[OrderEvent]] = relationship(
        back_populates="order", cascade="all, delete-orphan", order_by="OrderEvent.created_at"
    )

    @property
    def customer_name(self) -> str:
        return f"{self.first_name} {self.last_name}".strip()


class OrderItem(Base):
    __tablename__ = "order_items"

    id: Mapped[int] = mapped_column(primary_key=True)
    order_id: Mapped[int] = mapped_column(ForeignKey("orders.id", ondelete="CASCADE"), index=True)
    parent_id: Mapped[int | None] = mapped_column(
        ForeignKey("order_items.id", ondelete="CASCADE"), nullable=True
    )
    # product | bundle | bundle_component | upsell | gift
    kind: Mapped[str] = mapped_column(String(20))
    product_id: Mapped[int | None] = mapped_column(
        ForeignKey("products.id", ondelete="SET NULL"), nullable=True, index=True
    )
    variant_id: Mapped[int | None] = mapped_column(
        ForeignKey("product_variants.id", ondelete="SET NULL"), nullable=True
    )
    bundle_id: Mapped[int | None] = mapped_column(
        ForeignKey("bundles.id", ondelete="SET NULL"), nullable=True
    )
    upsell_id: Mapped[int | None] = mapped_column(
        ForeignKey("upsells.id", ondelete="SET NULL"), nullable=True
    )
    gift_rule_id: Mapped[int | None] = mapped_column(
        ForeignKey("gift_rules.id", ondelete="SET NULL"), nullable=True
    )
    # Snapshots: the order stays readable even if the catalog changes.
    name: Mapped[str] = mapped_column(String(200))
    variant_name: Mapped[str | None] = mapped_column(String(160), nullable=True)
    unit_price_halere: Mapped[int] = mapped_column(Integer)
    regular_unit_price_halere: Mapped[int] = mapped_column(Integer)
    surcharge_halere: Mapped[int] = mapped_column(Integer, default=0)
    quantity: Mapped[int] = mapped_column(Integer)
    line_total_halere: Mapped[int] = mapped_column(Integer)
    sort_order: Mapped[int] = mapped_column(Integer, default=0)

    order: Mapped[Order] = relationship(back_populates="items")
    parent: Mapped[OrderItem | None] = relationship(remote_side="OrderItem.id", foreign_keys=[parent_id])


class OrderEvent(Base):
    __tablename__ = "order_events"

    id: Mapped[int] = mapped_column(primary_key=True)
    order_id: Mapped[int] = mapped_column(ForeignKey("orders.id", ondelete="CASCADE"), index=True)
    created_at: Mapped[datetime] = mapped_column(UTCDateTime, default=utcnow)
    kind: Mapped[str] = mapped_column(String(30))  # status | note | email | offer | created
    from_status: Mapped[str | None] = mapped_column(String(30), nullable=True)
    to_status: Mapped[str | None] = mapped_column(String(30), nullable=True)
    message: Mapped[str] = mapped_column(Text, default="")
    actor: Mapped[str] = mapped_column(String(80), default="system")

    order: Mapped[Order] = relationship(back_populates="events")
