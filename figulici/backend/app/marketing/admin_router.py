"""Admin: bundles, upsells, free gifts."""

from __future__ import annotations

from fastapi import APIRouter, HTTPException
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import selectinload

from app.admin.deps import Admin
from app.admin.schemas import (
    BundleAdminOut,
    BundleEligibleIn,
    BundleIn,
    GiftRuleAdminOut,
    GiftRuleIn,
    UpsellAdminOut,
    UpsellIn,
)
from app.catalog.models import Category, Product, ProductVariant
from app.core.deps import DbSession
from app.core.errors import ApiError
from app.marketing.models import Bundle, BundleEligibility, GiftRule, Upsell

router = APIRouter(prefix="/api/admin", tags=["Administrace – marketing"])


def _bundle_out(b: Bundle) -> BundleAdminOut:
    return BundleAdminOut(
        id=b.id,
        slug=b.slug,
        name=b.name,
        description=b.description,
        item_count=b.item_count,
        price=b.price_halere,
        is_active=b.is_active,
        starts_at=b.starts_at,
        ends_at=b.ends_at,
        sort_order=b.sort_order,
        eligible=[BundleEligibleIn(product_id=e.product_id, surcharge=e.surcharge_halere) for e in b.eligible],
    )


def _apply_bundle(db, b: Bundle, data: BundleIn) -> None:
    for pid in {e.product_id for e in data.eligible}:
        if db.get(Product, pid) is None:
            raise ApiError(422, "invalid_product", f"Produkt {pid} neexistuje.")
    b.slug, b.name, b.description = data.slug, data.name, data.description
    b.item_count, b.price_halere = data.item_count, data.price
    b.is_active, b.starts_at, b.ends_at, b.sort_order = data.is_active, data.starts_at, data.ends_at, data.sort_order
    wanted: dict[int, BundleEligibleIn] = {e.product_id: e for e in data.eligible}
    # Update rows in place (a replace would violate the unique constraint before the delete).
    for row in list(b.eligible):
        if row.product_id in wanted:
            row.surcharge_halere = wanted.pop(row.product_id).surcharge
        else:
            b.eligible.remove(row)
    for pid, e in wanted.items():
        b.eligible.append(BundleEligibility(product_id=pid, surcharge_halere=e.surcharge))


@router.get("/bundles", response_model=list[BundleAdminOut])
def list_bundles(ctx: Admin, db: DbSession) -> list[BundleAdminOut]:
    return [_bundle_out(b) for b in db.scalars(select(Bundle).options(selectinload(Bundle.eligible)).order_by(Bundle.sort_order))]


@router.post("/bundles", response_model=BundleAdminOut, status_code=201)
def create_bundle(data: BundleIn, ctx: Admin, db: DbSession) -> BundleAdminOut:
    b = Bundle()
    _apply_bundle(db, b, data)
    db.add(b)
    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        raise ApiError(409, "slug_taken", "Balíček se stejnou URL už existuje.") from exc
    return _bundle_out(b)


@router.put("/bundles/{bundle_id}", response_model=BundleAdminOut)
def update_bundle(bundle_id: int, data: BundleIn, ctx: Admin, db: DbSession) -> BundleAdminOut:
    b = db.scalar(select(Bundle).where(Bundle.id == bundle_id).options(selectinload(Bundle.eligible)))
    if b is None:
        raise HTTPException(404, "Balíček nebyl nalezen.")
    _apply_bundle(db, b, data)
    db.flush()
    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        raise ApiError(409, "slug_taken", "Balíček se stejnou URL už existuje.") from exc
    return _bundle_out(b)


@router.delete("/bundles/{bundle_id}", status_code=204)
def delete_bundle(bundle_id: int, ctx: Admin, db: DbSession) -> None:
    b = db.get(Bundle, bundle_id)
    if b is None:
        raise HTTPException(404, "Balíček nebyl nalezen.")
    db.delete(b)
    db.commit()


def _check_product(db, pid: int) -> None:
    if db.get(Product, pid) is None:
        raise ApiError(422, "invalid_product", "Produkt neexistuje.")


def _upsell_out(u: Upsell) -> UpsellAdminOut:
    return UpsellAdminOut(
        id=u.id,
        name=u.name,
        headline=u.headline,
        description=u.description,
        offer_product_id=u.offer_product_id,
        price=u.price_halere,
        trigger_category_id=u.trigger_category_id,
        is_active=u.is_active,
        sort_order=u.sort_order,
    )


def _apply_upsell(db, u: Upsell, data: UpsellIn) -> None:
    _check_product(db, data.offer_product_id)
    if data.trigger_category_id is not None and db.get(Category, data.trigger_category_id) is None:
        raise ApiError(422, "invalid_category", "Kategorie neexistuje.")
    u.name, u.headline, u.description = data.name, data.headline, data.description
    u.offer_product_id, u.price_halere = data.offer_product_id, data.price
    u.trigger_category_id, u.is_active, u.sort_order = data.trigger_category_id, data.is_active, data.sort_order


@router.get("/upsells", response_model=list[UpsellAdminOut])
def list_upsells(ctx: Admin, db: DbSession) -> list[UpsellAdminOut]:
    return [_upsell_out(u) for u in db.scalars(select(Upsell).order_by(Upsell.sort_order, Upsell.id))]


@router.post("/upsells", response_model=UpsellAdminOut, status_code=201)
def create_upsell(data: UpsellIn, ctx: Admin, db: DbSession) -> UpsellAdminOut:
    u = Upsell()
    _apply_upsell(db, u, data)
    db.add(u)
    db.commit()
    return _upsell_out(u)


@router.put("/upsells/{upsell_id}", response_model=UpsellAdminOut)
def update_upsell(upsell_id: int, data: UpsellIn, ctx: Admin, db: DbSession) -> UpsellAdminOut:
    u = db.get(Upsell, upsell_id)
    if u is None:
        raise HTTPException(404, "Upsell nebyl nalezen.")
    _apply_upsell(db, u, data)
    db.commit()
    return _upsell_out(u)


@router.delete("/upsells/{upsell_id}", status_code=204)
def delete_upsell(upsell_id: int, ctx: Admin, db: DbSession) -> None:
    u = db.get(Upsell, upsell_id)
    if u is None:
        raise HTTPException(404, "Upsell nebyl nalezen.")
    db.delete(u)
    db.commit()


def _gift_out(g: GiftRule) -> GiftRuleAdminOut:
    return GiftRuleAdminOut(
        id=g.id,
        name=g.name,
        description=g.description,
        threshold=g.threshold_halere,
        gift_product_id=g.gift_product_id,
        gift_variant_id=g.gift_variant_id,
        is_active=g.is_active,
        starts_at=g.starts_at,
        ends_at=g.ends_at,
    )


def _apply_gift(db, g: GiftRule, data: GiftRuleIn) -> None:
    _check_product(db, data.gift_product_id)
    if data.gift_variant_id is not None:
        v = db.get(ProductVariant, data.gift_variant_id)
        if v is None or v.product_id != data.gift_product_id:
            raise ApiError(422, "invalid_variant", "Varianta nepatří k dárku.")
    g.name, g.description, g.threshold_halere = data.name, data.description, data.threshold
    g.gift_product_id, g.gift_variant_id = data.gift_product_id, data.gift_variant_id
    g.is_active, g.starts_at, g.ends_at = data.is_active, data.starts_at, data.ends_at


@router.get("/gifts", response_model=list[GiftRuleAdminOut])
def list_gifts(ctx: Admin, db: DbSession) -> list[GiftRuleAdminOut]:
    return [_gift_out(g) for g in db.scalars(select(GiftRule).order_by(GiftRule.threshold_halere))]


@router.post("/gifts", response_model=GiftRuleAdminOut, status_code=201)
def create_gift(data: GiftRuleIn, ctx: Admin, db: DbSession) -> GiftRuleAdminOut:
    g = GiftRule()
    _apply_gift(db, g, data)
    db.add(g)
    db.commit()
    return _gift_out(g)


@router.put("/gifts/{gift_id}", response_model=GiftRuleAdminOut)
def update_gift(gift_id: int, data: GiftRuleIn, ctx: Admin, db: DbSession) -> GiftRuleAdminOut:
    g = db.get(GiftRule, gift_id)
    if g is None:
        raise HTTPException(404, "Dárek nebyl nalezen.")
    _apply_gift(db, g, data)
    db.commit()
    return _gift_out(g)


@router.delete("/gifts/{gift_id}", status_code=204)
def delete_gift(gift_id: int, ctx: Admin, db: DbSession) -> None:
    g = db.get(GiftRule, gift_id)
    if g is None:
        raise HTTPException(404, "Dárek nebyl nalezen.")
    db.delete(g)
    db.commit()
