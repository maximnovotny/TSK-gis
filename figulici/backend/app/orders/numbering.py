"""Duplicate-safe order numbers: FIG-<year>-<6 digits>.

The per-year counter is incremented with `UPDATE … RETURNING` inside the
order's transaction. On PostgreSQL the row lock serialises concurrent
checkouts; on SQLite the write lock does. A UNIQUE index on `orders.number`
is the final safety net.
"""

from __future__ import annotations

from sqlalchemy import insert, update
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.orders.models import OrderSequence


def next_order_number(db: Session, year: int, prefix: str = "FIG") -> str:
    scope = f"{prefix}-{year}"
    stmt = (
        update(OrderSequence)
        .where(OrderSequence.scope == scope)
        .values(last_value=OrderSequence.last_value + 1)
        .returning(OrderSequence.last_value)
    )
    value = db.execute(stmt).scalar_one_or_none()
    if value is None:
        try:
            with db.begin_nested():
                db.execute(insert(OrderSequence).values(scope=scope, last_value=0))
        except IntegrityError:
            pass  # another transaction created the row first
        value = db.execute(stmt).scalar_one()
    return f"{prefix}-{year}-{value:06d}"


def variable_symbol(number: str) -> str:
    """FIG-2026-000123 → 2026000123 (bank transfer reference)."""
    return "".join(ch for ch in number if ch.isdigit())[:10]
