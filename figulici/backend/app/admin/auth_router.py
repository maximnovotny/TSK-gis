from __future__ import annotations

from datetime import timedelta

from fastapi import APIRouter, Depends, HTTPException, Response
from pydantic import BaseModel, ConfigDict, Field
from sqlalchemy import delete, select

from app.admin.deps import CSRF_COOKIE, SESSION_COOKIE, Admin
from app.admin.models import AdminSession, AdminUser
from app.core.config import get_settings
from app.core.deps import DbSession, Now
from app.core.ratelimit import rate_limit
from app.core.security import new_token, token_digest, verify_password

router = APIRouter(prefix="/api/admin/auth", tags=["Administrace – přihlášení"])


class LoginIn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    username: str = Field(min_length=1, max_length=80)
    password: str = Field(min_length=1, max_length=200)


class MeOut(BaseModel):
    username: str
    csrf_token: str


def _set_cookies(response: Response, token: str, csrf: str, max_age: int) -> None:
    secure = get_settings().cookie_secure
    response.set_cookie(SESSION_COOKIE, token, max_age=max_age, httponly=True, secure=secure, samesite="strict", path="/")
    response.set_cookie(CSRF_COOKIE, csrf, max_age=max_age, httponly=False, secure=secure, samesite="strict", path="/")


@router.post("/login", response_model=MeOut, dependencies=[Depends(rate_limit("login", "rate_limit_login"))])
def login(data: LoginIn, response: Response, db: DbSession, now: Now) -> MeOut:
    user = db.scalar(select(AdminUser).where(AdminUser.username == data.username.strip()))
    ok = verify_password(user.password_hash if user else None, data.password)
    if not ok or user is None or not user.is_active:
        raise HTTPException(401, "Nesprávné přihlašovací údaje.")
    hours = get_settings().admin_session_hours
    db.execute(delete(AdminSession).where(AdminSession.expires_at <= now))
    token, csrf = new_token(), new_token(24)
    db.add(AdminSession(user_id=user.id, token_digest=token_digest(token), csrf_token=csrf, created_at=now, expires_at=now + timedelta(hours=hours)))
    user.last_login_at = now
    db.commit()
    _set_cookies(response, token, csrf, hours * 3600)
    return MeOut(username=user.username, csrf_token=csrf)


@router.get("/me", response_model=MeOut)
def me(ctx: Admin) -> MeOut:
    return MeOut(username=ctx.user.username, csrf_token=ctx.session.csrf_token)


@router.post("/logout", status_code=204)
def logout(ctx: Admin, response: Response, db: DbSession) -> Response:
    db.delete(ctx.session)
    db.commit()
    response.delete_cookie(SESSION_COOKIE, path="/")
    response.delete_cookie(CSRF_COOKIE, path="/")
    response.status_code = 204
    return response
