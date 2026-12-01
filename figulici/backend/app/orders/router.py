from __future__ import annotations

from fastapi import APIRouter, BackgroundTasks, Depends, HTTPException

from app.core.deps import DbSession, Now
from app.core.ratelimit import rate_limit
from app.notifications import service as notify
from app.orders import service
from app.orders.schemas import OfferDecisionIn, OrderCreatedOut, OrderCreateIn, OrderPublicOut

router = APIRouter(prefix="/api/orders", tags=["Objednávky"])


@router.post(
    "",
    response_model=OrderCreatedOut,
    status_code=201,
    summary="Odeslat objednávku nebo nezávaznou poptávku",
    dependencies=[Depends(rate_limit("orders", "rate_limit_orders", "rate_limit_orders_hourly"))],
)
def create_order(data: OrderCreateIn, db: DbSession, now: Now, background: BackgroundTasks) -> OrderCreatedOut:
    order = service.create_order(db, data, now)
    db.commit()
    background.add_task(notify.process_new_order, order.id)
    return OrderCreatedOut(
        number=order.number,
        kind=order.kind,
        status=order.status,
        public_token=order.public_token,
        items_total=order.items_total_halere,
        total=order.total_halere,
    )


def _by_token(db, token: str):
    if len(token) < 20 or len(token) > 64:
        raise HTTPException(404, "Objednávka nebyla nalezena.")
    order = service.load_order(db, public_token=token)
    if order is None:
        raise HTTPException(404, "Objednávka nebyla nalezena.")
    return order


@router.get("/public/{token}", response_model=OrderPublicOut, summary="Stav objednávky přes tajný odkaz")
def public_order(token: str, db: DbSession, now: Now) -> OrderPublicOut:
    return service.public_view(db, _by_token(db, token), now)


@router.post("/public/{token}/accept", response_model=OrderPublicOut, summary="Přijmout konečnou nabídku")
def accept(token: str, data: OfferDecisionIn, db: DbSession, now: Now, background: BackgroundTasks) -> OrderPublicOut:
    order = _by_token(db, token)
    service.accept_offer(db, order, now, data.accept_terms)
    db.commit()
    background.add_task(notify.process_offer_accepted, order.id)
    return service.public_view(db, order, now)


@router.post("/public/{token}/decline", response_model=OrderPublicOut, summary="Odmítnout nabídku")
def decline(token: str, db: DbSession, now: Now) -> OrderPublicOut:
    order = _by_token(db, token)
    service.decline_offer(order, now)
    db.commit()
    return service.public_view(db, order, now)
