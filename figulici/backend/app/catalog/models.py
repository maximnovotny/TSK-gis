"""Catalog: categories, products, variants, media, relations and price history."""

from __future__ import annotations

from datetime import datetime

from sqlalchemy import Boolean, ForeignKey, Integer, String, Text, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.core.db import Base, UTCDateTime, utcnow

# Availability values (also used by variants as an optional override).
AVAILABILITY = ("in_stock", "made_to_order", "unavailable")
PRODUCT_STATUS = ("active", "draft", "archived")
PLACEHOLDER_KINDS = ("monkey", "dragon", "dino", "axolotl", "mini", "accessory", "bundle", "generic")


class Category(Base):
    __tablename__ = "categories"

    id: Mapped[int] = mapped_column(primary_key=True)
    slug: Mapped[str] = mapped_column(String(80), unique=True, index=True)
    name: Mapped[str] = mapped_column(String(120))
    description: Mapped[str] = mapped_column(Text, default="")
    # "products" = regular listing, "bundles" = links to the bundle builder.
    kind: Mapped[str] = mapped_column(String(20), default="products")
    accent_color: Mapped[str] = mapped_column(String(9), default="#5421A6")
    placeholder_kind: Mapped[str] = mapped_column(String(20), default="generic")
    sort_order: Mapped[int] = mapped_column(Integer, default=0)
    is_active: Mapped[bool] = mapped_column(Boolean, default=True)

    products: Mapped[list[Product]] = relationship(back_populates="category")


class Product(Base):
    __tablename__ = "products"

    id: Mapped[int] = mapped_column(primary_key=True)
    slug: Mapped[str] = mapped_column(String(120), unique=True, index=True)
    name: Mapped[str] = mapped_column(String(160))
    short_description: Mapped[str] = mapped_column(String(300), default="")
    description: Mapped[str] = mapped_column(Text, default="")
    story: Mapped[str] = mapped_column(Text, default="")
    category_id: Mapped[int | None] = mapped_column(ForeignKey("categories.id", ondelete="SET NULL"))
    character_id: Mapped[int | None] = mapped_column(
        ForeignKey("characters.id", ondelete="SET NULL"), nullable=True
    )
    collector_number: Mapped[str | None] = mapped_column(String(20), nullable=True)

    # Prices in haléře. The sale price applies only inside its time window.
    price_halere: Mapped[int] = mapped_column(Integer)
    sale_price_halere: Mapped[int | None] = mapped_column(Integer, nullable=True)
    sale_starts_at: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)
    sale_ends_at: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)

    availability: Mapped[str] = mapped_column(String(20), default="made_to_order")
    production_days_min: Mapped[int | None] = mapped_column(Integer, nullable=True)
    production_days_max: Mapped[int | None] = mapped_column(Integer, nullable=True)
    max_per_order: Mapped[int] = mapped_column(Integer, default=10)

    dimensions: Mapped[str] = mapped_column(String(200), default="")
    material: Mapped[str] = mapped_column(String(200), default="")
    production_info: Mapped[str] = mapped_column(Text, default="")
    safety_info: Mapped[str] = mapped_column(Text, default="")

    placeholder_kind: Mapped[str] = mapped_column(String(20), default="generic")
    placeholder_color: Mapped[str] = mapped_column(String(9), default="#5421A6")

    status: Mapped[str] = mapped_column(String(20), default="active", index=True)
    is_featured: Mapped[bool] = mapped_column(Boolean, default=False)
    is_demo: Mapped[bool] = mapped_column(Boolean, default=False)
    sort_order: Mapped[int] = mapped_column(Integer, default=0)
    created_at: Mapped[datetime] = mapped_column(UTCDateTime, default=utcnow)
    updated_at: Mapped[datetime] = mapped_column(UTCDateTime, default=utcnow, onupdate=utcnow)

    category: Mapped[Category | None] = relationship(back_populates="products")
    character: Mapped[Character | None] = relationship(back_populates="products")  # noqa: F821
    variants: Mapped[list[ProductVariant]] = relationship(
        back_populates="product",
        cascade="all, delete-orphan",
        order_by="ProductVariant.sort_order",
    )
    media: Mapped[list[ProductMedia]] = relationship(
        back_populates="product",
        cascade="all, delete-orphan",
        order_by="ProductMedia.sort_order",
    )
    price_history: Mapped[list[PriceHistory]] = relationship(
        back_populates="product",
        cascade="all, delete-orphan",
        order_by="PriceHistory.changed_at",
    )


class ProductVariant(Base):
    __tablename__ = "product_variants"

    id: Mapped[int] = mapped_column(primary_key=True)
    product_id: Mapped[int] = mapped_column(ForeignKey("products.id", ondelete="CASCADE"), index=True)
    name: Mapped[str] = mapped_column(String(120))
    color_name: Mapped[str | None] = mapped_column(String(60), nullable=True)
    color_hex: Mapped[str | None] = mapped_column(String(9), nullable=True)
    size_label: Mapped[str | None] = mapped_column(String(60), nullable=True)
    price_delta_halere: Mapped[int] = mapped_column(Integer, default=0)
    availability: Mapped[str | None] = mapped_column(String(20), nullable=True)
    sku: Mapped[str | None] = mapped_column(String(60), nullable=True)
    is_default: Mapped[bool] = mapped_column(Boolean, default=False)
    is_active: Mapped[bool] = mapped_column(Boolean, default=True)
    sort_order: Mapped[int] = mapped_column(Integer, default=0)

    product: Mapped[Product] = relationship(back_populates="variants")


class ProductMedia(Base):
    __tablename__ = "product_media"

    id: Mapped[int] = mapped_column(primary_key=True)
    product_id: Mapped[int] = mapped_column(ForeignKey("products.id", ondelete="CASCADE"), index=True)
    variant_id: Mapped[int | None] = mapped_column(
        ForeignKey("product_variants.id", ondelete="SET NULL"), nullable=True
    )
    media_type: Mapped[str] = mapped_column(String(10), default="image")  # image | video
    url: Mapped[str] = mapped_column(String(500))
    poster_url: Mapped[str | None] = mapped_column(String(500), nullable=True)
    alt: Mapped[str] = mapped_column(String(300), default="")
    width: Mapped[int | None] = mapped_column(Integer, nullable=True)
    height: Mapped[int | None] = mapped_column(Integer, nullable=True)
    sort_order: Mapped[int] = mapped_column(Integer, default=0)

    product: Mapped[Product] = relationship(back_populates="media")


class ProductRelation(Base):
    __tablename__ = "product_relations"
    __table_args__ = (UniqueConstraint("product_id", "related_product_id", "kind"),)

    id: Mapped[int] = mapped_column(primary_key=True)
    product_id: Mapped[int] = mapped_column(ForeignKey("products.id", ondelete="CASCADE"), index=True)
    related_product_id: Mapped[int] = mapped_column(ForeignKey("products.id", ondelete="CASCADE"))
    kind: Mapped[str] = mapped_column(String(20), default="recommended")  # recommended | accessory
    sort_order: Mapped[int] = mapped_column(Integer, default=0)


class PriceHistory(Base):
    """Every change of the selling price, kept for the 30-day lowest-price rule
    (§ 12a zákona o ochraně spotřebitele / Omnibus directive)."""

    __tablename__ = "price_history"

    id: Mapped[int] = mapped_column(primary_key=True)
    product_id: Mapped[int] = mapped_column(ForeignKey("products.id", ondelete="CASCADE"), index=True)
    regular_price_halere: Mapped[int] = mapped_column(Integer)
    sale_price_halere: Mapped[int | None] = mapped_column(Integer, nullable=True)
    sale_starts_at: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)
    sale_ends_at: Mapped[datetime | None] = mapped_column(UTCDateTime, nullable=True)
    changed_at: Mapped[datetime] = mapped_column(UTCDateTime, default=utcnow, index=True)
    changed_by: Mapped[str] = mapped_column(String(80), default="system")

    product: Mapped[Product] = relationship(back_populates="price_history")
