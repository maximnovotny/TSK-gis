from __future__ import annotations

from pydantic import BaseModel

from app.catalog.schemas import ProductCardOut, VariantOut


class BundleEligibleOut(BaseModel):
    product: ProductCardOut
    variants: list[VariantOut]
    surcharge: int


class BundleOut(BaseModel):
    id: int
    slug: str
    name: str
    description: str
    item_count: int
    price: int
    min_regular_total: int | None
    max_regular_total: int | None
    min_savings: int
    max_savings: int
    eligible: list[BundleEligibleOut]


class GiftRuleOut(BaseModel):
    id: int
    name: str
    description: str
    threshold: int
    gift_product: ProductCardOut


class SingleOfferOut(BaseModel):
    """'Jeden Figulík' – the cheapest regular figurine, for comparison with bundles."""

    price_from: int | None
