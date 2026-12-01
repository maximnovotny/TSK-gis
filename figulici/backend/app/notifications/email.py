"""E-mail delivery with pluggable backends.

* console  – development: messages are written as .eml files into
             EMAIL_OUTBOX_DIR (never printed to logs, they contain personal data),
* smtp     – production: any SMTP provider (STARTTLS / SSL),
* disabled – nothing is sent; the order is still stored.

Sending never raises into the order flow: failures are recorded in
`email_log` and on the order (customer_email_status / operator_email_status).
"""

from __future__ import annotations

import logging
import smtplib
import ssl
from dataclasses import dataclass
from datetime import datetime
from email.message import EmailMessage
from email.utils import formatdate, make_msgid
from pathlib import Path
from typing import Any, Protocol
from zoneinfo import ZoneInfo

from jinja2 import Environment, FileSystemLoader, StrictUndefined, select_autoescape

from app.core.config import Settings, get_settings
from app.core.money import format_czk

log = logging.getLogger("figulici.email")

TEMPLATES_DIR = Path(__file__).parent / "templates"
PRAGUE = ZoneInfo("Europe/Prague")


def _fmt_date(value: datetime | None) -> str:
    if value is None:
        return ""
    d = value.astimezone(PRAGUE)
    return f"{d.day}. {d.month}. {d.year} {d:%H:%M}"


_env = Environment(
    loader=FileSystemLoader(TEMPLATES_DIR),
    autoescape=select_autoescape(enabled_extensions=("html",), default_for_string=False),
    undefined=StrictUndefined,
    trim_blocks=True,
    lstrip_blocks=True,
)
_env.filters["czk"] = format_czk
_env.filters["date"] = _fmt_date


@dataclass
class Mail:
    to: str
    subject: str
    html: str
    text: str
    reply_to: str | None = None


def render(template: str, subject: str, to: str, context: dict[str, Any], reply_to: str | None = None) -> Mail:
    html = _env.get_template(f"{template}.html").render(**context)
    text = _env.get_template(f"{template}.txt").render(**context)
    return Mail(to=to, subject=subject, html=html, text=text, reply_to=reply_to)


class EmailBackend(Protocol):
    def send(self, mail: Mail) -> None: ...


def _build_message(mail: Mail, settings: Settings) -> EmailMessage:
    msg = EmailMessage()
    msg["From"] = settings.email_from
    msg["To"] = mail.to
    msg["Subject"] = mail.subject
    msg["Date"] = formatdate(localtime=True)
    msg["Message-ID"] = make_msgid(domain="figulici.cz")
    reply_to = mail.reply_to or settings.email_reply_to
    if reply_to:
        msg["Reply-To"] = reply_to
    msg.set_content(mail.text)
    msg.add_alternative(mail.html, subtype="html")
    return msg


class ConsoleBackend:
    """Stores messages in the outbox directory for local testing."""

    def __init__(self, settings: Settings):
        self.settings = settings
        self.sent: list[Mail] = []

    def send(self, mail: Mail) -> None:
        outbox = self.settings.email_outbox_dir
        outbox.mkdir(parents=True, exist_ok=True)
        stamp = datetime.now(PRAGUE).strftime("%Y%m%d-%H%M%S-%f")
        path = outbox / f"{stamp}.eml"
        path.write_bytes(bytes(_build_message(mail, self.settings)))
        self.sent.append(mail)
        log.info("email stored in outbox: %s", path.name)


class SmtpBackend:
    def __init__(self, settings: Settings):
        if not settings.smtp_host:
            raise RuntimeError("SMTP_HOST is not configured")
        self.settings = settings

    def send(self, mail: Mail) -> None:
        s = self.settings
        msg = _build_message(mail, s)
        context = ssl.create_default_context()
        if s.smtp_security == "ssl":
            server: smtplib.SMTP = smtplib.SMTP_SSL(s.smtp_host, s.smtp_port, timeout=s.smtp_timeout, context=context)
        else:
            server = smtplib.SMTP(s.smtp_host, s.smtp_port, timeout=s.smtp_timeout)
        try:
            if s.smtp_security == "starttls":
                server.starttls(context=context)
            if s.smtp_username and s.smtp_password:
                server.login(s.smtp_username, s.smtp_password)
            server.send_message(msg)
        finally:
            try:
                server.quit()
            except Exception:  # noqa: BLE001, S110
                pass


class DisabledBackend:
    def send(self, mail: Mail) -> None:
        raise RuntimeError("e-mail is disabled (EMAIL_BACKEND=disabled)")


_backend_override: EmailBackend | None = None


def set_backend(backend: EmailBackend | None) -> None:
    """Tests inject a fake backend here."""
    global _backend_override
    _backend_override = backend


def get_backend() -> EmailBackend:
    if _backend_override is not None:
        return _backend_override
    settings = get_settings()
    if settings.email_backend == "smtp":
        return SmtpBackend(settings)
    if settings.email_backend == "disabled":
        return DisabledBackend()
    return ConsoleBackend(settings)
