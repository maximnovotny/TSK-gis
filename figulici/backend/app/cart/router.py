from __future__ import annotations

from fastapi import APIRouter, Depends

from app.cart.pricing import quote_cart
from app.cart.schemas import CartIn, QuoteOut
from app.core.deps import DbSession, Now
from app.core.ratelimit import rate_limit

router = APIRouter(prefix="/api/cart", tags=["Košík"])


@router.post(
    "/quote",
    response_model=QuoteOut,
    summary="Přepočet košíku na serveru",
    description="Klient posílá jen identifikátory a množství. Ceny, slevy, balíčky, "
    "upselly a dárky počítá výhradně server.",
    dependencies=[Depends(rate_limit("quote", "rate_limit_quote"))],
)
def quote(cart: CartIn, db: DbSession, now: Now) -> QuoteOut:
    return quote_cart(db, cart, now)
