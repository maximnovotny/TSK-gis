"""Safe handling of uploaded product media.

Images are fully decoded with Pillow and re-encoded to WebP – this strips
metadata (EXIF/GPS) and neutralises polyglot files. Videos are accepted only
as MP4/WebM verified by their magic bytes. File names are random UUIDs.
"""

from __future__ import annotations

import io
import uuid
from dataclasses import dataclass
from pathlib import Path

from PIL import Image, ImageOps, UnidentifiedImageError

from app.core.config import get_settings
from app.core.errors import ApiError

MAX_SIDE = 2000
MAX_PIXELS = 40_000_000
MAX_VIDEO_MB = 50
ALLOWED_IMAGE_FORMATS = {"JPEG", "PNG", "WEBP", "GIF", "AVIF"}

Image.MAX_IMAGE_PIXELS = MAX_PIXELS


@dataclass
class StoredMedia:
    url: str
    media_type: str
    width: int | None
    height: int | None


def _target_dir(sub: str) -> Path:
    root = get_settings().media_root / sub
    root.mkdir(parents=True, exist_ok=True)
    return root


def store_image(data: bytes, sub: str = "products") -> StoredMedia:
    settings = get_settings()
    if len(data) > settings.max_upload_mb * 1024 * 1024:
        raise ApiError(413, "file_too_large", f"Obrázek je větší než {settings.max_upload_mb} MB.")
    try:
        with Image.open(io.BytesIO(data)) as probe:
            fmt = probe.format
            probe.verify()
        if fmt not in ALLOWED_IMAGE_FORMATS:
            raise ApiError(415, "unsupported_type", "Podporované formáty: JPEG, PNG, WebP, GIF, AVIF.")
        with Image.open(io.BytesIO(data)) as img:
            img = ImageOps.exif_transpose(img)
            img = img.convert("RGBA") if img.mode in ("RGBA", "LA", "P") else img.convert("RGB")
            img.thumbnail((MAX_SIDE, MAX_SIDE))
            name = f"{uuid.uuid4().hex}.webp"
            path = _target_dir(sub) / name
            img.save(path, "WEBP", quality=85, method=4)
            width, height = img.size
    except ApiError:
        raise
    except (UnidentifiedImageError, OSError, SyntaxError, Image.DecompressionBombError) as exc:
        raise ApiError(415, "invalid_image", "Soubor není platný obrázek.") from exc
    return StoredMedia(url=f"{settings.media_url_prefix}/{sub}/{name}", media_type="image", width=width, height=height)


def _video_ext(data: bytes) -> str | None:
    if len(data) >= 12 and data[4:8] == b"ftyp":
        return "mp4"
    if data[:4] == b"\x1a\x45\xdf\xa3":
        return "webm"
    return None


def store_video(data: bytes, sub: str = "products") -> StoredMedia:
    if len(data) > MAX_VIDEO_MB * 1024 * 1024:
        raise ApiError(413, "file_too_large", f"Video je větší než {MAX_VIDEO_MB} MB.")
    ext = _video_ext(data)
    if ext is None:
        raise ApiError(415, "unsupported_type", "Podporovaná videa: MP4, WebM.")
    name = f"{uuid.uuid4().hex}.{ext}"
    (_target_dir(sub) / name).write_bytes(data)
    return StoredMedia(url=f"{get_settings().media_url_prefix}/{sub}/{name}", media_type="video", width=None, height=None)


def delete_stored(url: str) -> None:
    """Remove a previously uploaded file (only inside MEDIA_ROOT)."""
    settings = get_settings()
    prefix = settings.media_url_prefix.rstrip("/") + "/"
    if not url.startswith(prefix):
        return
    root = settings.media_root.resolve()
    path = (root / url[len(prefix):]).resolve()
    if root in path.parents and path.is_file():
        path.unlink()
