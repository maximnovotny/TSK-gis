"""Operator settings stored in the database, with typed defaults in code.

Identification data of the operator is intentionally empty by default – it
must be filled in by the operator before the public launch, never invented.
"""

from __future__ import annotations

from typing import Any

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.settings.models import SiteSetting

DEFAULTS: dict[str, Any] = {
    # Operator identification (§ 435 OZ) – must be completed before launch.
    "operator_name": "",
    "operator_legal_form": "",
    "operator_ico": "",
    "operator_dic": "",
    "operator_address": "",
    "operator_registry": "",
    "contact_email": "",
    "contact_phone": "",
    "bank_account": "",
    "operator_notification_email": "",
    # Ordering
    "orders_enabled": True,
    "handover_info": "Místo a čas osobního předání domluvíme e-mailem nebo telefonicky.",
    "shipping_info": "Cenu zaslání ti po odeslání poptávky sdělíme e-mailem. Objednávka vznikne až po tvém výslovném potvrzení konečné ceny.",
    "payment_info": "Platit můžeš při osobním předání nebo bankovním převodem po potvrzení objednávky.",
    "offer_validity_days": 7,
    "terms_version": "pracovni-sablona-1",
    # Content flags
    "newsletter_enabled": False,
    "legal_pages_reviewed": False,
    "hero_image_url": "",
    "announcement": "",
}

PUBLIC_KEYS = (
    "operator_name",
    "operator_legal_form",
    "operator_ico",
    "operator_dic",
    "operator_address",
    "operator_registry",
    "contact_email",
    "contact_phone",
    "orders_enabled",
    "handover_info",
    "shipping_info",
    "payment_info",
    "offer_validity_days",
    "newsletter_enabled",
    "legal_pages_reviewed",
    "hero_image_url",
    "announcement",
    "terms_version",
)


def get_all(db: Session) -> dict[str, Any]:
    values = dict(DEFAULTS)
    for row in db.scalars(select(SiteSetting)):
        if row.key in DEFAULTS:
            values[row.key] = row.value
    return values


def get(db: Session, key: str) -> Any:
    row = db.get(SiteSetting, key)
    return row.value if row is not None else DEFAULTS.get(key)


def public(db: Session) -> dict[str, Any]:
    values = get_all(db)
    return {k: values[k] for k in PUBLIC_KEYS}


def update(db: Session, changes: dict[str, Any]) -> dict[str, Any]:
    for key, value in changes.items():
        if key not in DEFAULTS:
            continue
        expected = type(DEFAULTS[key])
        if expected is bool:
            value = bool(value)
        elif expected is int:
            value = int(value)
        else:
            value = "" if value is None else str(value).strip()
        row = db.get(SiteSetting, key)
        if row is None:
            db.add(SiteSetting(key=key, value=value))
        else:
            row.value = value
    db.flush()
    return get_all(db)
