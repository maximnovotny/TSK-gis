"""Admin: products, variants, media, categories, prices."""

from __future__ import annotations

from fastapi import APIRouter, File, Form, HTTPException, UploadFile
from sqlalchemy import delete, func, select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session, selectinload

from app.admin.deps import Admin
from app.admin.schemas import (
    CategoryAdminOut,
    CategoryIn,
    MediaAdminOut,
    MediaLinkIn,
    MediaPatchIn,
    PriceHistoryOut,
    ProductAdminOut,
    ProductIn,
    ProductRowOut,
    VariantAdminOut,
)
from app.catalog import prices
from app.catalog.models import Category, Product, ProductMedia, ProductRelation, ProductVariant
from app.characters.models import Character
from app.core.deps import DbSession, Now
from app.core.errors import ApiError
from app.media import service as media_service
from app.orders.models import OrderItem

router = APIRouter(prefix="/api/admin", tags=["Administrace – produkty"])

PRICE_FIELDS = ("price_halere", "sale_price_halere", "sale_starts_at", "sale_ends_at")


def _load(db: Session, product_id: int) -> Product:
    p = db.scalar(
        select(Product)
        .where(Product.id == product_id)
        .options(
            selectinload(Product.variants),
            selectinload(Product.media),
            selectinload(Product.price_history),
            selectinload(Product.category),
        )
    )
    if p is None:
        raise HTTPException(404, "Produkt nebyl nalezen.")
    return p


def _out(db: Session, p: Product, now) -> ProductAdminOut:
    rel = db.execute(
        select(ProductRelation.related_product_id, ProductRelation.kind)
        .where(ProductRelation.product_id == p.id)
        .order_by(ProductRelation.sort_order)
    ).all()
    default = prices.default_variant(p)
    return ProductAdminOut(
        id=p.id,
        slug=p.slug,
        name=p.name,
        short_description=p.short_description,
        description=p.description,
        story=p.story,
        category_id=p.category_id,
        category_name=p.category.name if p.category else None,
        character_id=p.character_id,
        collector_number=p.collector_number,
        price=p.price_halere,
        sale_price=p.sale_price_halere,
        sale_starts_at=p.sale_starts_at,
        sale_ends_at=p.sale_ends_at,
        current_price=prices.unit_price(p, default, now),
        reference_price=prices.reference_price(p, now),
        availability=p.availability,
        production_days_min=p.production_days_min,
        production_days_max=p.production_days_max,
        max_per_order=p.max_per_order,
        dimensions=p.dimensions,
        material=p.material,
        production_info=p.production_info,
        safety_info=p.safety_info,
        placeholder_kind=p.placeholder_kind,
        placeholder_color=p.placeholder_color,
        status=p.status,
        is_featured=p.is_featured,
        is_demo=p.is_demo,
        sort_order=p.sort_order,
        created_at=p.created_at,
        updated_at=p.updated_at,
        variants=[
            VariantAdminOut(
                id=v.id,
                name=v.name,
                color_name=v.color_name,
                color_hex=v.color_hex,
                size_label=v.size_label,
                price_delta=v.price_delta_halere,
                availability=v.availability,
                sku=v.sku,
                is_default=v.is_default,
                is_active=v.is_active,
                sort_order=v.sort_order,
            )
            for v in p.variants
        ],
        media=[_media_out(m) for m in p.media],
        recommended_ids=[r for r, k in rel if k == "recommended"],
        accessory_ids=[r for r, k in rel if k == "accessory"],
        price_history=[
            PriceHistoryOut(
                regular_price=h.regular_price_halere,
                sale_price=h.sale_price_halere,
                sale_starts_at=h.sale_starts_at,
                sale_ends_at=h.sale_ends_at,
                changed_at=h.changed_at,
                changed_by=h.changed_by,
            )
            for h in sorted(p.price_history, key=lambda h: h.changed_at, reverse=True)
        ],
    )


def _media_out(m: ProductMedia) -> MediaAdminOut:
    return MediaAdminOut(
        id=m.id,
        media_type=m.media_type,
        url=m.url,
        poster_url=m.poster_url,
        alt=m.alt,
        variant_id=m.variant_id,
        width=m.width,
        height=m.height,
        sort_order=m.sort_order,
    )


def _validate_refs(db: Session, data: ProductIn) -> None:
    if data.category_id is not None and db.get(Category, data.category_id) is None:
        raise ApiError(422, "invalid_category", "Kategorie neexistuje.")
    if data.character_id is not None and db.get(Character, data.character_id) is None:
        raise ApiError(422, "invalid_character", "Postavička neexistuje.")
    if data.sale_price is not None and data.sale_price >= data.price:
        raise ApiError(422, "invalid_sale", "Akční cena musí být nižší než běžná cena.")
    if data.sale_starts_at and data.sale_ends_at and data.sale_ends_at <= data.sale_starts_at:
        raise ApiError(422, "invalid_sale", "Konec akce musí být po jejím začátku.")
    if (
        data.production_days_min is not None
        and data.production_days_max is not None
        and data.production_days_max < data.production_days_min
    ):
        raise ApiError(422, "invalid_days", "Maximální výrobní doba je kratší než minimální.")
    defaults = [v for v in data.variants if v.is_default and v.is_active]
    if len(defaults) > 1:
        raise ApiError(422, "invalid_variants", "Výchozí může být jen jedna varianta.")


def _apply(db: Session, p: Product, data: ProductIn, actor: str, now) -> None:
    before = tuple(getattr(p, f) for f in PRICE_FIELDS) if p.id else None
    p.slug = data.slug
    p.name = data.name
    p.short_description = data.short_description
    p.description = data.description
    p.story = data.story
    p.category_id = data.category_id
    p.character_id = data.character_id
    p.collector_number = data.collector_number or None
    p.price_halere = data.price
    p.sale_price_halere = data.sale_price
    p.sale_starts_at = (data.sale_starts_at or now) if data.sale_price is not None else None
    p.sale_ends_at = data.sale_ends_at if data.sale_price is not None else None
    p.availability = data.availability
    p.production_days_min = data.production_days_min
    p.production_days_max = data.production_days_max
    p.max_per_order = data.max_per_order
    p.dimensions = data.dimensions
    p.material = data.material
    p.production_info = data.production_info
    p.safety_info = data.safety_info
    p.placeholder_kind = data.placeholder_kind
    p.placeholder_color = data.placeholder_color
    p.status = data.status
    p.is_featured = data.is_featured
    p.is_demo = data.is_demo
    p.sort_order = data.sort_order

    # Variants: update by id, create new, remove the ones not sent.
    existing = {v.id: v for v in p.variants}
    keep: list[ProductVariant] = []
    for i, vin in enumerate(data.variants):
        v = existing.get(vin.id) if vin.id else None
        if vin.id and v is None:
            raise ApiError(422, "invalid_variants", "Varianta nepatří k tomuto produktu.")
        if v is None:
            v = ProductVariant()
        v.name = vin.name
        v.color_name = vin.color_name or None
        v.color_hex = vin.color_hex or None
        v.size_label = vin.size_label or None
        v.price_delta_halere = vin.price_delta
        v.availability = vin.availability
        v.sku = vin.sku or None
        v.is_default = vin.is_default
        v.is_active = vin.is_active
        v.sort_order = vin.sort_order or i
        keep.append(v)
    p.variants = keep

    after = tuple(getattr(p, f) for f in PRICE_FIELDS)
    if before != after:
        prices.record_price(p, actor, now)


def _set_relations(db: Session, p: Product, data: ProductIn) -> None:
    db.execute(delete(ProductRelation).where(ProductRelation.product_id == p.id))
    for kind, ids in (("recommended", data.recommended_ids), ("accessory", data.accessory_ids)):
        for i, rid in enumerate(dict.fromkeys(ids)):
            if rid != p.id and db.get(Product, rid) is not None:
                db.add(ProductRelation(product_id=p.id, related_product_id=rid, kind=kind, sort_order=i))


@router.get("/products", response_model=list[ProductRowOut])
def list_products(ctx: Admin, db: DbSession, now: Now, include_archived: bool = False) -> list[ProductRowOut]:
    stmt = select(Product).options(
        selectinload(Product.variants), selectinload(Product.media), selectinload(Product.category)
    ).order_by(Product.sort_order, Product.id)
    if not include_archived:
        stmt = stmt.where(Product.status != "archived")
    rows = []
    for p in db.scalars(stmt):
        default = prices.default_variant(p)
        rows.append(
            ProductRowOut(
                id=p.id,
                slug=p.slug,
                name=p.name,
                category_name=p.category.name if p.category else None,
                price=p.price_halere,
                current_price=prices.unit_price(p, default, now),
                sale_active=prices.sale_active(p, now),
                availability=p.availability,
                status=p.status,
                is_featured=p.is_featured,
                is_demo=p.is_demo,
                variant_count=len(p.variants),
                media_count=len(p.media),
            )
        )
    return rows


@router.get("/products/{product_id}", response_model=ProductAdminOut)
def get_product(product_id: int, ctx: Admin, db: DbSession, now: Now) -> ProductAdminOut:
    return _out(db, _load(db, product_id), now)


@router.post("/products", response_model=ProductAdminOut, status_code=201)
def create_product(data: ProductIn, ctx: Admin, db: DbSession, now: Now) -> ProductAdminOut:
    _validate_refs(db, data)
    p = Product(created_at=now)
    _apply(db, p, data, ctx.actor, now)
    db.add(p)
    try:
        db.flush()
    except IntegrityError as exc:
        db.rollback()
        raise ApiError(409, "slug_taken", "Produkt se stejnou URL (slug) už existuje.") from exc
    _set_relations(db, p, data)
    db.commit()
    return _out(db, _load(db, p.id), now)


@router.put("/products/{product_id}", response_model=ProductAdminOut)
def update_product(product_id: int, data: ProductIn, ctx: Admin, db: DbSession, now: Now) -> ProductAdminOut:
    p = _load(db, product_id)
    _validate_refs(db, data)
    _apply(db, p, data, ctx.actor, now)
    try:
        db.flush()
    except IntegrityError as exc:
        db.rollback()
        raise ApiError(409, "slug_taken", "Produkt se stejnou URL (slug) už existuje.") from exc
    _set_relations(db, p, data)
    db.commit()
    return _out(db, _load(db, p.id), now)


@router.post("/products/{product_id}/archive", response_model=ProductAdminOut)
def archive_product(product_id: int, ctx: Admin, db: DbSession, now: Now) -> ProductAdminOut:
    p = _load(db, product_id)
    p.status = "archived"
    db.commit()
    return _out(db, p, now)


@router.delete("/products/{product_id}", status_code=204)
def delete_product(product_id: int, ctx: Admin, db: DbSession) -> None:
    p = _load(db, product_id)
    used = db.scalar(select(func.count(OrderItem.id)).where(OrderItem.product_id == p.id))
    if used:
        raise ApiError(409, "product_in_orders", "Produkt je v objednávkách – můžeš ho jen archivovat.")
    for m in p.media:
        media_service.delete_stored(m.url)
    db.delete(p)
    db.commit()


# --- media -----------------------------------------------------------------


@router.post("/products/{product_id}/media", response_model=MediaAdminOut, status_code=201)
async def upload_media(
    product_id: int,
    ctx: Admin,
    db: DbSession,
    file: UploadFile = File(...),
    alt: str = Form(""),
    variant_id: int | None = Form(None),
) -> MediaAdminOut:
    p = _load(db, product_id)
    data = await file.read(media_service.MAX_VIDEO_MB * 1024 * 1024 + 1)
    ctype = (file.content_type or "").lower()
    stored = media_service.store_video(data) if ctype.startswith("video/") else media_service.store_image(data)
    if variant_id is not None and variant_id not in {v.id for v in p.variants}:
        variant_id = None
    m = ProductMedia(
        url=stored.url,
        media_type=stored.media_type,
        alt=alt.strip()[:300] or p.name,
        variant_id=variant_id,
        width=stored.width,
        height=stored.height,
        sort_order=len(p.media),
    )
    p.media.append(m)
    db.commit()
    return _media_out(m)


@router.post("/products/{product_id}/media/link", response_model=MediaAdminOut, status_code=201)
def link_media(product_id: int, data: MediaLinkIn, ctx: Admin, db: DbSession) -> MediaAdminOut:
    """Attach a file placed in frontend /public/images/... (or an https URL)."""
    p = _load(db, product_id)
    m = ProductMedia(
        url=data.url,
        media_type=data.media_type,
        poster_url=data.poster_url,
        alt=data.alt or p.name,
        variant_id=data.variant_id if data.variant_id in {v.id for v in p.variants} else None,
        sort_order=len(p.media),
    )
    p.media.append(m)
    db.commit()
    return _media_out(m)


def _media(db: Session, product_id: int, media_id: int) -> ProductMedia:
    m = db.get(ProductMedia, media_id)
    if m is None or m.product_id != product_id:
        raise HTTPException(404, "Soubor nebyl nalezen.")
    return m


@router.patch("/products/{product_id}/media/{media_id}", response_model=MediaAdminOut)
def patch_media(product_id: int, media_id: int, data: MediaPatchIn, ctx: Admin, db: DbSession) -> MediaAdminOut:
    m = _media(db, product_id, media_id)
    if data.alt is not None:
        m.alt = data.alt
    if "variant_id" in data.model_fields_set:
        m.variant_id = data.variant_id
    if data.sort_order is not None:
        m.sort_order = data.sort_order
    db.commit()
    return _media_out(m)


@router.delete("/products/{product_id}/media/{media_id}", status_code=204)
def delete_media(product_id: int, media_id: int, ctx: Admin, db: DbSession) -> None:
    m = _media(db, product_id, media_id)
    media_service.delete_stored(m.url)
    db.delete(m)
    db.commit()


# --- categories ------------------------------------------------------------


def _cat_out(c: Category) -> CategoryAdminOut:
    return CategoryAdminOut(
        id=c.id,
        slug=c.slug,
        name=c.name,
        description=c.description,
        kind=c.kind,
        accent_color=c.accent_color,
        placeholder_kind=c.placeholder_kind,
        sort_order=c.sort_order,
        is_active=c.is_active,
    )


@router.get("/categories", response_model=list[CategoryAdminOut])
def list_categories(ctx: Admin, db: DbSession) -> list[CategoryAdminOut]:
    return [_cat_out(c) for c in db.scalars(select(Category).order_by(Category.sort_order, Category.id))]


@router.post("/categories", response_model=CategoryAdminOut, status_code=201)
def create_category(data: CategoryIn, ctx: Admin, db: DbSession) -> CategoryAdminOut:
    c = Category(**data.model_dump())
    db.add(c)
    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        raise ApiError(409, "slug_taken", "Kategorie se stejnou URL už existuje.") from exc
    return _cat_out(c)


@router.put("/categories/{category_id}", response_model=CategoryAdminOut)
def update_category(category_id: int, data: CategoryIn, ctx: Admin, db: DbSession) -> CategoryAdminOut:
    c = db.get(Category, category_id)
    if c is None:
        raise HTTPException(404, "Kategorie nebyla nalezena.")
    for k, v in data.model_dump().items():
        setattr(c, k, v)
    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        raise ApiError(409, "slug_taken", "Kategorie se stejnou URL už existuje.") from exc
    return _cat_out(c)
