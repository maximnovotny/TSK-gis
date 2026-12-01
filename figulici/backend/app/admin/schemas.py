"""Admin payloads. Money fields are integers in haléře."""

from __future__ import annotations

from datetime import datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator

SLUG = r"^[a-z0-9]+(?:-[a-z0-9]+)*$"
HEX = r"^#[0-9A-Fa-f]{6}$"
Availability = Literal["in_stock", "made_to_order", "unavailable"]
PlaceholderKind = Literal["monkey", "dragon", "dino", "axolotl", "mini", "accessory", "bundle", "generic"]


class _In(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)


def _safe_url(v: str | None) -> str | None:
    if v is None or v == "":
        return None
    if v.startswith(("/images/", "/media/", "https://")):
        return v
    raise ValueError("URL musí začínat /images/, /media/ nebo https://")


# --- catalog ---------------------------------------------------------------


class VariantIn(_In):
    id: int | None = None
    name: str = Field(min_length=1, max_length=120)
    color_name: str | None = Field(default=None, max_length=60)
    color_hex: str | None = Field(default=None, pattern=HEX)
    size_label: str | None = Field(default=None, max_length=60)
    price_delta: int = Field(default=0, ge=-10_000_00, le=10_000_00)
    availability: Availability | None = None
    sku: str | None = Field(default=None, max_length=60)
    is_default: bool = False
    is_active: bool = True
    sort_order: int = 0


class ProductIn(_In):
    slug: str = Field(min_length=1, max_length=120, pattern=SLUG)
    name: str = Field(min_length=1, max_length=160)
    short_description: str = Field(default="", max_length=300)
    description: str = Field(default="", max_length=20000)
    story: str = Field(default="", max_length=20000)
    category_id: int | None = None
    character_id: int | None = None
    collector_number: str | None = Field(default=None, max_length=20)
    price: int = Field(ge=0, le=1_000_000_00)
    sale_price: int | None = Field(default=None, ge=0, le=1_000_000_00)
    sale_starts_at: datetime | None = None
    sale_ends_at: datetime | None = None
    availability: Availability = "made_to_order"
    production_days_min: int | None = Field(default=None, ge=0, le=365)
    production_days_max: int | None = Field(default=None, ge=0, le=365)
    max_per_order: int = Field(default=10, ge=1, le=50)
    dimensions: str = Field(default="", max_length=200)
    material: str = Field(default="", max_length=200)
    production_info: str = Field(default="", max_length=5000)
    safety_info: str = Field(default="", max_length=5000)
    placeholder_kind: PlaceholderKind = "generic"
    placeholder_color: str = Field(default="#5421A6", pattern=HEX)
    status: Literal["active", "draft", "archived"] = "active"
    is_featured: bool = False
    is_demo: bool = False
    sort_order: int = 0
    variants: list[VariantIn] = Field(default_factory=list, max_length=60)
    recommended_ids: list[int] = Field(default_factory=list, max_length=20)
    accessory_ids: list[int] = Field(default_factory=list, max_length=20)


class VariantAdminOut(BaseModel):
    id: int
    name: str
    color_name: str | None
    color_hex: str | None
    size_label: str | None
    price_delta: int
    availability: str | None
    sku: str | None
    is_default: bool
    is_active: bool
    sort_order: int


class MediaAdminOut(BaseModel):
    id: int
    media_type: str
    url: str
    poster_url: str | None
    alt: str
    variant_id: int | None
    width: int | None
    height: int | None
    sort_order: int


class PriceHistoryOut(BaseModel):
    regular_price: int
    sale_price: int | None
    sale_starts_at: datetime | None
    sale_ends_at: datetime | None
    changed_at: datetime
    changed_by: str


class ProductAdminOut(BaseModel):
    id: int
    slug: str
    name: str
    short_description: str
    description: str
    story: str
    category_id: int | None
    category_name: str | None
    character_id: int | None
    collector_number: str | None
    price: int
    sale_price: int | None
    sale_starts_at: datetime | None
    sale_ends_at: datetime | None
    current_price: int
    reference_price: int | None
    availability: str
    production_days_min: int | None
    production_days_max: int | None
    max_per_order: int
    dimensions: str
    material: str
    production_info: str
    safety_info: str
    placeholder_kind: str
    placeholder_color: str
    status: str
    is_featured: bool
    is_demo: bool
    sort_order: int
    created_at: datetime
    updated_at: datetime
    variants: list[VariantAdminOut]
    media: list[MediaAdminOut]
    recommended_ids: list[int]
    accessory_ids: list[int]
    price_history: list[PriceHistoryOut]


class ProductRowOut(BaseModel):
    id: int
    slug: str
    name: str
    category_name: str | None
    price: int
    current_price: int
    sale_active: bool
    availability: str
    status: str
    is_featured: bool
    is_demo: bool
    variant_count: int
    media_count: int


class MediaLinkIn(_In):
    url: str = Field(max_length=500)
    media_type: Literal["image", "video"] = "image"
    poster_url: str | None = Field(default=None, max_length=500)
    alt: str = Field(default="", max_length=300)
    variant_id: int | None = None

    _url = field_validator("url", "poster_url")(_safe_url)


class MediaPatchIn(_In):
    alt: str | None = Field(default=None, max_length=300)
    variant_id: int | None = None
    sort_order: int | None = None


class CategoryIn(_In):
    slug: str = Field(min_length=1, max_length=80, pattern=SLUG)
    name: str = Field(min_length=1, max_length=120)
    description: str = Field(default="", max_length=2000)
    kind: Literal["products", "bundles"] = "products"
    accent_color: str = Field(default="#5421A6", pattern=HEX)
    placeholder_kind: PlaceholderKind = "generic"
    sort_order: int = 0
    is_active: bool = True


class CategoryAdminOut(CategoryIn):
    model_config = ConfigDict(extra="ignore")
    id: int


# --- characters ------------------------------------------------------------


class CharacterIn(_In):
    slug: str = Field(min_length=1, max_length=80, pattern=SLUG)
    name: str = Field(min_length=1, max_length=80)
    tagline: str = Field(default="", max_length=200)
    short_story: str = Field(default="", max_length=500)
    story: str = Field(default="", max_length=20000)
    color_hex: str = Field(default="#5421A6", pattern=HEX)
    placeholder_kind: PlaceholderKind = "generic"
    image_url: str | None = Field(default=None, max_length=500)
    image_alt: str = Field(default="", max_length=300)
    qr_code: str | None = Field(default=None, max_length=40, pattern=r"^[A-Za-z0-9_-]+$")
    animation_url: str | None = Field(default=None, max_length=500)
    sort_order: int = 0
    is_published: bool = True

    _urls = field_validator("image_url", "animation_url")(_safe_url)


class CharacterAdminOut(CharacterIn):
    model_config = ConfigDict(extra="ignore")
    id: int


# --- marketing -------------------------------------------------------------


class BundleEligibleIn(_In):
    product_id: int
    surcharge: int = Field(default=0, ge=0, le=100_000_00)


class BundleIn(_In):
    slug: str = Field(min_length=1, max_length=80, pattern=SLUG)
    name: str = Field(min_length=1, max_length=120)
    description: str = Field(default="", max_length=2000)
    item_count: int = Field(ge=1, le=10)
    price: int = Field(ge=0, le=1_000_000_00)
    is_active: bool = True
    starts_at: datetime | None = None
    ends_at: datetime | None = None
    sort_order: int = 0
    eligible: list[BundleEligibleIn] = Field(default_factory=list, max_length=200)


class BundleAdminOut(BaseModel):
    id: int
    slug: str
    name: str
    description: str
    item_count: int
    price: int
    is_active: bool
    starts_at: datetime | None
    ends_at: datetime | None
    sort_order: int
    eligible: list[BundleEligibleIn]


class UpsellIn(_In):
    name: str = Field(min_length=1, max_length=120)
    headline: str = Field(min_length=1, max_length=200)
    description: str = Field(default="", max_length=500)
    offer_product_id: int
    price: int = Field(ge=0, le=1_000_000_00)
    trigger_category_id: int | None = None
    is_active: bool = True
    sort_order: int = 0


class UpsellAdminOut(UpsellIn):
    model_config = ConfigDict(extra="ignore")
    id: int


class GiftRuleIn(_In):
    name: str = Field(min_length=1, max_length=120)
    description: str = Field(default="", max_length=300)
    threshold: int = Field(ge=1, le=1_000_000_00)
    gift_product_id: int
    gift_variant_id: int | None = None
    is_active: bool = True
    starts_at: datetime | None = None
    ends_at: datetime | None = None


class GiftRuleAdminOut(GiftRuleIn):
    model_config = ConfigDict(extra="ignore")
    id: int


# --- orders ----------------------------------------------------------------


class StatusChangeIn(_In):
    status: str = Field(max_length=30)
    note: str = Field(default="", max_length=2000)


class OrderPatchIn(_In):
    internal_note: str = Field(max_length=10000)


class OfferIn(_In):
    shipping: int = Field(ge=0, le=100_000_00)
    note: str = Field(default="", max_length=2000)


class OrderRowOut(BaseModel):
    id: int
    number: str
    kind: str
    status: str
    status_label: str
    inquiry_status: str | None
    customer_name: str
    email: str
    delivery_method: str
    items_total: int
    total: int | None
    item_count: int
    is_demo: bool
    created_at: datetime


class OrderEventOut(BaseModel):
    created_at: datetime
    kind: str
    from_status: str | None
    to_status: str | None
    message: str
    actor: str


class EmailLogOut(BaseModel):
    created_at: datetime
    template: str
    recipient_type: str
    status: str
    error: str


class OrderListOut(BaseModel):
    items: list[OrderRowOut]
    total: int
    page: int
    page_size: int
