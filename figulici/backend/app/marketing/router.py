from __future__ import annotations

from fastapi import APIRouter, HTTPException

from app.core.deps import DbSession, Now
from app.marketing import service
from app.marketing.schemas import BundleOut, GiftRuleOut

router = APIRouter(prefix="/api", tags=["Balíčky a akce"])


@router.get("/bundles", response_model=list[BundleOut], summary="Aktivní balíčky")
def bundles(db: DbSession, now: Now) -> list[BundleOut]:
    return service.list_bundles(db, now)


@router.get("/bundles/{slug}", response_model=BundleOut)
def bundle(slug: str, db: DbSession, now: Now) -> BundleOut:
    b = service.get_bundle(db, slug, now)
    if b is None:
        raise HTTPException(404, "Balíček nebyl nalezen.")
    return b


@router.get("/gifts", response_model=list[GiftRuleOut], summary="Aktivní dárky zdarma")
def gifts(db: DbSession, now: Now) -> list[GiftRuleOut]:
    return service.active_gift_rules(db, now)
