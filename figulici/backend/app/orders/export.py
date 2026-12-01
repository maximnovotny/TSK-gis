"""Tabular export of orders – shared by CSV export and Google Sheets."""

from __future__ import annotations

import csv
import io
from collections.abc import Iterable
from zoneinfo import ZoneInfo

from app.core.money import format_czk
from app.orders.models import DELIVERY_METHODS, INQUIRY_STATUS_LABELS, ORDER_STATUS_LABELS, Order

PRAGUE = ZoneInfo("Europe/Prague")

HEADER = [
    "Číslo objednávky",
    "Datum",
    "Jméno",
    "E-mail",
    "Telefon",
    "Produkty",
    "Varianty",
    "Počet kusů",
    "Celková cena",
    "Předání",
    "Stav",
    "Poznámka",
]


def order_row(order: Order) -> list[str]:
    top = [i for i in order.items if i.parent_id is None]
    products: list[str] = []
    variants: list[str] = []
    pieces = 0
    for it in top:
        label = f"{it.quantity}× {it.name}"
        if it.kind == "gift":
            label += " (dárek)"
        elif it.kind == "upsell":
            label += " (zvýhodněný doplněk)"
        products.append(label)
        if it.variant_name:
            variants.append(f"{it.name}: {it.variant_name}")
    for it in order.items:
        if it.kind == "bundle":
            continue
        pieces += it.quantity
        if it.kind == "bundle_component" and it.variant_name:
            variants.append(f"{it.name}: {it.variant_name}")
    status = ORDER_STATUS_LABELS.get(order.status, order.status)
    if order.kind == "inquiry":
        status = f"Poptávka – {INQUIRY_STATUS_LABELS.get(order.inquiry_status or '', '')} / {status}"
    total = order.total_halere if order.total_halere is not None else None
    created = order.created_at.astimezone(PRAGUE)
    return [
        order.number,
        f"{created:%Y-%m-%d %H:%M}",
        f"{order.first_name} {order.last_name}",
        order.email,
        order.phone or "",
        "; ".join(products),
        "; ".join(variants),
        str(pieces),
        format_czk(total).replace(" ", " ") if total is not None else "bude upřesněno",
        DELIVERY_METHODS.get(order.delivery_method, order.delivery_method),
        status + (" [DEMO]" if order.is_demo else ""),
        order.customer_note,
    ]


def _neutralise(cell: str) -> str:
    """Prevent CSV/spreadsheet formula injection (=, +, -, @, tab, CR)."""
    if cell and cell[0] in ("=", "+", "-", "@", "\t", "\r"):
        return "'" + cell
    return cell


def orders_csv(orders: Iterable[Order]) -> str:
    buf = io.StringIO()
    buf.write("﻿")  # BOM so Excel opens UTF-8 with diacritics correctly
    writer = csv.writer(buf, delimiter=";", quoting=csv.QUOTE_MINIMAL, lineterminator="\r\n")
    writer.writerow(HEADER)
    for order in orders:
        writer.writerow([_neutralise(c) for c in order_row(order)])
    return buf.getvalue()
