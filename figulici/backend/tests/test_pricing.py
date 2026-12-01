"""Price calculation: products, variants, sales, bundles, upsells, gifts."""

from __future__ import annotations

from datetime import timedelta

from sqlalchemy import select

from app.cart.pricing import quote_cart
from app.cart.schemas import CartIn
from app.catalog import prices
from app.catalog.models import PriceHistory
from app.core.money import format_czk, kc
from app.marketing.models import Bundle, GiftRule
from tests.conftest import NOW, default_variant_id, product_line, products_by_slug


def q(db, lines):
    return quote_cart(db, CartIn.model_validate({"lines": lines}), NOW)


def bundle_line(bundle_id, products, qty=1, line_id="b1"):
    return {
        "type": "bundle",
        "id": line_id,
        "bundle_id": bundle_id,
        "items": [{"product_id": p.id, "variant_id": default_variant_id(p)} for p in products],
        "quantity": qty,
    }


def bundle_id(db, count):
    return db.scalar(select(Bundle.id).where(Bundle.item_count == count))


def test_money_helpers():
    assert kc(149) == 14900
    assert kc("49.5") == 4950
    assert format_czk(14900) == "149 Kč"
    assert format_czk(14950) == "149,50 Kč"
    assert format_czk(123456700) == "1 234 567 Kč"
    assert format_czk(None) == "bude upřesněno"


def test_product_and_variant_prices(catalog):
    p = products_by_slug(catalog)
    zelu = p["zelu-zelena-opicka"]
    big = next(v for v in zelu.variants if v.size_label.startswith("Velký"))
    quote = q(catalog, [product_line(p["bubu-kouzelna-opicka"], 2), product_line(zelu, 1, variant_id=big.id)])
    assert [ln.unit_price for ln in quote.lines] == [kc(149), kc(219)]
    assert quote.items_total == kc(149) * 2 + kc(219)
    assert quote.can_checkout
    assert quote.item_count == 3


def test_client_cannot_send_prices(catalog):
    p = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    line = product_line(p) | {"unit_price": 1}
    try:
        CartIn.model_validate({"lines": [line]})
    except Exception as exc:  # noqa: BLE001
        assert "unit_price" in str(exc)
    else:  # pragma: no cover
        raise AssertionError("extra price field must be rejected")


def test_sale_price_window_and_reference_price(catalog):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    # A previous, shorter sale 20 days before the new one at 139 Kč.
    bubu.sale_price_halere = kc(139)
    bubu.sale_starts_at = NOW - timedelta(days=20)
    bubu.sale_ends_at = NOW - timedelta(days=15)
    prices.record_price(bubu, "test", NOW - timedelta(days=21))
    # New sale at 119 Kč starting now.
    bubu.sale_price_halere = kc(119)
    bubu.sale_starts_at = NOW
    bubu.sale_ends_at = NOW + timedelta(days=7)
    prices.record_price(bubu, "test", NOW - timedelta(minutes=1))
    catalog.commit()

    assert prices.sale_active(bubu, NOW)
    assert prices.base_price(bubu, NOW) == kc(119)
    # Lowest price in the 30 days before the sale = the earlier 139 Kč sale.
    assert prices.reference_price(bubu, NOW) == kc(139)
    # After the sale ends the regular price applies again.
    assert not prices.sale_active(bubu, NOW + timedelta(days=8))
    assert prices.base_price(bubu, NOW + timedelta(days=8)) == kc(149)

    quote = q(catalog, [product_line(bubu)])
    assert quote.lines[0].unit_price == kc(119)
    assert quote.lines[0].savings == kc(30)


def test_reference_price_without_previous_discount(catalog):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    bubu.sale_price_halere = kc(129)
    bubu.sale_starts_at = NOW - timedelta(hours=1)
    prices.record_price(bubu, "test", NOW - timedelta(hours=1))
    catalog.commit()
    assert prices.reference_price(bubu, NOW) == kc(149)
    assert len(catalog.scalars(select(PriceHistory).where(PriceHistory.product_id == bubu.id)).all()) == 2


def test_sale_price_not_lower_is_ignored(catalog):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    bubu.sale_price_halere = kc(199)
    assert not prices.sale_active(bubu, NOW)
    assert prices.base_price(bubu, NOW) == kc(149)


def test_bundle_price_surcharge_and_savings(catalog):
    p = products_by_slug(catalog)
    items = [p["bubu-kouzelna-opicka"], p["zelu-zelena-opicka"], p["drako-maly-dracek"]]
    quote = q(catalog, [bundle_line(bundle_id(catalog, 3), items)])
    line = quote.lines[0]
    assert not line.errors
    # 379 Kč + 2 × 20 Kč surcharge for the pricier figurines.
    assert line.unit_price == kc(419)
    assert line.regular_unit_price == kc(149 + 179 + 179)
    assert line.savings == kc(507 - 419)
    assert [c.surcharge for c in line.components] == [0, kc(20), kc(20)]
    assert quote.items_total == kc(419)
    assert quote.item_count == 3


def test_bundle_never_costs_more_than_separate_items(catalog):
    p = products_by_slug(catalog)
    bubu = p["bubu-kouzelna-opicka"]
    bubu.sale_price_halere = kc(99)
    bubu.sale_starts_at = NOW - timedelta(days=1)
    catalog.commit()
    quote = q(catalog, [bundle_line(bundle_id(catalog, 2), [bubu, bubu])])
    assert quote.lines[0].unit_price == kc(198)  # not 269
    assert quote.lines[0].savings == 0


def test_bundle_rejects_wrong_count_and_ineligible_products(catalog):
    p = products_by_slug(catalog)
    wrong_count = q(catalog, [bundle_line(bundle_id(catalog, 3), [p["bubu-kouzelna-opicka"]])])
    assert "bundle_item_count" in {e.code for e in wrong_count.lines[0].errors}
    ineligible = q(catalog, [bundle_line(bundle_id(catalog, 2), [p["bubu-kouzelna-opicka"], p["mini-figulik"]])])
    assert "bundle_item_not_eligible" in {e.code for e in ineligible.lines[0].errors}
    assert not ineligible.can_checkout


def test_upsell_requires_main_product_and_is_limited(catalog):
    p = products_by_slug(catalog)
    upsell = {"type": "upsell", "id": "u1", "upsell_id": 1, "variant_id": None, "quantity": 1}

    alone = q(catalog, [upsell])
    assert alone.lines[0].errors[0].code == "upsell_not_eligible"
    assert not alone.can_checkout

    ok = q(catalog, [product_line(p["drako-maly-dracek"]), upsell])
    assert not ok.lines[1].errors
    assert ok.lines[1].unit_price == kc(49)
    assert ok.lines[1].regular_unit_price == kc(69)
    assert ok.items_total == kc(179 + 49)

    too_many = q(catalog, [product_line(p["drako-maly-dracek"]), upsell | {"quantity": 2}])
    assert too_many.lines[1].errors[0].code == "upsell_limit"

    # Bundles count as qualifying figurines too.
    with_bundle = q(
        catalog,
        [bundle_line(bundle_id(catalog, 2), [p["bubu-kouzelna-opicka"], p["axi-axolotl"]]), upsell | {"quantity": 2}],
    )
    assert not with_bundle.lines[1].errors


def test_upsell_price_editable_in_admin_data(catalog):
    from app.marketing.models import Upsell

    u = catalog.get(Upsell, 1)
    u.price_halere = kc(39)
    catalog.commit()
    p = products_by_slug(catalog)
    quote = q(catalog, [product_line(p["bubu-kouzelna-opicka"]), {"type": "upsell", "id": "u", "upsell_id": 1, "quantity": 1}])
    assert quote.lines[1].unit_price == kc(39)


def test_gift_progress_and_threshold(catalog):
    p = products_by_slug(catalog)
    below = q(catalog, [product_line(p["zelu-zelena-opicka"]), product_line(p["mini-figulik"])])
    assert below.items_total == kc(248)
    assert below.gift is None
    assert below.gift_progress.remaining == kc(151)
    assert not below.gift_progress.reached

    reached = q(catalog, [product_line(p["zelu-zelena-opicka"]), product_line(p["drako-maly-dracek"]), product_line(p["mini-figulik"])])
    assert reached.items_total == kc(427)
    assert reached.gift is not None
    assert reached.gift.unit_price == 0 and reached.gift.line_total == 0
    assert reached.gift.title == "Sběratelská kartička"
    assert reached.gift_progress.reached and reached.gift_progress.remaining == 0
    # The gift does not change the total.
    assert reached.items_total == kc(427)


def test_gift_threshold_is_configurable_and_respects_dates(catalog):
    rule = catalog.get(GiftRule, 1)
    rule.threshold_halere = kc(100)
    rule.ends_at = NOW - timedelta(seconds=1)
    catalog.commit()
    p = products_by_slug(catalog)
    quote = q(catalog, [product_line(p["bubu-kouzelna-opicka"])])
    assert quote.gift is None and quote.gift_progress is None
    rule.ends_at = None
    catalog.commit()
    quote = q(catalog, [product_line(p["bubu-kouzelna-opicka"])])
    assert quote.gift is not None


def test_unavailable_variant_and_archived_product(catalog):
    p = products_by_slug(catalog)
    rexi = p["rexi-dinosaurus"]
    orange = next(v for v in rexi.variants if v.color_name == "Oranžová")
    quote = q(catalog, [product_line(rexi, variant_id=orange.id)])
    assert quote.lines[0].errors[0].code == "variant_unavailable"
    assert not quote.can_checkout

    axi = p["axi-axolotl"]
    axi.status = "archived"
    catalog.commit()
    quote = q(catalog, [product_line(axi)])
    assert quote.lines[0].errors[0].code == "product_not_found"
    assert quote.items_total == 0


def test_variant_required_and_foreign_variant(catalog):
    p = products_by_slug(catalog)
    bubu, drako = p["bubu-kouzelna-opicka"], p["drako-maly-dracek"]
    no_variant = q(catalog, [{"type": "product", "id": "x", "product_id": bubu.id, "variant_id": None, "quantity": 1}])
    assert no_variant.lines[0].errors[0].code == "variant_required"
    foreign = q(catalog, [product_line(bubu, variant_id=default_variant_id(drako))])
    assert foreign.lines[0].errors[0].code == "variant_not_found"


def test_quantity_limit(catalog):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    quote = q(catalog, [product_line(bubu, qty=11)])
    assert quote.lines[0].errors[0].code == "quantity_limit"


def test_quote_endpoint(client, catalog):
    bubu = products_by_slug(catalog)["bubu-kouzelna-opicka"]
    r = client.post("/api/cart/quote", json={"lines": [product_line(bubu, 2)]})
    assert r.status_code == 200
    assert r.json()["items_total"] == kc(298)
    r = client.post("/api/cart/quote", json={"lines": [product_line(bubu, 0)]})
    assert r.status_code == 422
