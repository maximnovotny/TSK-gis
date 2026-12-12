"""Demonstration data. Everything created here is flagged `is_demo`.

Products are clearly labelled as demonstration items on the web until they
are replaced by the real assortment. Demo orders use the DEMO-… number series
and never count towards revenue.
"""

from __future__ import annotations

from datetime import datetime, timedelta

from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.catalog.models import Category, Product, ProductRelation, ProductVariant
from app.catalog.prices import record_price
from app.characters.models import Character
from app.core.db import utcnow
from app.core.money import kc
from app.marketing.models import Bundle, BundleEligibility, GiftRule, Upsell
from app.orders.models import Order

PRODUCTION_INFO = (
    "Každého Figulíka tiskneme na 3D tiskárně v Česku až po objednání. Kloubové části se "
    "tisknou vcelku, takže se figurka hýbe hned po vyjmutí z tiskárny. Drobné stopy po tisku "
    "(jemné vrstvy) jsou přirozenou součástí ručně dokončovaného výrobku."
)
SAFETY_INFO = (
    "[DOPLNIT po posouzení bezpečnosti výrobku] Figurka obsahuje malé pohyblivé díly. "
    "Nevhodné pro děti do 3 let – nebezpečí udušení malými částmi. Hraj si pod dohledem dospělé osoby."
)
MATERIAL = "[DOPLNIT] Plast pro 3D tisk (např. PLA) – upřesní provozovatel"

CATEGORIES = [
    ("opicky", "Opičky", "Hraví kamarádi z korun stromů.", "products", "#F45AB5", "monkey"),
    ("dracci", "Dráčci", "Malí dráčci, kteří se teprve učí létat.", "products", "#5421A6", "dragon"),
    ("dinosauri", "Dinosauři", "Pravěcí kamarádi s pohyblivým ocasem.", "products", "#23834B", "dino"),
    ("mini-figulici", "Mini Figulíci", "Malí parťáci do kapsy i do sbírky.", "products", "#21C6C3", "mini"),
    ("ostatni-zviratka", "Ostatní zvířátka", "Axolotlové a další podivuhodná stvoření.", "products", "#F45AB5", "axolotl"),
    ("vyhodne-balicky", "Výhodné balíčky", "Sestav si vlastní partu Figulíků za výhodnější cenu.", "bundles", "#FFD426", "bundle"),
    ("doplnky", "Doplňky", "Kartičky, stojánky a další doplňky pro sběratele.", "products", "#251044", "accessory"),
]

CHARACTERS = [
    {
        "slug": "bubu",
        "name": "Bubu",
        "tagline": "Kouzelná opička s velkýma ušima",
        "short_story": "Bubu miluje dobrodružství a dokáže se proměnit v člověka.",
        "story": (
            "Bubu je kouzelná opička s velkýma ušima, které slyší i to, co si šeptají stromy.\n\n"
            "Miluje dobrodružství – a má jedno velké tajemství: když je potřeba, dokáže se proměnit "
            "v člověka. Pak se vydá mezi lidi, aby pomohl kamarádům, kteří se ztratili, nebo aby "
            "ochutnal zmrzlinu, kterou v džungli nemají.\n\n"
            "Každý večer se ale vrací domů na svůj oblíbený strom a vypráví ostatním Figulíkům, "
            "co všechno ve velkém světě zažil."
        ),
        "color_hex": "#7B3FD1",
        "placeholder_kind": "monkey",
        "qr_code": "BUBU001",
        "image_url": "/images/characters/bubu-pribeh.webp",
    },
    {
        "slug": "zelu",
        "name": "Zelu",
        "tagline": "Zelená opička z tajemné džungle",
        "short_story": "Zelu zná v tajemné džungli každou cestičku i každou liánu.",
        "story": (
            "Zelu pochází z tajemné džungle, kam se dostane jen ten, kdo umí poslouchat šumění listí.\n\n"
            "Její zelený kožíšek ji dokonale schová mezi listy, a tak o všem ví jako první. "
            "Když se v džungli něco děje, Zelu už sedí na nejbližší liáně a vymýšlí plán.\n\n"
            "S Bubu jsou nejlepší kamarádi – on přináší zprávy z velkého světa, ona zná všechna "
            "tajemství pralesa."
        ),
        "color_hex": "#3DBE6B",
        "placeholder_kind": "monkey",
        "qr_code": "ZELU002",
    },
    {
        "slug": "drako",
        "name": "Drako",
        "tagline": "Malý dráček, který se učí létat",
        "short_story": "Drako má křídla zatím trochu malá, ale odvahy na rozdávání.",
        "story": (
            "Drako je malý dráček, který se teprve učí létat. Jeho křídla jsou zatím trochu malá "
            "a při přistání to občas pořádně žuchne.\n\n"
            "Ale Drako se nevzdává! Každé ráno trénuje na kopci za vesnicí a kamarádi mu fandí. "
            "Ví totiž, že jednou doletí až nad mraky – a vezme je všechny s sebou.\n\n"
            "Mimochodem: oheň zatím chrlit neumí. Zato umí skvěle kýchat jiskřičky."
        ),
        "color_hex": "#E0464E",
        "placeholder_kind": "dragon",
        "qr_code": "DRAKO003",
    },
    {
        "slug": "axi",
        "name": "Axi",
        "tagline": "Usměvavý axolotl z podzemního jezírka",
        "short_story": "Axi se pořád usmívá a umí najít poklad i v obyčejném kamínku.",
        "story": (
            "Axi bydlí v podzemním jezírku plném svítících kamínků. Pořád se usmívá a jeho "
            "růžové žábry se vlní, kdykoli ho něco nadchne – což je skoro pořád.\n\n"
            "Sbírá kamínky, mušličky a příběhy. Říká, že každá věc má v sobě kousek dobrodružství."
        ),
        "color_hex": "#F7A1C4",
        "placeholder_kind": "axolotl",
        "qr_code": "AXI005",
    },
    {
        "slug": "rexi",
        "name": "Rexi",
        "tagline": "Dinosaurus s velkým srdcem",
        "short_story": "Rexi vypadá hrozivě, ale je to největší mazlík z celé party.",
        "story": (
            "Rexi je dinosaurus, který vypadá hrozivě jen do chvíle, než se usměje. Pak je jasné, "
            "že je to největší mazlík z celé party.\n\n"
            "Rád se houpe ocasem ze strany na stranu a počítá hvězdy. Zatím jich napočítal "
            "tři tisíce sedm set dvanáct."
        ),
        "color_hex": "#5DBB4F",
        "placeholder_kind": "dino",
        "qr_code": "REXI006",
    },
]

STANDARD = "Standard (cca 12 cm)"
BIG = "Velký (cca 18 cm)"


def _product(**kw) -> dict:
    base = {
        "production_info": PRODUCTION_INFO,
        "safety_info": SAFETY_INFO,
        "material": MATERIAL,
        "availability": "made_to_order",
        "production_days_min": 3,
        "production_days_max": 7,
        "is_demo": True,
        "status": "active",
    }
    base.update(kw)
    return base


PRODUCTS = [
    _product(
        slug="bubu-kouzelna-opicka",
        name="Bubu – kouzelná opička",
        short_description="Pohyblivá opička s velkýma ušima. Hýbe se jí ruce, nohy i ocásek.",
        description=(
            "Bubu je první z party Figulíků. Kloubová figurka se hýbe v ramenou, kyčlích i ocásku, "
            "takže ji můžeš posadit na poličku, pověsit za ocásek nebo vzít na výpravu.\n\n"
            "Ukázkový produkt – fotografie a finální parametry doplní provozovatel."
        ),
        category="opicky",
        character="bubu",
        collector_number="001",
        price=kc(149),
        dimensions="cca 12 × 8 × 5 cm [DOPLNIT přesné rozměry]",
        placeholder_kind="monkey",
        placeholder_color="#7B3FD1",
        is_featured=True,
        sort_order=1,
        variants=[
            ("Fialová", "Fialová", "#7B3FD1", STANDARD, 0, None, True),
            ("Hnědá", "Hnědá", "#8B5A3C", STANDARD, 0, None, False),
        ],
    ),
    _product(
        slug="zelu-zelena-opicka",
        name="Zelu – zelená opička",
        short_description="Barevná opička z tajemné džungle. K dispozici i ve větší velikosti.",
        description=(
            "Zelu je barevná opička tištěná ve dvou odstínech zelené. Má pohyblivé končetiny "
            "a dlouhý ocásek, kterým se chytí tužky i větvičky.\n\n"
            "Ukázkový produkt – fotografie a finální parametry doplní provozovatel."
        ),
        category="opicky",
        character="zelu",
        collector_number="002",
        price=kc(179),
        dimensions="Standard cca 12 cm, Velký cca 18 cm [DOPLNIT]",
        placeholder_kind="monkey",
        placeholder_color="#3DBE6B",
        is_featured=True,
        sort_order=2,
        variants=[
            ("Zelená – Standard", "Zelená", "#3DBE6B", STANDARD, 0, None, True),
            ("Zelená – Velký", "Zelená", "#3DBE6B", BIG, kc(40), None, False),
        ],
    ),
    _product(
        slug="drako-maly-dracek",
        name="Drako – malý dráček",
        short_description="Dráček s pohyblivými křídly a dlouhým kloubovým ocasem.",
        description=(
            "Drako má pohyblivá křídla, krk i článkovaný ocas, který se krásně vlní. "
            "Ideální parťák pro malé i velké snílky.\n\n"
            "Ukázkový produkt – fotografie a finální parametry doplní provozovatel."
        ),
        category="dracci",
        character="drako",
        collector_number="003",
        price=kc(179),
        dimensions="cca 14 × 9 × 6 cm [DOPLNIT]",
        placeholder_kind="dragon",
        placeholder_color="#E0464E",
        is_featured=True,
        sort_order=3,
        production_days_max=10,
        variants=[
            ("Rubínový", "Rubínová", "#E0464E", STANDARD, 0, None, True),
            ("Modrý", "Modrá", "#3C7BE0", STANDARD, 0, None, False),
        ],
    ),
    _product(
        slug="mini-figulik",
        name="Mini Figulík",
        short_description="Malý pohyblivý kamarád do kapsy. Ideální jako drobný dárek.",
        description=(
            "Mini Figulík je malý pohyblivý parťák, který se vejde do kapsy i do penálu. "
            "Skvěle se hodí jako drobný dárek nebo začátek sbírky.\n\n"
            "Ukázkový produkt – fotografie a finální parametry doplní provozovatel."
        ),
        category="mini-figulici",
        character=None,
        collector_number="M01",
        price=kc(69),
        availability="in_stock",
        production_days_min=1,
        production_days_max=3,
        dimensions="cca 5 × 3 × 2 cm [DOPLNIT]",
        placeholder_kind="mini",
        placeholder_color="#21C6C3",
        sort_order=4,
        variants=[
            ("Tyrkysový", "Tyrkysová", "#21C6C3", "Mini (cca 5 cm)", 0, None, True),
            ("Růžový", "Růžová", "#F45AB5", "Mini (cca 5 cm)", 0, None, False),
            ("Žlutý", "Žlutá", "#FFD426", "Mini (cca 5 cm)", 0, None, False),
        ],
    ),
    _product(
        slug="axi-axolotl",
        name="Axi – axolotl",
        short_description="Usměvavý axolotl s vlnitými žábrami a pohyblivým tělem.",
        description=(
            "Axi je axolotl s článkovaným tělem, které se vlní jako ve vodě. Jeho růžové "
            "žábry rozzáří každou poličku.\n\n"
            "Ukázkový produkt – fotografie a finální parametry doplní provozovatel."
        ),
        category="ostatni-zviratka",
        character="axi",
        collector_number="005",
        price=kc(149),
        dimensions="cca 13 × 5 × 3 cm [DOPLNIT]",
        placeholder_kind="axolotl",
        placeholder_color="#F7A1C4",
        is_featured=True,
        sort_order=5,
        variants=[("Růžový", "Růžová", "#F7A1C4", STANDARD, 0, None, True)],
    ),
    _product(
        slug="rexi-dinosaurus",
        name="Rexi – dinosaurus",
        short_description="Kloubový dinosaurus s houpavým ocasem. I ve velké verzi.",
        description=(
            "Rexi má pohyblivé nohy, čelist i dlouhý článkovaný ocas. Velká verze je ideální "
            "jako středobod každé sbírky.\n\n"
            "Ukázkový produkt – fotografie a finální parametry doplní provozovatel."
        ),
        category="dinosauri",
        character="rexi",
        collector_number="006",
        price=kc(179),
        dimensions="Standard cca 12 cm, Velký cca 18 cm [DOPLNIT]",
        placeholder_kind="dino",
        placeholder_color="#5DBB4F",
        sort_order=6,
        variants=[
            ("Zelený – Standard", "Zelená", "#5DBB4F", STANDARD, 0, None, True),
            ("Zelený – Velký", "Zelená", "#5DBB4F", BIG, kc(40), None, False),
            ("Oranžový – Standard", "Oranžová", "#F28C28", STANDARD, 0, "unavailable", False),
        ],
    ),
    _product(
        slug="sberatelska-karticka",
        name="Sběratelská kartička",
        short_description="Kartička s příběhem postavičky a místem pro budoucí QR kód.",
        description=(
            "Sběratelská kartička s ilustrací a krátkým příběhem Figulíka. V budoucnu na ní "
            "najdeš QR kód, který tě zavede do světa Figulíků.\n\n"
            "Ukázkový produkt – finální podobu doplní provozovatel."
        ),
        category="doplnky",
        character=None,
        collector_number=None,
        price=kc(19),
        availability="in_stock",
        production_days_min=1,
        production_days_max=2,
        dimensions="cca 6 × 9 cm [DOPLNIT]",
        material="[DOPLNIT] Papír / karton",
        safety_info="",
        production_info="Kartičky tiskneme v malých sériích.",
        placeholder_kind="accessory",
        placeholder_color="#FFD426",
        sort_order=20,
        variants=[],
    ),
    _product(
        slug="stojanek-na-figulika",
        name="Stojánek na Figulíka",
        short_description="Stojánek, na kterém tvůj Figulík vydrží stát v jakékoli póze.",
        description=(
            "Jednoduchý stojánek pro Figulíky standardní velikosti. Hodí se do sbírky i na poličku.\n\n"
            "Ukázkový produkt – fotografie a finální parametry doplní provozovatel."
        ),
        category="doplnky",
        character=None,
        collector_number=None,
        price=kc(39),
        dimensions="průměr cca 5 cm [DOPLNIT]",
        placeholder_kind="accessory",
        placeholder_color="#5421A6",
        sort_order=21,
        variants=[
            ("Fialový", "Fialová", "#5421A6", None, 0, None, True),
            ("Bílý", "Bílá", "#F4F1FA", None, 0, None, False),
        ],
    ),
]

BUNDLE_SURCHARGES = {
    "bubu-kouzelna-opicka": 0,
    "axi-axolotl": 0,
    "zelu-zelena-opicka": kc(20),
    "drako-maly-dracek": kc(20),
    "rexi-dinosaurus": kc(20),
}


def seed_catalog(db: Session, now: datetime | None = None) -> bool:
    """Create demo catalog if the database is empty. Returns True when seeded."""
    if db.scalar(select(func.count(Category.id))):
        return False
    now = now or utcnow()
    cats: dict[str, Category] = {}
    for i, (slug, name, desc, kind, color, ph) in enumerate(CATEGORIES):
        cats[slug] = Category(
            slug=slug, name=name, description=desc, kind=kind, accent_color=color, placeholder_kind=ph, sort_order=i
        )
        db.add(cats[slug])

    chars: dict[str, Character] = {}
    for i, data in enumerate(CHARACTERS):
        chars[data["slug"]] = Character(**data, sort_order=i, image_alt=f"Ilustrace postavičky {data['name']}")
        db.add(chars[data["slug"]])
    db.flush()

    products: dict[str, Product] = {}
    for offset, data in enumerate(PRODUCTS):
        data = dict(data)
        variants = data.pop("variants")
        category = data.pop("category")
        character = data.pop("character")
        price = data.pop("price")
        p = Product(
            **data,
            price_halere=price,
            category=cats[category],
            character=chars[character] if character else None,
            created_at=now - timedelta(days=len(PRODUCTS) - offset),
        )
        for j, (vname, cname, chex, size, delta, avail, default) in enumerate(variants):
            p.variants.append(
                ProductVariant(
                    name=vname,
                    color_name=cname,
                    color_hex=chex,
                    size_label=size,
                    price_delta_halere=delta,
                    availability=avail,
                    is_default=default,
                    sort_order=j,
                    sku=f"{data['slug'][:12].upper()}-{j + 1}",
                )
            )
        record_price(p, "seed", now - timedelta(days=60))
        db.add(p)
        products[p.slug] = p
    db.flush()

    for slug in ("bubu-kouzelna-opicka", "zelu-zelena-opicka", "drako-maly-dracek", "rexi-dinosaurus", "axi-axolotl"):
        db.add(ProductRelation(product_id=products[slug].id, related_product_id=products["stojanek-na-figulika"].id, kind="accessory"))

    for count, price, name in ((2, kc(269), "Balíček 2 Figulíků"), (3, kc(379), "Balíček 3 Figulíků")):
        b = Bundle(
            slug=f"balicek-{count}",
            name=name,
            description=f"Vyber si {count} Figulíky podle sebe. U dražších postaviček je jasně uvedený příplatek.",
            item_count=count,
            price_halere=price,
            sort_order=count,
        )
        for slug, surcharge in BUNDLE_SURCHARGES.items():
            b.eligible.append(BundleEligibility(product_id=products[slug].id, surcharge_halere=surcharge))
        db.add(b)

    db.add(
        Upsell(
            name="Mini Figulík k objednávce",
            headline="Přidej malého kamaráda za 49 Kč.",
            description="Mini Figulík za zvýhodněnou cenu – jen jako doplněk k objednávce Figulíka.",
            offer_product_id=products["mini-figulik"].id,
            price_halere=kc(49),
        )
    )
    db.add(
        GiftRule(
            name="Dárek zdarma k nákupu od 399 Kč",
            description="Při nákupu od 399 Kč přidáme sběratelskou kartičku zdarma.",
            threshold_halere=kc(399),
            gift_product_id=products["sberatelska-karticka"].id,
        )
    )
    db.flush()
    return True


def seed_demo_orders(db: Session, now: datetime | None = None) -> int:
    """Create a few DEMO orders in different states for testing the admin."""
    from app.orders import service
    from app.orders.schemas import OrderCreateIn

    if db.scalar(select(func.count(Order.id)).where(Order.is_demo.is_(True))):
        return 0
    now = now or utcnow()
    p = {x.slug: x for x in db.scalars(select(Product))}

    def line(slug: str, qty: int = 1, idx: int = 0) -> dict:
        prod = p[slug]
        v = [x for x in prod.variants if x.is_active][idx] if prod.variants else None
        return {"type": "product", "id": f"{slug}-{idx}", "product_id": prod.id, "variant_id": v.id if v else None, "quantity": qty}

    customer = {"first_name": "Ukázka", "last_name": "Testovací", "email": "demo.zakaznik@example.com", "phone": "+420 000 000 000"}
    scenarios = [
        ("order", "personal", "cash_on_handover", [line("bubu-kouzelna-opicka"), line("mini-figulik", 2)], None),
        ("order", "personal", "bank_transfer", [line("drako-maly-dracek"), line("zelu-zelena-opicka")], "in_production"),
        ("order", "personal", "cash_on_handover", [line("axi-axolotl"), line("rexi-dinosaurus"), line("bubu-kouzelna-opicka", 1, 1)], "completed"),
        ("inquiry", "shipping_arranged", "bank_transfer", [line("rexi-dinosaurus", 1, 1)], "offer"),
    ]
    created = 0
    for i, (mode, delivery, payment, lines, target) in enumerate(scenarios):
        when = now - timedelta(days=6 - i)
        data = OrderCreateIn(
            mode=mode,
            lines=lines,
            customer=customer,
            delivery_method=delivery,
            payment_method=payment,
            note="Ukázková objednávka pro test administrace.",
            accept_terms=mode == "order",
        )
        order = service.create_order(db, data, when, is_demo=True)
        order.customer_email_status = order.operator_email_status = "skipped"
        order.sheets_status = "disabled"
        if target == "offer":
            service.send_offer(db, order, kc(89), "Zásilka na výdejní místo (ukázka).", "seed", when)
        elif target:
            path = {"in_production": ["confirmed", "in_production"], "completed": ["confirmed", "ready", "handed_over", "completed"]}[target]
            for st in path:
                service.change_status(db, order, st, "seed", when)
        created += 1
    db.flush()
    return created
