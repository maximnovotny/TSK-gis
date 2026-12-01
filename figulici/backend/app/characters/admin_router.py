from __future__ import annotations

from fastapi import APIRouter, HTTPException
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError

from app.admin.deps import Admin
from app.admin.schemas import CharacterAdminOut, CharacterIn
from app.characters.models import Character
from app.core.deps import DbSession
from app.core.errors import ApiError

router = APIRouter(prefix="/api/admin/characters", tags=["Administrace – příběhy"])


def _out(c: Character) -> CharacterAdminOut:
    return CharacterAdminOut(
        id=c.id,
        **{k: getattr(c, k) for k in CharacterIn.model_fields},
    )


@router.get("", response_model=list[CharacterAdminOut])
def list_characters(ctx: Admin, db: DbSession) -> list[CharacterAdminOut]:
    return [_out(c) for c in db.scalars(select(Character).order_by(Character.sort_order, Character.id))]


@router.post("", response_model=CharacterAdminOut, status_code=201)
def create_character(data: CharacterIn, ctx: Admin, db: DbSession) -> CharacterAdminOut:
    c = Character(**data.model_dump())
    db.add(c)
    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        raise ApiError(409, "slug_taken", "Postavička se stejnou URL nebo QR kódem už existuje.") from exc
    return _out(c)


@router.put("/{character_id}", response_model=CharacterAdminOut)
def update_character(character_id: int, data: CharacterIn, ctx: Admin, db: DbSession) -> CharacterAdminOut:
    c = db.get(Character, character_id)
    if c is None:
        raise HTTPException(404, "Postavička nebyla nalezena.")
    for k, v in data.model_dump().items():
        setattr(c, k, v)
    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        raise ApiError(409, "slug_taken", "Postavička se stejnou URL nebo QR kódem už existuje.") from exc
    return _out(c)


@router.delete("/{character_id}", status_code=204)
def delete_character(character_id: int, ctx: Admin, db: DbSession) -> None:
    c = db.get(Character, character_id)
    if c is None:
        raise HTTPException(404, "Postavička nebyla nalezena.")
    db.delete(c)
    db.commit()
