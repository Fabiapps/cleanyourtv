#!/usr/bin/env python3
"""Rendert das Standard-Wallpaper des eigenen Launchers: Dämmerung über Bergketten, 1920 x 1080.

    python3 mein-launcher/tools/render_wallpaper.py [ausgabe.webp]

Ohne Argument schreibt es nach launcher/app/src/main/res/drawable-nodpi/mein_wallpaper.webp.
Braucht Pillow. Feste Zufallszahl, damit jeder Lauf dasselbe Bild ergibt.
"""
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

W, H = 1920, 1080
OUT = Path(__file__).resolve().parents[2] / "launcher/app/src/main/res/drawable-nodpi/mein_wallpaper.webp"


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def sky():
    # Von oben nach unten: Nachtblau, Violett, Altrosa am Horizont.
    stops = [(0.0, (30, 32, 72)), (0.35, (58, 44, 92)), (0.62, (110, 68, 112)), (0.80, (176, 104, 122))]
    img = Image.new("RGB", (W, H))
    px = img.load()
    for y in range(H):
        t = y / (H - 1)
        for i in range(len(stops) - 1):
            if stops[i][0] <= t <= stops[i + 1][0] or i == len(stops) - 2:
                a, b = stops[i], stops[i + 1]
                c = lerp(a[1], b[1], min(1.0, max(0.0, (t - a[0]) / (b[0] - a[0]))))
                break
        for x in range(W):
            px[x, y] = c
    return img


def glow(img):
    # Weiches Restlicht der untergegangenen Sonne, rechts der Mitte.
    layer = Image.new("RGB", (W, H), (0, 0, 0))
    d = ImageDraw.Draw(layer)
    cx, cy = int(W * 0.66), int(H * 0.60)
    for r in range(520, 0, -8):
        k = (1 - r / 520) ** 2
        d.ellipse((cx - r * 1.6, cy - r, cx + r * 1.6, cy + r), fill=(int(90 * k), int(52 * k), int(30 * k)))
    return layer.filter(ImageFilter.GaussianBlur(60))


def add(img, layer):
    a, b = img.load(), layer.load()
    for y in range(H):
        for x in range(W):
            p, q = a[x, y], b[x, y]
            a[x, y] = (min(255, p[0] + q[0]), min(255, p[1] + q[1]), min(255, p[2] + q[2]))


def ridge(rng, base, amp, seg, jag):
    """Punkte einer Bergkette von links nach rechts, mit grober Form und feinem Zacken."""
    pts = []
    phase = rng.uniform(0, math.tau)
    for i in range(seg + 1):
        x = i * W / seg
        y = base - amp * (0.55 + 0.45 * math.sin(i * 0.9 + phase)) * (0.6 + 0.4 * rng.random())
        pts.append((x, y))
    fine = []
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
        for k in range(6):
            t = k / 6
            fine.append((x0 + (x1 - x0) * t, y0 + (y1 - y0) * t + rng.uniform(-jag, jag)))
    fine.append(pts[-1])
    return fine + [(W, H), (0, H)]


def main():
    rng = random.Random(29112026)
    img = sky()
    add(img, glow(img))
    d = ImageDraw.Draw(img)
    # Hinten hell und dunstig, vorne dunkel: vier Ketten.
    for base, amp, seg, jag, col in [
        (700, 170, 9, 6, (96, 66, 110)),
        (790, 150, 7, 5, (70, 50, 92)),
        (900, 120, 6, 4, (46, 34, 70)),
        (1010, 80, 5, 3, (28, 22, 46)),
    ]:
        d.polygon(ridge(rng, base, amp, seg, jag), fill=col)
    img = img.filter(ImageFilter.GaussianBlur(1.2))
    # Leichtes Rauschen gegen Farbstufen im Verlauf.
    px = img.load()
    for y in range(H):
        for x in range(W):
            n = rng.randint(-2, 2)
            p = px[x, y]
            px[x, y] = (max(0, min(255, p[0] + n)), max(0, min(255, p[1] + n)), max(0, min(255, p[2] + n)))
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else OUT
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out, "WEBP", quality=88, method=6)
    print(f"{out} ({out.stat().st_size} Bytes)")


if __name__ == "__main__":
    main()
