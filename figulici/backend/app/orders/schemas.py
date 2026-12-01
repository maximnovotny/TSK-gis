from __future__ import annotations

import re
from datetime import datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, EmailStr, Field, field_validator

from app.cart.schemas import CartLineIn, QuoteOut

PHONE_RE = re.compile(r"^\+?[0-9 ]{9,20}$")


class CustomerIn(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    first_name: str = Field(min_length=1, max_length=80)
    last_name: str = Field(min_length=1, max_length=80)
    email: EmailStr
    phone: str | None = Field(default=None, max_length=40)

    @field_validator("phone")
    @classmethod
    def _phone(cls, v: str | None) -> str | None:
        if v is None or not v.strip():
            return None
        v = re.sub(r"[\s\-()/]", " ", v).strip()
        if not PHONE_RE.match(v):
            raise ValueError("Zadej telefon ve tvaru +420 123 456 789.")
        return re.sub(r"\s+", " ", v)

    @field_validator("first_name", "last_name")
    @classmethod
    def _no_markup(cls, v: str) -> str:
        if any(ch in v for ch in "<>{}"):
            raise ValueError("Jméno obsahuje nepovolené znaky.")
        return v


class OrderCreateIn(BaseModel):
    model_config = ConfigDict(extra="forbid")

    mode: Literal["order", "inquiry"]
    lines: list[CartLineIn] = Field(min_length=1, max_length=50)
    customer: CustomerIn
    delivery_method: Literal["personal", "shipping_arranged"]
    payment_method: Literal["cash_on_handover", "bank_transfer"]
    note: str = Field(default="", max_length=1000)
    accept_terms: bool = False
    expected_total: int | None = Field(default=None, ge=0)
    # Honeypot – real browsers leave it empty (hidden from people and screen readers).
    website: str = Field(default="", max_length=200)


class OrderCreatedOut(BaseModel):
    number: str
    kind: str
    status: str
    public_token: str
    items_total: int
    total: int | None


class PriceChangedOut(BaseModel):
    detail: str
    code: Literal["price_changed"]
    quote: QuoteOut


class OrderItemOut(BaseModel):
    id: int
    kind: str
    product_id: int | None
    name: str
    variant_name: str | None
    unit_price: int
    regular_unit_price: int
    surcharge: int
    quantity: int
    line_total: int
    components: list[OrderItemOut] = Field(default_factory=list)


class OrderPublicOut(BaseModel):
    number: str
    kind: str
    status: str
    status_label: str
    inquiry_status: str | None
    inquiry_status_label: str | None
    created_at: datetime
    first_name: str
    delivery_method: str
    delivery_label: str
    payment_method: str
    payment_label: str
    items: list[OrderItemOut]
    items_total: int
    savings: int
    shipping: int | None
    total: int | None
    offer_shipping: int | None
    offer_total: int | None
    offer_note: str
    offer_sent_at: datetime | None
    offer_valid_until: datetime | None
    offer_accepted_at: datetime | None
    offer_declined_at: datetime | None
    can_accept_offer: bool
    variable_symbol: str
    bank_account: str | None
    is_demo: bool


class OfferDecisionIn(BaseModel):
    model_config = ConfigDict(extra="forbid")

    accept_terms: bool = False
