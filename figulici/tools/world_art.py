"""Turn the generated world artwork into web-ready files.

Usage:
    python tools/world_art.py <folder with numbered originals>

The folder holds the images from docs/OBRAZKY-ZADANI.md named by their number,
e.g. 01.jpg, 03-wide.jpg, 03-tall.jpg, 08.png. Missing numbers are skipped, so
the script can be re-run whenever new or replacement images arrive. Output goes
to frontend/public/images/world/ (and characters/ for story portraits).

Needs Pillow, numpy and scipy.
"""

from __future__ import annotations

import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "frontend" / "public" / "images" / "world"
CHAR_OUT = ROOT / "frontend" / "public" / "images" / "characters"

# number -> island file name (cut-outs with transparent background)
ISLANDS = {
    "06": "dzungle",
    "07": "draci-hora",
    "08": "dino",
    "09": "jezirko",
    "10": "mestecko",
    "11": "poklad",
    "12": "dilna",
    "13": "trh",
}
# pose sheet no. 14, read left to right, top to bottom
GUIDE_POSES = ["mava", "ukazuje", "raduje", "hleda", "spi", "balonky"]
# story portraits (no. 15, 17, 19, 21, 23)
STORIES = {"15": "bubu", "17": "zelu", "19": "drako", "21": "axi", "23": "rexi"}


def find(src: Path, stem: str) -> Path | None:
    for ext in (".png", ".webp", ".jpg", ".jpeg"):
        p = src / f"{stem}{ext}"
        if p.exists():
            return p
    return None


def save(im: Image.Image, path: Path, quality: int = 80) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path, "WEBP", quality=quality, method=6, alpha_quality=90)
    print(f"  {path.relative_to(ROOT)}  {im.width}x{im.height}  {path.stat().st_size // 1024} kB")


def fit_width(im: Image.Image, width: int) -> Image.Image:
    if im.width <= width:
        return im
    return im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)


def trim(im: Image.Image, pad: int = 12) -> Image.Image:
    """Crop to the visible pixels, ignoring faint stray specks."""
    a = np.asarray(im.getchannel("A"))
    ys, xs = np.nonzero(a > 24)
    if not len(xs):
        return im
    box = (max(xs.min() - pad, 0), max(ys.min() - pad, 0), min(xs.max() + pad + 1, im.width), min(ys.max() + pad + 1, im.height))
    return im.crop(box)


def split_sheet(im: Image.Image, count: int) -> list[Image.Image]:
    """Cut a pose sheet into its figures, reading rows top to bottom, left to right.

    Each figure is the largest connected blob; small blobs (sparkles) go to the
    figure whose box they sit in.
    """
    a = np.asarray(im.getchannel("A"))
    labels, n = ndimage.label(a > 24, structure=np.ones((3, 3)))
    sizes = ndimage.sum_labels(np.ones_like(labels), labels, index=range(1, n + 1))
    big = [int(i) + 1 for i in np.argsort(sizes)[::-1][:count]]
    all_boxes = ndimage.find_objects(labels)
    boxes = {i: all_boxes[i - 1] for i in big}
    centres = {i: ((b[1].start + b[1].stop) / 2, (b[0].start + b[0].stop) / 2) for i, b in boxes.items()}
    mid_y = np.median([c[1] for c in centres.values()])
    big.sort(key=lambda i: (centres[i][1] > mid_y, centres[i][0]))
    smalls = [i for i in range(1, n + 1) if i not in big]
    out = []
    for i in big:
        ys, xs = boxes[i]
        keep = labels == i
        for j in smalls:
            sy, sx = all_boxes[j - 1]
            cy, cx = (sy.start + sy.stop) / 2, (sx.start + sx.stop) / 2
            if xs.start - 40 <= cx <= xs.stop + 40 and ys.start - 40 <= cy <= ys.stop + 40:
                keep |= labels == j
        alpha = np.where(keep, a, 0).astype(np.uint8)
        fig = im.copy()
        fig.putalpha(Image.fromarray(alpha))
        out.append(fig)
    return out


def key_out(im: Image.Image, bg: tuple[int, int, int], lo: float = 18, hi: float = 70) -> Image.Image:
    """Remove a flat background colour with soft edges (un-blends the colour)."""
    rgb = np.asarray(im.convert("RGB")).astype(np.float32)
    bgc = np.array(bg, dtype=np.float32)
    dist = np.linalg.norm(rgb - bgc, axis=2)
    alpha = np.clip((dist - lo) / (hi - lo), 0, 1)
    safe = np.maximum(alpha, 1e-3)[..., None]
    fg = np.clip((rgb - (1 - alpha[..., None]) * bgc) / safe, 0, 255)
    out = np.dstack([fg, alpha * 255]).astype(np.uint8)
    return Image.fromarray(out, "RGBA")


def main(src: Path) -> None:
    print("Nebe a panorama")
    for stem, name, width in (("03-wide", "nebe-den-siroke", 2400), ("03-tall", "nebe-den-vysoke", 1080),
                              ("04-wide", "nebe-noc-siroke", 2400), ("04-tall", "nebe-noc-vysoke", 1080),
                              ("01", "svet-panorama", 2400), ("02", "svet-panorama-mobil", 1080)):
        p = find(src, stem)
        if p:
            save(fit_width(Image.open(p).convert("RGB"), width), OUT / f"{name}.webp", 76)

    p = find(src, "05")
    if p:
        print("Mraky")
        im = Image.open(p).convert("RGB")
        bg = tuple(int(v) for v in np.median(np.asarray(im)[:20, :20].reshape(-1, 3), axis=0))
        cut = key_out(im, bg)
        prof = (np.asarray(cut.getchannel("A")) > 40).sum(axis=0)
        # clouds sit in one row: split at empty columns between them
        filled = prof > 0
        edges = np.flatnonzero(np.diff(filled.astype(int)))
        spans = list(zip(edges[::2] + 1, edges[1::2] + 1))
        spans = [s for s in spans if s[1] - s[0] > im.width * 0.04]
        for i, (x0, x1) in enumerate(spans, 1):
            save(fit_width(trim(cut.crop((x0, 0, x1, im.height))), 640), OUT / f"mrak-{i}.webp", 82)

    print("Ostrovy")
    for num, name in ISLANDS.items():
        p = find(src, num)
        if not p:
            print(f"  č. {num} ({name}) chybí")
            continue
        im = trim(Image.open(p).convert("RGBA"))
        save(fit_width(im, 960), OUT / f"ostrov-{name}.webp", 80)
        save(fit_width(im, 560), OUT / f"ostrov-{name}-560.webp", 80)

    p = find(src, "14")
    if p:
        print("Průvodce")
        for name, pose in zip(GUIDE_POSES, split_sheet(Image.open(p).convert("RGBA"), len(GUIDE_POSES))):
            save(fit_width(trim(pose), 520), OUT / f"pruvodce-{name}.webp", 82)

    for num, name in STORIES.items():
        p = find(src, num)
        if p:
            print(f"Příběh {name}")
            save(fit_width(Image.open(p).convert("RGB"), 1200), CHAR_OUT / f"{name}-pribeh.webp", 80)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(Path(sys.argv[1]))
