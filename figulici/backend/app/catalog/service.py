"""Read-side catalog queries and serialisation."""

from __future__ import annotations

import unicodedata
from collections.abc import Iterable
from datetime import datetime

from sqlalchemy import func, select
from sqlalchemy.orm import Session, selectinload

from app.cart.pricing import primary_media
from app.cart.schemas import MediaOut
from app.catalog import prices
from app.catalog.models import Category, Product, ProductRelation
from app.catalog.schemas import (
    BundleRef,
    CategoryOut,
    CategoryRef,
    CharacterRef,
    ColorOut,
    PriceRange,
    ProductCardOut,
    ProductDetailOut,
    ProductListOut,
    UpsellOfferOut,
    VariantOut,
)
from app.marketing.models import Bundle, BundleEligibility, Upsell

AVAILABILITY_RANK = {"in_stock": 0, "made_to_order": 1, "unavailable": 2}

PRODUCT_LOAD = (
    selectinload(Product.variants),
    selectinload(Product.media),
    selectinload(Product.category),
    selectinload(Product.character),
    selectinload(Product.price_history),
)


def czech_key(text: str) -> tuple:
    """Accent-insensitive sort key that keeps č/ř/š/ž after their base letter."""
    out = []
    for ch in text.casefold():
        base = unicodedata.normalize("NFD", ch)[0]
        hacek = ch in "čřšž"
        out.append((base, 1 if hacek else 0))
    return tuple(out)


def public_products(db: Session) -> list[Product]:
    stmt = select(Product).where(Product.status == "active").options(*PRODUCT_LOAD)
    return list(db.scalars(stmt))


def _best_availability(product: Product) -> str:
    variants = prices.active_variants(product)
    if not variants:
        return prices.availability(product)
    return min((prices.availability(product, v) for v in variants), key=AVAILABILITY_RANK.__getitem__)


def card(product: Product, now: datetime) -> ProductCardOut:
    variants = prices.active_variants(product)
    default = prices.default_variant(product)
    # Card prices describe the cheapest orderable variant ("od 149 Kč").
    orderable = [v for v in variants if prices.availability(product, v) != "unavailable"] or variants
    display = min(
        orderable,
        key=lambda v: (prices.unit_price(product, v, now), v is not default),
        default=None,
    )
    variant_prices = {prices.unit_price(product, v, now) for v in variants} or {
        prices.unit_price(product, None, now)
    }
    colors: list[ColorOut] = []
    seen_colors: set[str] = set()
    sizes: list[str] = []
    for v in variants:
        if v.color_name and v.color_hex and v.color_name not in seen_colors:
            seen_colors.add(v.color_name)
            colors.append(ColorOut(name=v.color_name, hex=v.color_hex))
        if v.size_label and v.size_label not in sizes:
            sizes.append(v.size_label)
    ref = prices.reference_price(product, now)
    return ProductCardOut(
        id=product.id,
        slug=product.slug,
        name=product.name,
        short_description=product.short_description,
        category=CategoryRef(slug=product.category.slug, name=product.category.name)
        if product.category
        else None,
        character_name=product.character.name if product.character else None,
        collector_number=product.collector_number,
        price=prices.unit_price(product, display, now),
        regular_price=prices.regular_unit_price(product, display),
        reference_price=(ref + (display.price_delta_halere if display else 0)) if ref is not None else None,
        sale_active=prices.sale_active(product, now),
        price_varies=len(variant_prices) > 1,
        availability=_best_availability(product),
        production_days_min=product.production_days_min,
        production_days_max=product.production_days_max,
        image=primary_media(product, default),
        placeholder_kind=product.placeholder_kind,
        placeholder_color=(default.color_hex if default and default.color_hex else product.placeholder_color),
        colors=colors,
        sizes=sizes,
        default_variant_id=default.id if default else None,
        variant_count=len(variants),
        is_featured=product.is_featured,
        is_demo=product.is_demo,
        created_at=product.created_at,
    )


def _matches_query(product: Product, q: str) -> bool:
    def norm(s: str) -> str:
        return "".join(
            c for c in unicodedata.normalize("NFD", s.casefold()) if unicodedata.category(c) != "Mn"
        )

    needle = norm(q.strip())
    hay = " ".join(
        [
            product.name,
            product.short_description,
            product.character.name if product.character else "",
            product.category.name if product.category else "",
            " ".join(v.name for v in product.variants),
        ]
    )
    return all(part in norm(hay) for part in needle.split())


def list_products(
    db: Session,
    now: datetime,
    *,
    category: str | None = None,
    q: str | None = None,
    min_price: int | None = None,
    max_price: int | None = None,
    size: str | None = None,
    availability: str | None = None,
    featured: bool | None = None,
    sort: str = "recommended",
    limit: int | None = None,
) -> ProductListOut:
    products = public_products(db)
    all_cards = {p.id: card(p, now) for p in products}

    def keep(p: Product) -> bool:
        c = all_cards[p.id]
        if category and (not p.category or p.category.slug != category):
            return False
        if q and not _matches_query(p, q):
            return False
        if min_price is not None and c.price < min_price:
            return False
        if max_price is not None and c.price > max_price:
            return False
        if size and size not in c.sizes:
            return False
        if availability == "available" and c.availability == "unavailable":
            return False
        if availability in ("in_stock", "made_to_order") and c.availability != availability:
            return False
        return not (featured and not p.is_featured)

    filtered = [p for p in products if keep(p)]
    sorters = {
        "price_asc": lambda p: (all_cards[p.id].price, czech_key(p.name)),
        "price_desc": lambda p: (-all_cards[p.id].price, czech_key(p.name)),
        "name": lambda p: czech_key(p.name),
        "newest": lambda p: (-p.created_at.timestamp(), p.id),
        "recommended": lambda p: (not p.is_featured, p.sort_order, czech_key(p.name)),
    }
    filtered.sort(key=sorters.get(sort, sorters["recommended"]))
    items = [all_cards[p.id] for p in filtered]
    total = len(items)
    if limit:
        items = items[:limit]

    scope = [p for p in products if not category or (p.category and p.category.slug == category)]
    sizes: list[str] = []
    for p in scope:
        for s in all_cards[p.id].sizes:
            if s not in sizes:
                sizes.append(s)
    scope_prices = [all_cards[p.id].price for p in scope]
    return ProductListOut(
        items=items,
        total=total,
        sizes=sizes,
        price_range=PriceRange(min=min(scope_prices), max=max(scope_prices)) if scope_prices else None,
        categories=list_categories(db),
    )


def list_categories(db: Session) -> list[CategoryOut]:
    counts = dict(
        db.execute(
            select(Product.category_id, func.count(Product.id))
            .where(Product.status == "active")
            .group_by(Product.category_id)
        ).all()
    )
    cats = db.scalars(
        select(Category).where(Category.is_active.is_(True)).order_by(Category.sort_order, Category.id)
    )
    return [
        CategoryOut(
            id=c.id,
            slug=c.slug,
            name=c.name,
            description=c.description,
            kind=c.kind,
            accent_color=c.accent_color,
            placeholder_kind=c.placeholder_kind,
            product_count=counts.get(c.id, 0),
        )
        for c in cats
    ]


def variants_out(product: Product, now: datetime) -> list[VariantOut]:
    ref = prices.reference_price(product, now)
    default = prices.default_variant(product)
    return [
        VariantOut(
            id=v.id,
            name=v.name,
            color_name=v.color_name,
            color_hex=v.color_hex,
            size_label=v.size_label,
            price=prices.unit_price(product, v, now),
            regular_price=prices.regular_unit_price(product, v),
            price_delta=v.price_delta_halere,
            reference_price=(ref + v.price_delta_halere) if ref is not None else None,
            availability=prices.availability(product, v),
            is_default=default is not None and default.id == v.id,
            image=next(
                (
                    MediaOut(url=m.url, alt=m.alt or product.name, width=m.width, height=m.height)
                    for m in product.media
                    if m.variant_id == v.id and m.media_type == "image"
                ),
                None,
            ),
        )
        for v in prices.active_variants(product)
    ]


def _cards_for(db: Session, ids: Iterable[int], now: datetime) -> list[ProductCardOut]:
    ids = list(ids)
    if not ids:
        return []
    products = {
        p.id: p
        for p in db.scalars(
            select(Product).where(Product.id.in_(ids), Product.status == "active").options(*PRODUCT_LOAD)
        )
    }
    return [card(products[i], now) for i in ids if i in products]


def product_detail(db: Session, slug: str, now: datetime) -> ProductDetailOut | None:
    product = db.scalar(
        select(Product).where(Product.slug == slug, Product.status == "active").options(*PRODUCT_LOAD)
    )
    if product is None:
        return None
    base = card(product, now)

    variants = variants_out(product, now)
    media = [
        MediaOut(
            url=m.url,
            alt=m.alt or product.name,
            media_type=m.media_type,
            poster_url=m.poster_url,
            width=m.width,
            height=m.height,
        )
        for m in product.media
    ]

    relations = db.execute(
        select(ProductRelation.related_product_id, ProductRelation.kind)
        .where(ProductRelation.product_id == product.id)
        .order_by(ProductRelation.sort_order)
    ).all()
    recommended_ids = [r for r, k in relations if k == "recommended"]
    accessory_ids = [r for r, k in relations if k == "accessory"]
    recommended = _cards_for(db, recommended_ids, now)
    if not recommended:
        same_cat = [
            p.id
            for p in public_products(db)
            if p.id != product.id and p.category_id == product.category_id
        ][:4]
        others = [p.id for p in public_products(db) if p.id != product.id and p.is_featured]
        recommended = _cards_for(db, list(dict.fromkeys(same_cat + others))[:4], now)

    upsells: list[UpsellOfferOut] = []
    for u in db.scalars(select(Upsell).where(Upsell.is_active.is_(True)).order_by(Upsell.sort_order)):
        if u.offer_product_id == product.id:
            continue
        if u.trigger_category_id is not None and u.trigger_category_id != product.category_id:
            continue
        offer_cards = _cards_for(db, [u.offer_product_id], now)
        if not offer_cards or offer_cards[0].availability == "unavailable":
            continue
        oc = offer_cards[0]
        upsells.append(
            UpsellOfferOut(
                id=u.id,
                headline=u.headline,
                description=u.description,
                price=min(u.price_halere, oc.price),
                regular_price=oc.price,
                product=oc,
            )
        )

    bundles = [
        BundleRef(slug=b.slug, name=b.name, item_count=b.item_count, price=b.price_halere)
        for b in db.scalars(
            select(Bundle)
            .join(BundleEligibility)
            .where(BundleEligibility.product_id == product.id, Bundle.is_active.is_(True))
            .order_by(Bundle.sort_order)
        )
    ]
    character = product.character if product.character and product.character.is_published else None
    return ProductDetailOut(
        **base.model_dump(),
        description=product.description,
        story=product.story or (character.story if character else ""),
        character=CharacterRef(
            slug=character.slug,
            name=character.name,
            tagline=character.tagline,
            short_story=character.short_story,
        )
        if character
        else None,
        dimensions=product.dimensions,
        material=product.material,
        production_info=product.production_info,
        safety_info=product.safety_info,
        max_per_order=product.max_per_order,
        media=media,
        variants=variants,
        upsells=upsells,
        recommended=recommended,
        accessories=_cards_for(db, accessory_ids, now),
        bundles=bundles,
    )
