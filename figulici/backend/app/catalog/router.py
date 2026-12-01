from __future__ import annotations

from typing import Literal

from fastapi import APIRouter, HTTPException, Query

from app.catalog import service
from app.catalog.schemas import CategoryOut, ProductDetailOut, ProductListOut
from app.core.deps import DbSession, Now

router = APIRouter(prefix="/api", tags=["Katalog"])


@router.get("/categories", response_model=list[CategoryOut], summary="Seznam kategorií")
def categories(db: DbSession) -> list[CategoryOut]:
    return service.list_categories(db)


@router.get("/products", response_model=ProductListOut, summary="Katalog s filtry a řazením")
def products(
    db: DbSession,
    now: Now,
    category: str | None = Query(None, max_length=80),
    q: str | None = Query(None, max_length=80),
    min_price: int | None = Query(None, ge=0, description="v haléřích"),
    max_price: int | None = Query(None, ge=0, description="v haléřích"),
    size: str | None = Query(None, max_length=60),
    availability: Literal["available", "in_stock", "made_to_order"] | None = None,
    featured: bool | None = None,
    sort: Literal["recommended", "price_asc", "price_desc", "name", "newest"] = "recommended",
    limit: int | None = Query(None, ge=1, le=200),
) -> ProductListOut:
    return service.list_products(
        db,
        now,
        category=category,
        q=q,
        min_price=min_price,
        max_price=max_price,
        size=size,
        availability=availability,
        featured=featured,
        sort=sort,
        limit=limit,
    )


@router.get("/products/{slug}", response_model=ProductDetailOut, summary="Detail produktu")
def product_detail(slug: str, db: DbSession, now: Now) -> ProductDetailOut:
    detail = service.product_detail(db, slug, now)
    if detail is None:
        raise HTTPException(404, "Produkt nebyl nalezen.")
    return detail
