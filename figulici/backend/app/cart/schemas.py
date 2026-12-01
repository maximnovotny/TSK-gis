"""Cart payloads. The client sends only identifiers and quantities – never prices."""

from __future__ import annotations

from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field

LineId = Annotated[str, Field(min_length=1, max_length=64, pattern=r"^[A-Za-z0-9_\-:.]+$")]


class _Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class ProductLineIn(_Strict):
    type: Literal["product"]
    id: LineId
    product_id: int
    variant_id: int | None = None
    quantity: int = Field(ge=1, le=50)


class BundleItemIn(_Strict):
    product_id: int
    variant_id: int | None = None


class BundleLineIn(_Strict):
    type: Literal["bundle"]
    id: LineId
    bundle_id: int
    items: list[BundleItemIn] = Field(min_length=1, max_length=10)
    quantity: int = Field(ge=1, le=20)


class UpsellLineIn(_Strict):
    type: Literal["upsell"]
    id: LineId
    upsell_id: int
    variant_id: int | None = None
    quantity: int = Field(ge=1, le=50)
    parent_line_id: LineId | None = None


CartLineIn = Annotated[ProductLineIn | BundleLineIn | UpsellLineIn, Field(discriminator="type")]


class CartIn(_Strict):
    lines: list[CartLineIn] = Field(default_factory=list, max_length=50)


class LineErrorOut(BaseModel):
    code: str
    message: str


class MediaOut(BaseModel):
    url: str
    alt: str
    media_type: str = "image"
    poster_url: str | None = None
    width: int | None = None
    height: int | None = None


class QuoteComponentOut(BaseModel):
    product_id: int
    variant_id: int | None
    product_slug: str | None
    title: str
    variant_name: str | None
    regular_unit_price: int
    surcharge: int
    availability: str
    placeholder_kind: str
    placeholder_color: str
    image: MediaOut | None
    errors: list[LineErrorOut] = Field(default_factory=list)


class QuoteLineOut(BaseModel):
    line_id: str
    type: Literal["product", "bundle", "upsell", "gift"]
    title: str
    subtitle: str | None = None
    product_id: int | None = None
    product_slug: str | None = None
    variant_id: int | None = None
    variant_name: str | None = None
    bundle_id: int | None = None
    upsell_id: int | None = None
    gift_rule_id: int | None = None
    parent_line_id: str | None = None
    quantity: int
    max_quantity: int
    unit_price: int
    regular_unit_price: int
    line_total: int
    savings: int
    availability: str
    production_days_min: int | None = None
    production_days_max: int | None = None
    placeholder_kind: str = "generic"
    placeholder_color: str = "#5421A6"
    image: MediaOut | None = None
    is_demo: bool = False
    components: list[QuoteComponentOut] = Field(default_factory=list)
    errors: list[LineErrorOut] = Field(default_factory=list)


class GiftProgressOut(BaseModel):
    rule_id: int
    gift_name: str
    threshold: int
    remaining: int
    reached: bool
    percent: int


class QuoteOut(BaseModel):
    lines: list[QuoteLineOut]
    gift: QuoteLineOut | None
    gift_progress: GiftProgressOut | None
    item_count: int
    items_total: int
    regular_total: int
    savings_total: int
    can_checkout: bool
    errors: list[LineErrorOut]
    production_days_max: int | None
