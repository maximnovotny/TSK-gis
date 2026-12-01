from __future__ import annotations

from typing import Any

from fastapi import APIRouter

from app.core.deps import DbSession, Now
from app.marketing.service import active_gift_rules, list_bundles
from app.settings import service

router = APIRouter(prefix="/api", tags=["Nastavení"])


@router.get("/settings/public", summary="Veřejné údaje provozovatele a nastavení webu")
def public_settings(db: DbSession) -> dict[str, Any]:
    return service.public(db)


@router.get("/promotions", summary="Aktivní akce pro úvodní stránku a košík")
def promotions(db: DbSession, now: Now) -> dict[str, Any]:
    return {
        "bundles": [b.model_dump() for b in list_bundles(db, now)],
        "gifts": [g.model_dump() for g in active_gift_rules(db, now)],
    }
