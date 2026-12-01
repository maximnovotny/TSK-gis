"""FastAPI application factory for Figulíci.cz."""

from __future__ import annotations

import logging
import re
from contextlib import asynccontextmanager

from fastapi import FastAPI, HTTPException, Request
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from fastapi.staticfiles import StaticFiles
from sqlalchemy import text

from app import models  # noqa: F401 - register tables
from app.admin import auth_router as admin_auth
from app.admin import router as admin_general
from app.cart import router as cart_router
from app.catalog import admin_router as catalog_admin
from app.catalog import router as catalog_router
from app.characters import admin_router as characters_admin
from app.characters import router as characters_router
from app.content import router as content_router
from app.core.config import get_settings
from app.core.db import get_engine
from app.core.errors import ApiError
from app.marketing import admin_router as marketing_admin
from app.marketing import router as marketing_router
from app.orders import admin_router as orders_admin
from app.orders import router as orders_router
from app.settings import router as settings_router

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")


class _RedactTokens(logging.Filter):
    """Access logs must not contain order capability tokens (/orders/public/<token>)."""

    _re = re.compile(r"(/orders/public/)[A-Za-z0-9_\-]+")

    def filter(self, record: logging.LogRecord) -> bool:
        if isinstance(record.args, tuple):
            record.args = tuple(self._re.sub(r"\1***", a) if isinstance(a, str) else a for a in record.args)
        return True


logging.getLogger("uvicorn.access").addFilter(_RedactTokens())
logging.getLogger("httpx").setLevel(logging.WARNING)

DESCRIPTION = """
API e-shopu **Figulíci.cz**. Všechny ceny jsou celá čísla v **haléřích**
(14900 = 149 Kč) a počítá je výhradně server.

* veřejné endpointy: katalog, balíčky, příběhy, přepočet košíku, objednávky,
* `/api/admin/*`: vyžaduje přihlášení (cookie `fig_admin`) a u zápisů hlavičku
  `X-CSRF-Token` s hodnotou cookie `fig_csrf`.
"""


@asynccontextmanager
async def lifespan(app: FastAPI):
    settings = get_settings()
    settings.media_root.mkdir(parents=True, exist_ok=True)
    yield


def create_app() -> FastAPI:
    settings = get_settings()
    app = FastAPI(
        title="Figulíci.cz API",
        version="1.0.0",
        description=DESCRIPTION,
        lifespan=lifespan,
        docs_url="/docs",
        redoc_url="/redoc",
        openapi_url="/openapi.json",
    )

    if settings.cors_origins:
        app.add_middleware(
            CORSMiddleware,
            allow_origins=settings.cors_origins,
            allow_credentials=True,
            allow_methods=["GET", "POST", "PUT", "PATCH", "DELETE"],
            allow_headers=["Content-Type", "X-CSRF-Token"],
        )

    @app.middleware("http")
    async def security_headers(request: Request, call_next):
        response = await call_next(request)
        response.headers.setdefault("X-Content-Type-Options", "nosniff")
        response.headers.setdefault("Referrer-Policy", "strict-origin-when-cross-origin")
        response.headers.setdefault("X-Frame-Options", "DENY")
        if request.url.path.startswith("/api/admin") or request.url.path.startswith("/api/orders/public"):
            response.headers["Cache-Control"] = "no-store"
        return response

    @app.exception_handler(ApiError)
    async def api_error(_: Request, exc: ApiError):
        return JSONResponse(
            status_code=exc.status_code,
            content={"detail": exc.detail, "code": exc.code, "errors": exc.errors},
        )

    @app.exception_handler(RequestValidationError)
    async def validation_error(_: Request, exc: RequestValidationError):
        errors = []
        for e in exc.errors():
            loc = [str(x) for x in e.get("loc", ()) if x not in ("body",)]
            msg = e.get("msg", "Neplatná hodnota")
            if msg.startswith("Value error, "):
                msg = msg.removeprefix("Value error, ")
            errors.append({"field": ".".join(loc), "message": msg, "type": e.get("type")})
        return JSONResponse(
            status_code=422,
            content={"detail": "Zkontroluj prosím vyplněné údaje.", "code": "validation_error", "errors": errors},
        )

    @app.exception_handler(HTTPException)
    async def http_error(_: Request, exc: HTTPException):
        return JSONResponse(
            status_code=exc.status_code,
            content={"detail": exc.detail, "code": f"http_{exc.status_code}", "errors": []},
            headers=getattr(exc, "headers", None),
        )

    @app.get("/api/health", tags=["Provoz"])
    def health() -> dict:
        with get_engine().connect() as conn:
            conn.execute(text("SELECT 1"))
        return {"status": "ok", "environment": settings.environment}

    for module in (
        catalog_router,
        marketing_router,
        characters_router,
        cart_router,
        orders_router,
        content_router,
        settings_router,
        admin_auth,
        admin_general,
        catalog_admin,
        orders_admin,
        marketing_admin,
        characters_admin,
    ):
        app.include_router(module.router)

    settings.media_root.mkdir(parents=True, exist_ok=True)
    app.mount(settings.media_url_prefix, StaticFiles(directory=settings.media_root), name="media")
    return app


app = create_app()
