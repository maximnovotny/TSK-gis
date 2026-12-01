from __future__ import annotations

from datetime import datetime

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.catalog.models import Product
from app.catalog.service import PRODUCT_LOAD, card
from app.characters.models import Character
from app.characters.schemas import CharacterDetailOut, CharacterOut


def to_out(c: Character) -> CharacterOut:
    return CharacterOut(
        id=c.id,
        slug=c.slug,
        name=c.name,
        tagline=c.tagline,
        short_story=c.short_story,
        color_hex=c.color_hex,
        placeholder_kind=c.placeholder_kind,
        image_url=c.image_url,
        image_alt=c.image_alt or c.name,
    )


def list_characters(db: Session) -> list[CharacterOut]:
    rows = db.scalars(
        select(Character).where(Character.is_published.is_(True)).order_by(Character.sort_order, Character.id)
    )
    return [to_out(c) for c in rows]


def character_detail(db: Session, slug: str, now: datetime) -> CharacterDetailOut | None:
    c = db.scalar(select(Character).where(Character.slug == slug, Character.is_published.is_(True)))
    if c is None:
        return None
    products = db.scalars(
        select(Product)
        .where(Product.character_id == c.id, Product.status == "active")
        .options(*PRODUCT_LOAD)
        .order_by(Product.sort_order)
    )
    return CharacterDetailOut(
        **to_out(c).model_dump(),
        story=c.story,
        animation_url=c.animation_url,
        products=[card(p, now) for p in products],
    )
