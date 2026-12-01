from __future__ import annotations

from datetime import datetime

from pydantic import BaseModel, Field

from app.cart.schemas import MediaOut


class CategoryOut(BaseModel):
    id: int
    slug: str
    name: str
    description: str
    kind: str
    accent_color: str
    placeholder_kind: str
    product_count: int = 0


class ColorOut(BaseModel):
    name: str
    hex: str


class VariantOut(BaseModel):
    id: int
    name: str
    color_name: str | None
    color_hex: str | None
    size_label: str | None
    price: int
    regular_price: int
    price_delta: int
    reference_price: int | None = None
    availability: str
    is_default: bool
    image: MediaOut | None = None


class CategoryRef(BaseModel):
    slug: str
    name: str


class CharacterRef(BaseModel):
    slug: str
    name: str
    tagline: str
    short_story: str


class ProductCardOut(BaseModel):
    id: int
    slug: str
    name: str
    short_description: str
    category: CategoryRef | None
    character_name: str | None
    collector_number: str | None
    price: int
    regular_price: int
    reference_price: int | None = Field(
        description="Nejnižší cena za 30 dní před slevou; vyplněno jen při aktivní slevě."
    )
    sale_active: bool
    price_varies: bool
    availability: str
    production_days_min: int | None
    production_days_max: int | None
    image: MediaOut | None
    placeholder_kind: str
    placeholder_color: str
    colors: list[ColorOut]
    sizes: list[str]
    default_variant_id: int | None
    variant_count: int
    is_featured: bool
    is_demo: bool
    created_at: datetime


class UpsellOfferOut(BaseModel):
    id: int
    headline: str
    description: str
    price: int
    regular_price: int
    product: ProductCardOut


class BundleRef(BaseModel):
    slug: str
    name: str
    item_count: int
    price: int


class ProductDetailOut(ProductCardOut):
    description: str
    story: str
    character: CharacterRef | None
    dimensions: str
    material: str
    production_info: str
    safety_info: str
    max_per_order: int
    media: list[MediaOut]
    variants: list[VariantOut]
    upsells: list[UpsellOfferOut]
    recommended: list[ProductCardOut]
    accessories: list[ProductCardOut]
    bundles: list[BundleRef]


class PriceRange(BaseModel):
    min: int
    max: int


class ProductListOut(BaseModel):
    items: list[ProductCardOut]
    total: int
    sizes: list[str]
    price_range: PriceRange | None
    categories: list[CategoryOut]
