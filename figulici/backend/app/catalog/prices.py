"""Pure price/availability helpers shared by the catalog, cart and orders.

Rules:
* Prices are integers in haléře.
* A sale price applies only while its window is open and only if it is
  actually lower than the regular price.
* The reference ("before discount") price shown next to a sale is the lowest
  selling price in the 30 days before the sale started (§ 12a ZOS).
"""

from __future__ import annotations

from collections.abc import Sequence
from datetime import datetime, timedelta

from app.catalog.models import PriceHistory, Product, ProductVariant

REFERENCE_WINDOW = timedelta(days=30)


def sale_active(product: Product, now: datetime) -> bool:
    if product.sale_price_halere is None or product.sale_price_halere >= product.price_halere:
        return False
    if product.sale_starts_at and now < product.sale_starts_at:
        return False
    if product.sale_ends_at and now >= product.sale_ends_at:
        return False
    return True


def base_price(product: Product, now: datetime) -> int:
    if sale_active(product, now):
        assert product.sale_price_halere is not None
        return product.sale_price_halere
    return product.price_halere


def unit_price(product: Product, variant: ProductVariant | None, now: datetime) -> int:
    return base_price(product, now) + (variant.price_delta_halere if variant else 0)


def regular_unit_price(product: Product, variant: ProductVariant | None) -> int:
    return product.price_halere + (variant.price_delta_halere if variant else 0)


def availability(product: Product, variant: ProductVariant | None = None) -> str:
    if product.status != "active":
        return "unavailable"
    if variant is not None:
        if not variant.is_active:
            return "unavailable"
        if variant.availability:
            return variant.availability
    return product.availability


def active_variants(product: Product) -> list[ProductVariant]:
    return [v for v in product.variants if v.is_active]


def default_variant(product: Product) -> ProductVariant | None:
    variants = active_variants(product)
    if not variants:
        return None
    for v in variants:
        if v.is_default and availability(product, v) != "unavailable":
            return v
    for v in variants:
        if availability(product, v) != "unavailable":
            return v
    return variants[0]


def _selling_price_during(entry: PriceHistory, start: datetime, end: datetime) -> list[int]:
    """Prices that applied while `entry` was in force between start and end."""
    prices = [entry.regular_price_halere]
    sp = entry.sale_price_halere
    if sp is not None and sp < entry.regular_price_halere:
        s_start = max(start, entry.sale_starts_at) if entry.sale_starts_at else start
        s_end = min(end, entry.sale_ends_at) if entry.sale_ends_at else end
        if s_start < s_end:
            prices.append(sp)
            # A sale covering the whole interval means the regular price never applied.
            if s_start <= start and s_end >= end:
                prices.remove(entry.regular_price_halere)
    return prices


def lowest_price_before(
    history: Sequence[PriceHistory], until: datetime, fallback: int
) -> int:
    """Lowest selling price in the 30 days before `until` (exclusive)."""
    window_start = until - REFERENCE_WINDOW
    entries = sorted(history, key=lambda h: h.changed_at)
    candidates: list[int] = []
    for i, entry in enumerate(entries):
        start = entry.changed_at
        end = entries[i + 1].changed_at if i + 1 < len(entries) else until
        start, end = max(start, window_start), min(end, until)
        if start < end:
            candidates.extend(_selling_price_during(entry, start, end))
    return min(candidates) if candidates else fallback


def reference_price(product: Product, now: datetime) -> int | None:
    """Price to show crossed out next to an active sale, or None without a sale."""
    if not sale_active(product, now):
        return None
    sale_start = product.sale_starts_at or now
    return lowest_price_before(product.price_history, sale_start, product.price_halere)


def record_price(product: Product, actor: str, when: datetime) -> PriceHistory:
    entry = PriceHistory(
        regular_price_halere=product.price_halere,
        sale_price_halere=product.sale_price_halere,
        sale_starts_at=product.sale_starts_at,
        sale_ends_at=product.sale_ends_at,
        changed_at=when,
        changed_by=actor,
    )
    product.price_history.append(entry)
    return entry
