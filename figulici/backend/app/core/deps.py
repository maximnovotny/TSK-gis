from __future__ import annotations

from datetime import datetime
from typing import Annotated

from fastapi import Depends
from sqlalchemy.orm import Session

from app.core.db import get_db, utcnow

DbSession = Annotated[Session, Depends(get_db)]


def get_now() -> datetime:
    """Injectable clock – tests override it to check time-bound promotions."""
    return utcnow()


Now = Annotated[datetime, Depends(get_now)]
