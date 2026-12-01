"""Server-side cart pricing engine – the single source of truth for prices.

Used by:
* POST /api/cart/quote – live totals for the cart drawer, cart and checkout,
* order creation – the same calculation, then snapshotted into OrderItems.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime

from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from app.cart.schemas import (
    BundleLineIn,
    CartIn,
    GiftProgressOut,
    LineErrorOut,
    MediaOut,
    ProductLineIn,
    QuoteComponentOut,
    QuoteLineOut,
    QuoteOut,
    UpsellLineIn,
)
from app.catalog import prices
from app.catalog.models import Product, ProductVariant
from app.marketing.models import Bundle, GiftRule, Upsell

MESSAGES = {
    "product_not_found": "Tento produkt už v nabídce není.",
    "product_unavailable": "Tento produkt je momentálně nedostupný.",
    "variant_required": "Vyber prosím variantu.",
    "variant_not_found": "Zvolená varianta už není k dispozici.",
    "variant_unavailable": "Zvolená varianta je momentálně nedostupná.",
    "quantity_limit": "Překročen maximální počet kusů v jedné objednávce.",
    "bundle_not_found": "Tento balíček už není v nabídce.",
    "bundle_item_count": "Balíček nemá správný počet Figulíků.",
    "bundle_item_not_eligible": "Tento Figulík nelze do balíčku zařadit.",
    "upsell_not_found": "Tato nabídka už neplatí.",
    "upsell_not_eligible": "Zvýhodněný doplněk lze objednat jen spolu s Figulíkem.",
    "upsell_limit": "Zvýhodněných doplňků může být nejvýš tolik, kolik je Figulíků v košíku.",
    "empty_cart": "Košík je prázdný.",
}


def err(code: str) -> LineErrorOut:
    return LineErrorOut(code=code, message=MESSAGES[code])


def primary_media(product: Product, variant: ProductVariant | None = None) -> MediaOut | None:
    media = [m for m in product.media if m.media_type == "image"]
    if variant is not None:
        for m in media:
            if m.variant_id == variant.id:
                return MediaOut(url=m.url, alt=m.alt or product.name, width=m.width, height=m.height)
    for m in media:
        if m.variant_id is None:
            return MediaOut(url=m.url, alt=m.alt or product.name, width=m.width, height=m.height)
    if media:
        m = media[0]
        return MediaOut(url=m.url, alt=m.alt or product.name, width=m.width, height=m.height)
    return None


def _variant_color(product: Product, variant: ProductVariant | None) -> str:
    if variant is not None and variant.color_hex:
        return variant.color_hex
    return product.placeholder_color


def _within(start: datetime | None, end: datetime | None, now: datetime) -> bool:
    return (start is None or start <= now) and (end is None or now < end)


@dataclass
class _Resolved:
    """Product + variant after validation (variant may be None for variant-less products)."""

    product: Product | None
    variant: ProductVariant | None
    errors: list[LineErrorOut] = field(default_factory=list)


class PricingEngine:
    def __init__(self, db: Session, now: datetime):
        self.db = db
        self.now = now
        self._products: dict[int, Product] = {}
        self._bundles: dict[int, Bundle] = {}
        self._upsells: dict[int, Upsell] = {}

    # -- loading ---------------------------------------------------------
    def _preload(self, cart: CartIn) -> None:
        product_ids: set[int] = set()
        bundle_ids: set[int] = set()
        upsell_ids: set[int] = set()
        for line in cart.lines:
            if isinstance(line, ProductLineIn):
                product_ids.add(line.product_id)
            elif isinstance(line, BundleLineIn):
                bundle_ids.add(line.bundle_id)
                product_ids.update(i.product_id for i in line.items)
            elif isinstance(line, UpsellLineIn):
                upsell_ids.add(line.upsell_id)

        if bundle_ids:
            for b in self.db.scalars(
                select(Bundle).where(Bundle.id.in_(bundle_ids)).options(selectinload(Bundle.eligible))
            ):
                self._bundles[b.id] = b
        if upsell_ids:
            for u in self.db.scalars(select(Upsell).where(Upsell.id.in_(upsell_ids))):
                self._upsells[u.id] = u
                product_ids.add(u.offer_product_id)
        self._load_products(product_ids)

    def _load_products(self, ids: set[int]) -> None:
        missing = ids - set(self._products)
        if not missing:
            return
        stmt = (
            select(Product)
            .where(Product.id.in_(missing))
            .options(
                selectinload(Product.variants),
                selectinload(Product.media),
                selectinload(Product.price_history),
            )
        )
        for p in self.db.scalars(stmt):
            self._products[p.id] = p

    def product(self, product_id: int) -> Product | None:
        if product_id not in self._products:
            self._load_products({product_id})
        return self._products.get(product_id)

    # -- validation helpers ----------------------------------------------
    def _resolve(self, product_id: int, variant_id: int | None, use_default: bool = False) -> _Resolved:
        product = self.product(product_id)
        if product is None or product.status == "archived":
            return _Resolved(None, None, [err("product_not_found")])
        variants = prices.active_variants(product)
        variant: ProductVariant | None = None
        errors: list[LineErrorOut] = []
        if variant_id is not None:
            variant = next((v for v in product.variants if v.id == variant_id), None)
            if variant is None:
                return _Resolved(product, None, [err("variant_not_found")])
        elif variants:
            if len(variants) == 1:
                variant = variants[0]
            elif use_default:
                variant = prices.default_variant(product)
            else:
                return _Resolved(product, None, [err("variant_required")])
        state = prices.availability(product, variant)
        if state == "unavailable":
            if product.status != "active":
                errors.append(err("product_unavailable"))
            elif variant is not None and (not variant.is_active or variant.availability == "unavailable"):
                errors.append(err("variant_unavailable"))
            else:
                errors.append(err("product_unavailable"))
        return _Resolved(product, variant, errors)

    # -- line pricing ----------------------------------------------------
    def _price_product_line(self, line: ProductLineIn) -> QuoteLineOut:
        r = self._resolve(line.product_id, line.variant_id)
        p, v = r.product, r.variant
        errors = list(r.errors)
        if p is None:
            return self._broken_line(line.id, "product", line.quantity, errors)
        max_q = max(1, p.max_per_order)
        if line.quantity > max_q:
            errors.append(err("quantity_limit"))
        unit = prices.unit_price(p, v, self.now)
        regular = prices.regular_unit_price(p, v)
        return QuoteLineOut(
            line_id=line.id,
            type="product",
            title=p.name,
            product_id=p.id,
            product_slug=p.slug,
            variant_id=v.id if v else None,
            variant_name=v.name if v else None,
            quantity=line.quantity,
            max_quantity=max_q,
            unit_price=unit,
            regular_unit_price=regular,
            line_total=unit * line.quantity,
            savings=max(0, regular - unit) * line.quantity,
            availability=prices.availability(p, v),
            production_days_min=p.production_days_min,
            production_days_max=p.production_days_max,
            placeholder_kind=p.placeholder_kind,
            placeholder_color=_variant_color(p, v),
            image=primary_media(p, v),
            is_demo=p.is_demo,
            errors=errors,
        )

    def _price_bundle_line(self, line: BundleLineIn) -> QuoteLineOut:
        bundle = self._bundles.get(line.bundle_id)
        if bundle is None or not bundle.is_active or not _within(bundle.starts_at, bundle.ends_at, self.now):
            return self._broken_line(line.id, "bundle", line.quantity, [err("bundle_not_found")])
        errors: list[LineErrorOut] = []
        if len(line.items) != bundle.item_count:
            errors.append(err("bundle_item_count"))
        eligible = {e.product_id: e.surcharge_halere for e in bundle.eligible}
        components: list[QuoteComponentOut] = []
        regular_sum = 0
        surcharge_sum = 0
        days_min: list[int] = []
        days_max: list[int] = []
        any_demo = False
        for item in line.items:
            r = self._resolve(item.product_id, item.variant_id)
            c_errors = list(r.errors)
            p, v = r.product, r.variant
            if p is not None and item.product_id not in eligible:
                c_errors.append(err("bundle_item_not_eligible"))
            if p is None:
                components.append(
                    QuoteComponentOut(
                        product_id=item.product_id,
                        variant_id=item.variant_id,
                        product_slug=None,
                        title="Neznámý produkt",
                        variant_name=None,
                        regular_unit_price=0,
                        surcharge=0,
                        availability="unavailable",
                        placeholder_kind="generic",
                        placeholder_color="#5421A6",
                        image=None,
                        errors=c_errors,
                    )
                )
                errors.extend(c_errors)
                continue
            surcharge = eligible.get(p.id, 0)
            reg = prices.unit_price(p, v, self.now)  # what the item costs on its own today
            regular_sum += reg
            surcharge_sum += surcharge
            any_demo = any_demo or p.is_demo
            if p.production_days_min is not None:
                days_min.append(p.production_days_min)
            if p.production_days_max is not None:
                days_max.append(p.production_days_max)
            components.append(
                QuoteComponentOut(
                    product_id=p.id,
                    variant_id=v.id if v else None,
                    product_slug=p.slug,
                    title=p.name,
                    variant_name=v.name if v else None,
                    regular_unit_price=reg,
                    surcharge=surcharge,
                    availability=prices.availability(p, v),
                    placeholder_kind=p.placeholder_kind,
                    placeholder_color=_variant_color(p, v),
                    image=primary_media(p, v),
                    errors=c_errors,
                )
            )
            errors.extend(c_errors)
        # The bundle must never cost more than buying the same items separately.
        bundle_unit = bundle.price_halere + surcharge_sum
        unit = min(bundle_unit, regular_sum) if regular_sum else bundle_unit
        first = components[0] if components else None
        return QuoteLineOut(
            line_id=line.id,
            type="bundle",
            title=bundle.name,
            subtitle=", ".join(c.title for c in components),
            bundle_id=bundle.id,
            quantity=line.quantity,
            max_quantity=10,
            unit_price=unit,
            regular_unit_price=regular_sum,
            line_total=unit * line.quantity,
            savings=max(0, regular_sum - unit) * line.quantity,
            availability="unavailable" if errors else "made_to_order",
            production_days_min=max(days_min) if days_min else None,
            production_days_max=max(days_max) if days_max else None,
            placeholder_kind="bundle",
            placeholder_color=first.placeholder_color if first else "#5421A6",
            image=None,
            is_demo=any_demo,
            components=components,
            errors=_dedupe(errors),
        )

    def _price_upsell_line(self, line: UpsellLineIn) -> QuoteLineOut:
        upsell = self._upsells.get(line.upsell_id)
        if upsell is None or not upsell.is_active:
            return self._broken_line(line.id, "upsell", line.quantity, [err("upsell_not_found")])
        r = self._resolve(upsell.offer_product_id, line.variant_id, use_default=True)
        p, v = r.product, r.variant
        if p is None:
            return self._broken_line(line.id, "upsell", line.quantity, r.errors or [err("upsell_not_found")])
        regular = prices.unit_price(p, v, self.now)
        unit = min(upsell.price_halere, regular)
        return QuoteLineOut(
            line_id=line.id,
            type="upsell",
            title=p.name,
            subtitle=upsell.headline,
            product_id=p.id,
            product_slug=p.slug,
            variant_id=v.id if v else None,
            variant_name=v.name if v else None,
            upsell_id=upsell.id,
            parent_line_id=line.parent_line_id,
            quantity=line.quantity,
            max_quantity=line.quantity,  # recalculated once qualifying units are known
            unit_price=unit,
            regular_unit_price=regular,
            line_total=unit * line.quantity,
            savings=max(0, regular - unit) * line.quantity,
            availability=prices.availability(p, v),
            production_days_min=p.production_days_min,
            production_days_max=p.production_days_max,
            placeholder_kind=p.placeholder_kind,
            placeholder_color=_variant_color(p, v),
            image=primary_media(p, v),
            is_demo=p.is_demo,
            errors=list(r.errors),
        )

    def _broken_line(self, line_id: str, kind, quantity: int, errors: list[LineErrorOut]) -> QuoteLineOut:
        return QuoteLineOut(
            line_id=line_id,
            type=kind,
            title="Nedostupná položka",
            quantity=quantity,
            max_quantity=quantity,
            unit_price=0,
            regular_unit_price=0,
            line_total=0,
            savings=0,
            availability="unavailable",
            errors=errors,
        )

    # -- upsell eligibility ----------------------------------------------
    def _qualifying_units(self, upsell: Upsell, lines: list[QuoteLineOut]) -> int:
        units = 0
        for ql in lines:
            if ql.errors:
                continue
            if ql.type == "product":
                p = self.product(ql.product_id) if ql.product_id else None
                if p and p.id != upsell.offer_product_id and (
                    upsell.trigger_category_id is None or p.category_id == upsell.trigger_category_id
                ):
                    units += ql.quantity
            elif ql.type == "bundle":
                for c in ql.components:
                    p = self.product(c.product_id)
                    if p and p.id != upsell.offer_product_id and (
                        upsell.trigger_category_id is None or p.category_id == upsell.trigger_category_id
                    ):
                        units += ql.quantity
        return units

    def _apply_upsell_limits(self, lines: list[QuoteLineOut]) -> None:
        by_upsell: dict[int, list[QuoteLineOut]] = {}
        for ql in lines:
            if ql.type == "upsell" and ql.upsell_id is not None and not ql.errors:
                by_upsell.setdefault(ql.upsell_id, []).append(ql)
        for upsell_id, uls in by_upsell.items():
            allowed = self._qualifying_units(self._upsells[upsell_id], lines)
            used = 0
            for ul in uls:
                ul.max_quantity = max(1, allowed - used) if allowed else 1
                if allowed == 0:
                    ul.errors.append(err("upsell_not_eligible"))
                elif used + ul.quantity > allowed:
                    ul.errors.append(err("upsell_limit"))
                used += ul.quantity

    # -- gifts -----------------------------------------------------------
    def _gift(self, items_total: int) -> tuple[QuoteLineOut | None, GiftProgressOut | None]:
        rules = [
            r
            for r in self.db.scalars(select(GiftRule).where(GiftRule.is_active.is_(True)))
            if _within(r.starts_at, r.ends_at, self.now)
        ]
        usable: list[tuple[GiftRule, Product, ProductVariant | None]] = []
        for r in sorted(rules, key=lambda x: x.threshold_halere):
            p = self.product(r.gift_product_id)
            if p is None or p.status != "active":
                continue
            v = next((x for x in p.variants if x.id == r.gift_variant_id), None) if r.gift_variant_id else prices.default_variant(p)
            if prices.availability(p, v) == "unavailable":
                continue
            usable.append((r, p, v))
        if not usable or items_total <= 0:
            return None, None
        reached = [u for u in usable if items_total >= u[0].threshold_halere]
        upcoming = [u for u in usable if items_total < u[0].threshold_halere]
        gift_line = None
        if reached:
            r, p, v = reached[-1]
            regular = prices.unit_price(p, v, self.now)
            gift_line = QuoteLineOut(
                line_id=f"gift:{r.id}",
                type="gift",
                title=p.name,
                subtitle=r.name,
                product_id=p.id,
                product_slug=p.slug,
                variant_id=v.id if v else None,
                variant_name=v.name if v else None,
                gift_rule_id=r.id,
                quantity=1,
                max_quantity=1,
                unit_price=0,
                regular_unit_price=regular,
                line_total=0,
                savings=0,
                availability=prices.availability(p, v),
                placeholder_kind=p.placeholder_kind,
                placeholder_color=_variant_color(p, v),
                image=primary_media(p, v),
                is_demo=p.is_demo,
            )
        target = upcoming[0] if upcoming else reached[-1]
        r, p, _ = target
        remaining = max(0, r.threshold_halere - items_total)
        progress = GiftProgressOut(
            rule_id=r.id,
            gift_name=p.name,
            threshold=r.threshold_halere,
            remaining=remaining,
            reached=remaining == 0,
            percent=min(100, int(items_total * 100 / r.threshold_halere)) if r.threshold_halere else 100,
        )
        return gift_line, progress

    # -- public entry point ----------------------------------------------
    def quote(self, cart: CartIn) -> QuoteOut:
        self._preload(cart)
        lines: list[QuoteLineOut] = []
        for line in cart.lines:
            if isinstance(line, ProductLineIn):
                lines.append(self._price_product_line(line))
            elif isinstance(line, BundleLineIn):
                lines.append(self._price_bundle_line(line))
            else:
                lines.append(self._price_upsell_line(line))
        self._apply_upsell_limits(lines)

        valid = [ql for ql in lines if not ql.errors]
        items_total = sum(ql.line_total for ql in valid)
        regular_total = sum(ql.regular_unit_price * ql.quantity for ql in valid)
        savings_total = sum(ql.savings for ql in valid)
        gift_line, progress = self._gift(items_total)
        item_count = sum(
            ql.quantity * (len(ql.components) if ql.type == "bundle" else 1) for ql in valid
        )
        errors: list[LineErrorOut] = []
        if not cart.lines:
            errors.append(err("empty_cart"))
        days = [ql.production_days_max for ql in valid if ql.production_days_max is not None]
        return QuoteOut(
            lines=lines,
            gift=gift_line,
            gift_progress=progress,
            item_count=item_count,
            items_total=items_total,
            regular_total=regular_total,
            savings_total=savings_total,
            can_checkout=bool(lines) and all(not ql.errors for ql in lines),
            errors=errors,
            production_days_max=max(days) if days else None,
        )


def _dedupe(errors: list[LineErrorOut]) -> list[LineErrorOut]:
    seen: set[str] = set()
    out: list[LineErrorOut] = []
    for e in errors:
        if e.code not in seen:
            seen.add(e.code)
            out.append(e)
    return out


def quote_cart(db: Session, cart: CartIn, now: datetime) -> QuoteOut:
    return PricingEngine(db, now).quote(cart)
