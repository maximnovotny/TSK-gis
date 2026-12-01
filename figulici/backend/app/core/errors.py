"""Uniform API error payloads: {"detail": str, "code": str, "errors": [...]}."""

from __future__ import annotations

from typing import Any

from fastapi import HTTPException


class ApiError(HTTPException):
    def __init__(self, status_code: int, code: str, detail: str, errors: list[Any] | None = None):
        super().__init__(status_code=status_code, detail=detail)
        self.code = code
        self.errors = errors or []
