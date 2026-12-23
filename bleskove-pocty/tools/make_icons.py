"""Vygeneruje ikony aplikace a logo na úvodní obrazovku z tools/logo.png.

Spuštění: python3 tools/make_icons.py   (potřebuje Pillow a numpy)
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
MAIN = ROOT / "app/src/main"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}

# Kružnice opsaná stopkám v logo.png (střed a poloměr v pixelech).
CX, CY, R = 617, 605, 553
# Adaptivní ikona má 108 dp a launcher zaručeně ukáže jen kruh o průměru 66 dp.
# Stopky zabírají 60 dp, aby se v kulaté ikoně nedotýkaly okraje.
CANVAS = round(2 * R * 108 / 60)


def adaptive(logo):
    """Logo na větší ploše: stopky v bezpečné zóně, modrý přechod až do krajů."""
    a = np.asarray(logo).astype(float)
    h, w, _ = a.shape
    x0, y0 = round(CANVAS / 2 - CX), round(CANVAS / 2 - CY)
    # Barva přechodu po řádcích z krajů obrázku, vyhlazená a protažená nahoru a dolů.
    edge = np.concatenate([a[:, 4:40], a[:, w - 40:w - 4]], axis=1).mean(axis=1)
    rows = np.arange(h)
    fit = np.stack([np.polyval(np.polyfit(rows[4:-4], edge[4:-4, c], 5), rows) for c in range(3)], axis=1)
    fit = fit[np.clip(np.arange(CANVAS) - y0, 4, h - 5)]
    out = np.repeat(fit[:, None, :], CANVAS, axis=1)
    # Okraj obrázku se do přechodu prolne, aby nebyl vidět spoj.
    fx = np.clip((np.minimum(np.arange(w), w - 1 - np.arange(w)) - 4) / 50, 0, 1)
    fy = np.clip((np.minimum(rows, h - 1 - rows) - 4) / 50, 0, 1)
    m = np.minimum(fy[:, None], fx[None, :])[..., None]
    part = out[y0:y0 + h, x0:x0 + w]
    out[y0:y0 + h, x0:x0 + w] = part * (1 - m) + a * m
    return Image.fromarray(np.clip(out + 0.5, 0, 255).astype("uint8"))


def rounded(logo, size, radius=0.22):
    big = size * 4
    mask = Image.new("L", (big, big), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, big - 1, big - 1), big * radius, fill=255)
    im = logo.resize((size, size), Image.LANCZOS).convert("RGBA")
    im.putalpha(mask.resize((size, size), Image.LANCZOS))
    return im


def main():
    logo = Image.open(ROOT / "tools/logo.png").convert("RGB")
    logo = logo.crop((2, 2, logo.width - 2, logo.height - 2))  # tmavší krajní pixely
    full = Image.new("RGB", (logo.width + 4, logo.height + 4))
    full.paste(logo.resize(full.size, Image.LANCZOS))
    adapt = adaptive(full)
    for name, k in DENSITIES.items():
        d = MAIN / f"res/mipmap-{name}"
        d.mkdir(parents=True, exist_ok=True)
        rounded(full, round(48 * k)).save(d / "ic_launcher.png", optimize=True)
        n = round(108 * k)
        adapt.resize((n, n), Image.LANCZOS).save(d / "ic_launcher_art.webp", quality=92, method=6)
    rounded(full, 192).save(MAIN / "assets/logo.png", optimize=True)


if __name__ == "__main__":
    main()
