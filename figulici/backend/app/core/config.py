"""Application settings.

Every secret and environment-specific value comes from environment variables
(or a local `.env` file during development). Nothing secret is hard-coded.
"""

from __future__ import annotations

from functools import lru_cache
from pathlib import Path
from typing import Literal

from pydantic import Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

BACKEND_DIR = Path(__file__).resolve().parents[2]

INSECURE_DEFAULT_SECRET = "dev-only-insecure-secret-change-me"  # noqa: S105


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    environment: Literal["development", "test", "production"] = "development"

    # --- database -------------------------------------------------------
    database_url: str = f"sqlite:///{BACKEND_DIR / 'var' / 'figulici.db'}"

    # --- security -------------------------------------------------------
    secret_key: str = INSECURE_DEFAULT_SECRET
    cookie_secure: bool = False
    admin_session_hours: int = 12
    # Number of reverse proxies in front of the API that append to
    # X-Forwarded-For (Caddy in production, Next.js rewrites locally).
    trusted_proxy_hops: int = 0
    cors_origins: list[str] = Field(default_factory=list)

    # Bootstrap administrator (created only when no admin exists yet).
    admin_username: str | None = None
    admin_password: str | None = None

    # --- rate limits ("<count>/<seconds>") --------------------------------
    rate_limit_orders: str = "5/60"
    rate_limit_orders_hourly: str = "20/3600"
    rate_limit_contact: str = "5/600"
    rate_limit_login: str = "10/600"
    rate_limit_quote: str = "120/60"

    # --- public site ----------------------------------------------------
    site_url: str = "http://localhost:3000"
    shop_name: str = "Figulíci"

    # --- media ----------------------------------------------------------
    media_root: Path = BACKEND_DIR / "var" / "media"
    media_url_prefix: str = "/media"
    max_upload_mb: int = 5

    # --- e-mail ---------------------------------------------------------
    email_backend: Literal["console", "smtp", "disabled"] = "console"
    email_outbox_dir: Path = BACKEND_DIR / "var" / "outbox"
    email_from: str = "Figulíci <objednavky@figulici.cz>"
    email_reply_to: str | None = None
    operator_notification_email: str | None = None
    smtp_host: str | None = None
    smtp_port: int = 587
    smtp_username: str | None = None
    smtp_password: str | None = None
    smtp_security: Literal["starttls", "ssl", "none"] = "starttls"
    smtp_timeout: int = 15

    # --- Google Sheets (optional) ----------------------------------------
    google_sheets_spreadsheet_id: str | None = None
    google_sheets_worksheet: str = "Objednávky"
    google_sheets_credentials_file: Path | None = None

    # --- backups --------------------------------------------------------
    backup_dir: Path = BACKEND_DIR / "var" / "backups"
    backup_keep: int = 14

    # --- seed -----------------------------------------------------------
    seed_demo_data: bool = False

    @model_validator(mode="after")
    def _production_guards(self) -> Settings:
        if self.environment == "production":
            if self.secret_key == INSECURE_DEFAULT_SECRET or len(self.secret_key) < 32:
                raise ValueError("SECRET_KEY must be set to a random value (32+ chars) in production")
            if not self.cookie_secure:
                raise ValueError("COOKIE_SECURE must be true in production (HTTPS only)")
            if self.admin_password and len(self.admin_password) < 12:
                raise ValueError("ADMIN_PASSWORD must have at least 12 characters in production")
        return self

    @property
    def is_sqlite(self) -> bool:
        return self.database_url.startswith("sqlite")

    @property
    def sheets_enabled(self) -> bool:
        return bool(self.google_sheets_spreadsheet_id and self.google_sheets_credentials_file)


@lru_cache
def get_settings() -> Settings:
    return Settings()
