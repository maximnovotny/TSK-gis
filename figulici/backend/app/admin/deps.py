"""Admin authentication: opaque session cookie + double-submit CSRF token.

* `fig_admin` – HttpOnly, SameSite=Strict session cookie (digest stored in DB),
* `fig_csrf`  – readable cookie; unsafe requests must echo it in X-CSRF-Token.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Annotated

from fastapi import Depends, HTTPException, Request
from sqlalchemy import select

from app.admin.models import AdminSession, AdminUser
from app.core.deps import DbSession, Now
from app.core.security import constant_time_equals, token_digest

SESSION_COOKIE = "fig_admin"
CSRF_COOKIE = "fig_csrf"
CSRF_HEADER = "x-csrf-token"
SAFE_METHODS = {"GET", "HEAD", "OPTIONS"}


@dataclass
class AdminContext:
    user: AdminUser
    session: AdminSession

    @property
    def actor(self) -> str:
        return f"admin:{self.user.username}"


def admin_context(request: Request, db: DbSession, now: Now) -> AdminContext:
    token = request.cookies.get(SESSION_COOKIE)
    if not token:
        raise HTTPException(401, "Přihlas se prosím do administrace.")
    session = db.scalar(select(AdminSession).where(AdminSession.token_digest == token_digest(token)))
    if session is None or session.expires_at <= now:
        raise HTTPException(401, "Přihlášení vypršelo. Přihlas se prosím znovu.")
    user = db.get(AdminUser, session.user_id)
    if user is None or not user.is_active:
        raise HTTPException(401, "Účet není aktivní.")
    if request.method not in SAFE_METHODS and not constant_time_equals(
        request.headers.get(CSRF_HEADER), session.csrf_token
    ):
        raise HTTPException(403, "Neplatný bezpečnostní token (CSRF). Obnov stránku.")
    return AdminContext(user=user, session=session)


Admin = Annotated[AdminContext, Depends(admin_context)]
