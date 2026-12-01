"""Money helpers. All amounts are integers in haléře (1 Kč = 100 haléřů)."""

from __future__ import annotations


def kc(amount_kc: int | float | str) -> int:
    """Convert whole crowns (as typed by a human) to haléře without floats."""
    from decimal import Decimal

    return int((Decimal(str(amount_kc)) * 100).to_integral_value())


def format_czk(halere: int | None) -> str:
    """Format haléře as Czech currency, e.g. 14900 -> '149 Kč', 14950 -> '149,50 Kč'."""
    if halere is None:
        return "bude upřesněno"
    sign = "-" if halere < 0 else ""
    halere = abs(halere)
    crowns, cents = divmod(halere, 100)
    whole = f"{crowns:,}".replace(",", " ")
    if cents:
        return f"{sign}{whole},{cents:02d} Kč"
    return f"{sign}{whole} Kč"
