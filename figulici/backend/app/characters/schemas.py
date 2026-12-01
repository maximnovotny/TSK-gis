from __future__ import annotations

from pydantic import BaseModel

from app.catalog.schemas import ProductCardOut


class CharacterOut(BaseModel):
    id: int
    slug: str
    name: str
    tagline: str
    short_story: str
    color_hex: str
    placeholder_kind: str
    image_url: str | None
    image_alt: str


class CharacterDetailOut(CharacterOut):
    story: str
    animation_url: str | None
    products: list[ProductCardOut]
