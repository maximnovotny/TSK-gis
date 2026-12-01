from __future__ import annotations

from fastapi import APIRouter, BackgroundTasks, Depends, HTTPException
from pydantic import BaseModel, ConfigDict, EmailStr, Field
from sqlalchemy import select

from app.content.models import ContactMessage, NewsletterSubscriber
from app.core.deps import DbSession, Now
from app.core.ratelimit import rate_limit
from app.notifications import service as notify
from app.settings import service as settings_service

router = APIRouter(prefix="/api", tags=["Kontakt a newsletter"])

NEWSLETTER_CONSENT = (
    "Souhlasím se zasíláním novinek o Figulících na uvedený e-mail. "
    "Souhlas mohu kdykoli odvolat odkazem v každém e-mailu."
)


class ContactIn(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    name: str = Field(min_length=1, max_length=120)
    email: EmailStr
    subject: str = Field(default="", max_length=200)
    message: str = Field(min_length=5, max_length=5000)
    website: str = Field(default="", max_length=200)  # honeypot


class NewsletterIn(BaseModel):
    model_config = ConfigDict(extra="forbid")

    email: EmailStr
    consent: bool
    website: str = Field(default="", max_length=200)


class OkOut(BaseModel):
    ok: bool = True
    message: str


@router.post(
    "/contact",
    response_model=OkOut,
    status_code=201,
    dependencies=[Depends(rate_limit("contact", "rate_limit_contact"))],
)
def contact(data: ContactIn, db: DbSession, now: Now, background: BackgroundTasks) -> OkOut:
    if data.website:
        raise HTTPException(400, "Zprávu se nepodařilo odeslat.")
    msg = ContactMessage(
        name=data.name, email=str(data.email), subject=data.subject, message=data.message, created_at=now
    )
    db.add(msg)
    db.commit()
    background.add_task(notify.process_contact_message, msg.id)
    return OkOut(message="Děkujeme! Ozveme se ti co nejdřív.")


@router.post(
    "/newsletter",
    response_model=OkOut,
    status_code=201,
    dependencies=[Depends(rate_limit("contact", "rate_limit_contact"))],
)
def newsletter(data: NewsletterIn, db: DbSession, now: Now) -> OkOut:
    if not settings_service.get(db, "newsletter_enabled"):
        raise HTTPException(409, "Newsletter zatím není spuštěný.")
    if data.website:
        raise HTTPException(400, "Přihlášení se nepodařilo.")
    if not data.consent:
        raise HTTPException(422, "Pro přihlášení k newsletteru je potřeba souhlas.")
    email = str(data.email).lower()
    sub = db.scalar(select(NewsletterSubscriber).where(NewsletterSubscriber.email == email))
    if sub is None:
        db.add(NewsletterSubscriber(email=email, consent_text=NEWSLETTER_CONSENT, consent_at=now))
    else:
        sub.unsubscribed_at = None
        sub.consent_at = now
        sub.consent_text = NEWSLETTER_CONSENT
    db.commit()
    return OkOut(message="Hotovo! Novinky ti budeme posílat na e-mail.")
