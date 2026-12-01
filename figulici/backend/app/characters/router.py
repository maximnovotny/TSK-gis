from __future__ import annotations

from fastapi import APIRouter, HTTPException

from app.characters import service
from app.characters.schemas import CharacterDetailOut, CharacterOut
from app.core.deps import DbSession, Now

router = APIRouter(prefix="/api", tags=["Svět Figulíků"])


@router.get("/characters", response_model=list[CharacterOut])
def characters(db: DbSession) -> list[CharacterOut]:
    return service.list_characters(db)


@router.get("/characters/{slug}", response_model=CharacterDetailOut)
def character(slug: str, db: DbSession, now: Now) -> CharacterDetailOut:
    c = service.character_detail(db, slug, now)
    if c is None:
        raise HTTPException(404, "Postavička nebyla nalezena.")
    return c
