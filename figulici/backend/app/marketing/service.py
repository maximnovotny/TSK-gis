from __future__ import annotations

from datetime import datetime

from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from app.catalog.models import Product
from app.catalog.service import PRODUCT_LOAD, card, variants_out
from app.marketing.models import Bundle, GiftRule
from app.marketing.schemas import BundleEligibleOut, BundleOut, GiftRuleOut


def _active(b: Bundle, now: datetime) -> bool:
    return b.is_active and (b.starts_at is None or b.starts_at <= now) and (
        b.ends_at is None or now < b.ends_at
    )


def bundle_out(db: Session, bundle: Bundle, now: datetime) -> BundleOut:
    ids = [e.product_id for e in bundle.eligible]
    products = {
        p.id: p
        for p in db.scalars(
            select(Product).where(Product.id.in_(ids), Product.status == "active").options(*PRODUCT_LOAD)
        )
    }
    eligible: list[BundleEligibleOut] = []
    for e in bundle.eligible:
        p = products.get(e.product_id)
        if p is None:
            continue
        c = card(p, now)
        eligible.append(BundleEligibleOut(product=c, variants=variants_out(p, now), surcharge=e.surcharge_halere))
    orderable = [e for e in eligible if e.product.availability != "unavailable"]
    # Savings for a selection = sum of separate prices − (bundle price + surcharges).
    # Repetition is allowed, so the extremes come from the single best/worst item.
    per_item = sorted(e.product.price - e.surcharge for e in orderable)
    n = bundle.item_count
    if per_item:
        min_saving = max(0, per_item[0] * n - bundle.price_halere)
        max_saving = max(0, per_item[-1] * n - bundle.price_halere)
        totals = sorted(e.product.price for e in orderable)
        min_total, max_total = totals[0] * n, totals[-1] * n
    else:
        min_saving = max_saving = 0
        min_total = max_total = None
    return BundleOut(
        id=bundle.id,
        slug=bundle.slug,
        name=bundle.name,
        description=bundle.description,
        item_count=bundle.item_count,
        price=bundle.price_halere,
        min_regular_total=min_total,
        max_regular_total=max_total,
        min_savings=min_saving,
        max_savings=max_saving,
        eligible=eligible,
    )


def list_bundles(db: Session, now: datetime) -> list[BundleOut]:
    bundles = db.scalars(
        select(Bundle).options(selectinload(Bundle.eligible)).order_by(Bundle.sort_order, Bundle.item_count)
    )
    return [bundle_out(db, b, now) for b in bundles if _active(b, now)]


def get_bundle(db: Session, slug: str, now: datetime) -> BundleOut | None:
    b = db.scalar(select(Bundle).where(Bundle.slug == slug).options(selectinload(Bundle.eligible)))
    if b is None or not _active(b, now):
        return None
    return bundle_out(db, b, now)


def active_gift_rules(db: Session, now: datetime) -> list[GiftRuleOut]:
    out: list[GiftRuleOut] = []
    for r in db.scalars(select(GiftRule).where(GiftRule.is_active.is_(True)).order_by(GiftRule.threshold_halere)):
        if (r.starts_at and r.starts_at > now) or (r.ends_at and now >= r.ends_at):
            continue
        p = db.scalar(select(Product).where(Product.id == r.gift_product_id).options(*PRODUCT_LOAD))
        if p is None or p.status != "active":
            continue
        out.append(
            GiftRuleOut(
                id=r.id,
                name=r.name,
                description=r.description,
                threshold=r.threshold_halere,
                gift_product=card(p, now),
            )
        )
    return out
