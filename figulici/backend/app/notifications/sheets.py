"""Optional append-only mirror of orders in Google Sheets.

The database stays the source of truth. When GOOGLE_SHEETS_SPREADSHEET_ID and
GOOGLE_SHEETS_CREDENTIALS_FILE (service-account JSON) are not configured, the
exporter is simply disabled and the shop works normally.

Values are written with valueInputOption=RAW, so nothing typed by a customer
can be interpreted as a spreadsheet formula.
"""

from __future__ import annotations

import logging
from typing import Protocol
from urllib.parse import quote

import httpx

from app.core.config import Settings, get_settings

log = logging.getLogger("figulici.sheets")

SCOPES = ["https://www.googleapis.com/auth/spreadsheets"]


class SheetsExporter(Protocol):
    def append_rows(self, rows: list[list[str]]) -> None: ...


class GoogleSheetsExporter:
    def __init__(self, settings: Settings):
        self.settings = settings
        self._credentials = None

    def _token(self) -> str:
        try:
            from google.auth.transport.requests import Request
            from google.oauth2 import service_account
        except ImportError as exc:  # pragma: no cover - depends on optional extra
            raise RuntimeError("Install the 'sheets' extra: pip install .[sheets]") from exc
        if self._credentials is None:
            self._credentials = service_account.Credentials.from_service_account_file(
                str(self.settings.google_sheets_credentials_file), scopes=SCOPES
            )
        if not self._credentials.valid:
            self._credentials.refresh(Request())
        return self._credentials.token

    def append_rows(self, rows: list[list[str]]) -> None:
        sheet = quote(f"'{self.settings.google_sheets_worksheet}'!A:L", safe="")
        url = (
            f"https://sheets.googleapis.com/v4/spreadsheets/{self.settings.google_sheets_spreadsheet_id}"
            f"/values/{sheet}:append"
        )
        resp = httpx.post(
            url,
            params={"valueInputOption": "RAW", "insertDataOption": "INSERT_ROWS"},
            headers={"Authorization": f"Bearer {self._token()}"},
            json={"values": rows},
            timeout=15,
        )
        resp.raise_for_status()


_override: SheetsExporter | None = None
_cached: SheetsExporter | None = None


def set_exporter(exporter: SheetsExporter | None) -> None:
    global _override
    _override = exporter


def get_exporter() -> SheetsExporter | None:
    global _cached
    if _override is not None:
        return _override
    settings = get_settings()
    if not settings.sheets_enabled:
        return None
    if _cached is None:
        _cached = GoogleSheetsExporter(settings)
    return _cached
