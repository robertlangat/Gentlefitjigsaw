#!/usr/bin/env python3
"""
Generates GentleFit Jigsaw's original bundled artwork, sounds, license manifest
and the sample remote catalog. Every image is drawn procedurally by this script
and dedicated to the public domain (CC0 1.0) by the GentleFit Jigsaw project.

Usage:  python3 tools/generate_assets.py
Writes: app/src/main/assets/{puzzles,sounds,sample-catalog}/ and
        app/src/main/assets/puzzles/manifest.json
"""
import json
import math
import os
import random
import struct
import wave

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
OUT_IMG = os.path.join(ASSETS, "puzzles")
SIZE = 1200          # final pixel size (square)
SS = 2               # supersampling factor for smooth edges
W = SIZE * SS


# ----------------------------------------------------------------- helpers
def lerp(a, b, t):
    return a + (b - a) * t


def mix(c1, c2, t):
    return tuple(int(lerp(c1[i], c2[i], t)) for i in range(3))


def vgradient(top, bottom, w=W, h=W):
    t = np.linspace(0, 1, h)[:, None]
    arr = np.zeros((h, w, 3))
    for i in range(3):
        arr[:, :, i] = top[i] + (bottom[i] - top[i]) * t
    return Image.fromarray(arr.astype(np.uint8), "RGB")


def radial(center, inner, outer, w=W, h=W, radius=None):
    radius = radius or w * 0.75
    yy, xx = np.mgrid[0:h, 0:w]
    d = np.clip(np.hypot(xx - center[0], yy - center[1]) / radius, 0, 1)[:, :, None]
    inner = np.array(inner)[None, None, :]
    outer = np.array(outer)[None, None, :]
    return Image.fromarray((inner + (outer - inner) * d).astype(np.uint8), "RGB")


def grain(img, amount=6, seed=0):
    rng = np.random.default_rng(seed)
    a = np.asarray(img).astype(np.int16)
    a = a + rng.integers(-amount, amount + 1, size=a.shape[:2])[:, :, None]
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGB")


def finish(img, name, seed):
    img = img.resize((SIZE, SIZE), Image.LANCZOS)
    img = grain(img, 4, seed)
    path = os.path.join(OUT_IMG, name + ".jpg")
    img.save(path, "JPEG", quality=86, optimize=True, progressive=True)
    return path


def petal_flower(d, cx, cy, r, petals, color, center, rot=0.0, inner=None):
    for k in range(petals):
        a = rot + 2 * math.pi * k / petals
        px = cx + math.cos(a) * r * 0.55
        py = cy + math.sin(a) * r * 0.55
        pr = r * 0.48
        # petal = rotated ellipse approximated by polygon
        pts = []
        for t in range(24):
            th = 2 * math.pi * t / 24
            ex = math.cos(th) * pr
            ey = math.sin(th) * pr * 0.55
            pts.append((px + ex * math.cos(a) - ey * math.sin(a), py + ex * math.sin(a) + ey * math.cos(a)))
        d.polygon(pts, fill=color)
        if inner:
            pts2 = [((x - px) * 0.55 + px, (y - py) * 0.55 + py) for x, y in pts]
            d.polygon(pts2, fill=inner)
    d.ellipse([cx - r * 0.22, cy - r * 0.22, cx + r * 0.22, cy + r * 0.22], fill=center)
    for k in range(14):
        a = 2 * math.pi * k / 14
        dx, dy = math.cos(a) * r * 0.13, math.sin(a) * r * 0.13
        d.ellipse([cx + dx - r * 0.025, cy + dy - r * 0.025, cx + dx + r * 0.025, cy + dy + r * 0.025],
                  fill=mix(center, (60, 30, 10), 0.5))


# ----------------------------------------------------------------- styles
def flowers_meadow(seed):
    rng = random.Random(seed)
    img = vgradient((176, 214, 160), (74, 120, 70))
    d = ImageDraw.Draw(img)
    for _ in range(140):  # grass blades
        x = rng.uniform(0, W)
        h = rng.uniform(W * 0.1, W * 0.35)
        c = mix((60, 110, 55), (130, 170, 90), rng.random())
        d.polygon([(x, W), (x + rng.uniform(-40, 40), W - h), (x + 18, W)], fill=c)
    palette = [(236, 92, 110), (250, 186, 72), (255, 244, 230), (170, 120, 210), (245, 140, 70)]
    for _ in range(22):
        r = rng.uniform(W * 0.05, W * 0.12)
        petal_flower(d, rng.uniform(0, W), rng.uniform(W * 0.2, W), r, rng.choice([5, 6, 8]),
                     rng.choice(palette), (250, 200, 60), rng.random() * 6)
    return img


def flowers_bouquet(seed):
    rng = random.Random(seed)
    img = radial((W / 2, W / 2), (250, 236, 220), (196, 150, 140))
    d = ImageDraw.Draw(img)
    palette = [(214, 58, 86), (240, 120, 150), (252, 210, 220), (200, 70, 120), (255, 170, 90)]
    for i in range(30):
        a = rng.random() * 2 * math.pi
        dist = rng.random() ** 0.6 * W * 0.38
        cx, cy = W / 2 + math.cos(a) * dist, W / 2 + math.sin(a) * dist
        r = rng.uniform(W * 0.07, W * 0.13)
        col = rng.choice(palette)
        for ring in range(4):  # rose-like rings
            rr = r * (1 - ring * 0.22)
            petal_flower(d, cx, cy, rr, 7 + ring, mix(col, (80, 10, 30), ring * 0.15),
                         mix(col, (120, 20, 40), 0.4), rng.random() * 6)
    for _ in range(40):  # leaves
        x, y = rng.uniform(0, W), rng.uniform(0, W)
        if math.hypot(x - W / 2, y - W / 2) < W * 0.36:
            continue
        a = rng.random() * math.pi
        L = rng.uniform(80, 180)
        d.polygon([(x, y), (x + math.cos(a + 0.4) * L * 0.5, y + math.sin(a + 0.4) * L * 0.5),
                   (x + math.cos(a) * L, y + math.sin(a) * L), (x + math.cos(a - 0.4) * L * 0.5, y + math.sin(a - 0.4) * L * 0.5)],
                  fill=mix((60, 120, 70), (110, 160, 90), rng.random()))
    return img


def flowers_sunflowers(seed):
    rng = random.Random(seed)
    img = vgradient((120, 180, 235), (210, 236, 250))
    d = ImageDraw.Draw(img)
    d.rectangle([0, W * 0.72, W, W], fill=(96, 140, 60))
    for _ in range(18):
        x = rng.uniform(0, W)
        y = rng.uniform(W * 0.35, W * 0.9)
        r = rng.uniform(W * 0.07, W * 0.13) * (0.6 + y / W * 0.6)
        d.line([(x, y), (x + rng.uniform(-30, 30), W)], fill=(70, 120, 50), width=int(r * 0.16))
        petal_flower(d, x, y, r, 16, (250, 196, 40), (110, 64, 24), rng.random() * 6, inner=(255, 220, 90))
    return img


def nature_mountains(seed):
    rng = random.Random(seed)
    sky_top, sky_bot = (250, 196, 150), (255, 236, 210)
    img = vgradient(sky_top, sky_bot)
    d = ImageDraw.Draw(img)
    d.ellipse([W * 0.62, W * 0.12, W * 0.82, W * 0.32], fill=(255, 250, 230))
    layers = [(170, 140, 160), (130, 110, 140), (96, 86, 120), (60, 64, 92), (36, 46, 66)]
    for i, col in enumerate(layers):
        base = W * (0.38 + i * 0.12)
        pts = [(0, W)]
        x = 0
        y = base
        while x <= W + 40:
            pts.append((x, y))
            x += rng.uniform(30, 90)
            y = base + rng.uniform(-W * 0.09, W * 0.05) * (1 - i * 0.12)
        pts.append((W, W))
        d.polygon(pts, fill=col)
    for _ in range(60):  # pines in the foreground
        x = rng.uniform(0, W)
        h = rng.uniform(80, 220)
        y = W - rng.uniform(0, W * 0.12)
        d.polygon([(x, y - h), (x - h * 0.25, y), (x + h * 0.25, y)], fill=(24, 36, 44))
    return img.filter(ImageFilter.SMOOTH)


def nature_lake(seed):
    rng = random.Random(seed)
    img = vgradient((120, 170, 210), (220, 235, 240), h=W)
    d = ImageDraw.Draw(img)
    horizon = W * 0.5
    for i in range(3):
        base = horizon - i * 40
        pts = [(0, horizon)]
        for x in range(0, W + 60, 60):
            pts.append((x, base - rng.uniform(40, 160) * (1 + i * 0.4)))
        pts.append((W, horizon))
        d.polygon(pts, fill=mix((60, 100, 80), (150, 180, 170), i / 3))
    top = img.crop((0, 0, W, int(horizon)))
    refl = top.transpose(Image.FLIP_TOP_BOTTOM).filter(ImageFilter.GaussianBlur(6))
    refl = Image.blend(refl, Image.new("RGB", refl.size, (70, 120, 150)), 0.35)
    img.paste(refl, (0, int(horizon)))
    d = ImageDraw.Draw(img)
    for _ in range(120):  # ripples
        y = rng.uniform(horizon + 10, W)
        x = rng.uniform(0, W)
        L = rng.uniform(30, 160)
        d.line([(x, y), (x + L, y)], fill=(200, 225, 235), width=3)
    return img


def nature_forest(seed):
    rng = random.Random(seed)
    img = vgradient((210, 230, 200), (90, 130, 90))
    d = ImageDraw.Draw(img)
    for depth in range(5):
        col = mix((170, 200, 170), (40, 70, 50), depth / 4)
        for _ in range(14):
            x = rng.uniform(-50, W + 50)
            w = rng.uniform(20, 60) * (1 + depth * 0.5)
            d.rectangle([x, 0, x + w, W], fill=mix(col, (80, 60, 40), 0.35))
            for k in range(6):
                cy = rng.uniform(0, W * 0.7)
                r = rng.uniform(60, 160) * (1 + depth * 0.3)
                d.ellipse([x + w / 2 - r, cy - r * 0.7, x + w / 2 + r, cy + r * 0.7], fill=col)
    for _ in range(300):  # light specks
        x, y = rng.uniform(0, W), rng.uniform(0, W)
        r = rng.uniform(2, 7)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(240, 240, 190))
    return img.filter(ImageFilter.GaussianBlur(1.2))


def animals_koi(seed):
    rng = random.Random(seed)
    img = radial((W * 0.4, W * 0.4), (60, 120, 130), (20, 50, 70))
    d = ImageDraw.Draw(img)
    for _ in range(14):  # lily pads
        x, y, r = rng.uniform(0, W), rng.uniform(0, W), rng.uniform(70, 150)
        a = rng.uniform(0, 360)
        d.pieslice([x - r, y - r, x + r, y + r], a + 25, a + 360, fill=(70, 140, 80))
    for _ in range(11):
        x, y = rng.uniform(100, W - 100), rng.uniform(100, W - 100)
        a = rng.random() * 2 * math.pi
        L = rng.uniform(160, 260)
        col = rng.choice([(245, 120, 40), (250, 250, 245), (230, 60, 40)])
        pts = []
        for t in range(40):
            th = 2 * math.pi * t / 40
            ex, ey = math.cos(th) * L * 0.5, math.sin(th) * L * 0.18 * (1.2 - abs(math.cos(th)) * 0.4)
            pts.append((x + ex * math.cos(a) - ey * math.sin(a), y + ex * math.sin(a) + ey * math.cos(a)))
        tx, ty = x - math.cos(a) * L * 0.5, y - math.sin(a) * L * 0.5
        perp = a + math.pi / 2
        d.polygon([(tx, ty), (tx - math.cos(a - 0.5) * L * 0.3, ty - math.sin(a - 0.5) * L * 0.3),
                   (tx - math.cos(a + 0.5) * L * 0.3, ty - math.sin(a + 0.5) * L * 0.3)], fill=col)
        d.polygon(pts, fill=col)
        for _ in range(3):  # spots
            s = rng.uniform(-0.3, 0.3) * L
            sx, sy = x + math.cos(a) * s, y + math.sin(a) * s
            rr = L * 0.08
            d.ellipse([sx - rr, sy - rr, sx + rr, sy + rr], fill=rng.choice([(250, 250, 245), (230, 60, 40), (40, 30, 30)]))
        hx, hy = x + math.cos(a) * L * 0.38 + math.cos(perp) * L * 0.06, y + math.sin(a) * L * 0.38 + math.sin(perp) * L * 0.06
        d.ellipse([hx - 6, hy - 6, hx + 6, hy + 6], fill=(20, 20, 20))
    return img


def animals_birds(seed):
    rng = random.Random(seed)
    img = vgradient((250, 170, 110), (120, 90, 150))
    d = ImageDraw.Draw(img)
    d.ellipse([W * 0.35, W * 0.45, W * 0.65, W * 0.75], fill=(255, 220, 160))
    for y0 in (W * 0.62, W * 0.7):  # wires
        d.line([(0, y0), (W, y0 + 40)], fill=(40, 30, 50), width=6)
    for _ in range(9):  # perched birds
        x = rng.uniform(60, W - 60)
        y = W * 0.62 + x / W * 40 - 46
        d.ellipse([x - 34, y - 26, x + 34, y + 26], fill=(40, 30, 50))
        d.ellipse([x + 14, y - 50, x + 46, y - 18], fill=(40, 30, 50))
        d.polygon([(x - 30, y), (x - 80, y + 16), (x - 28, y + 18)], fill=(40, 30, 50))
    for _ in range(26):  # flying
        x, y, s = rng.uniform(0, W), rng.uniform(W * 0.05, W * 0.45), rng.uniform(20, 55)
        d.line([(x - s, y - s * 0.4), (x, y), (x + s, y - s * 0.4)], fill=(50, 35, 60), width=max(4, int(s / 6)))
    return img


def animals_ladybugs(seed):
    rng = random.Random(seed)
    img = vgradient((120, 170, 80), (60, 110, 50))
    d = ImageDraw.Draw(img)
    for _ in range(18):  # leaves
        x, y = rng.uniform(0, W), rng.uniform(0, W)
        a = rng.random() * math.pi
        L = rng.uniform(260, 480)
        pts = []
        for t in range(30):
            th = 2 * math.pi * t / 30
            ex, ey = math.cos(th) * L * 0.5, math.sin(th) * L * 0.22
            pts.append((x + ex * math.cos(a) - ey * math.sin(a), y + ex * math.sin(a) + ey * math.cos(a)))
        d.polygon(pts, fill=mix((90, 160, 70), (150, 200, 90), rng.random()))
        d.line([pts[0], pts[15]], fill=(70, 120, 50), width=5)
    for _ in range(12):
        x, y, r = rng.uniform(80, W - 80), rng.uniform(80, W - 80), rng.uniform(40, 70)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(210, 40, 40))
        d.ellipse([x - r * 0.5, y - r * 1.25, x + r * 0.5, y - r * 0.55], fill=(25, 25, 25))
        d.line([(x, y - r), (x, y + r)], fill=(25, 25, 25), width=5)
        for _ in range(5):
            sx, sy = x + rng.uniform(-r * 0.6, r * 0.6), y + rng.uniform(-r * 0.4, r * 0.7)
            d.ellipse([sx - r * 0.14, sy - r * 0.14, sx + r * 0.14, sy + r * 0.14], fill=(25, 25, 25))
    return img


def art_blocks(seed):
    rng = random.Random(seed)
    img = Image.new("RGB", (W, W), (246, 240, 228))
    d = ImageDraw.Draw(img)

    def split(x0, y0, x1, y1, depth):
        if depth > 4 or (x1 - x0) < 260 or (y1 - y0) < 260 or (depth > 1 and rng.random() < 0.25):
            if rng.random() < 0.45:
                d.rectangle([x0, y0, x1, y1], fill=rng.choice([(214, 64, 52), (240, 196, 60), (40, 80, 160), (30, 30, 34), (246, 240, 228)]))
            return
        if (x1 - x0) > (y1 - y0):
            m = rng.uniform(x0 + (x1 - x0) * 0.3, x0 + (x1 - x0) * 0.7)
            split(x0, y0, m, y1, depth + 1); split(m, y0, x1, y1, depth + 1)
        else:
            m = rng.uniform(y0 + (y1 - y0) * 0.3, y0 + (y1 - y0) * 0.7)
            split(x0, y0, x1, m, depth + 1); split(x0, m, x1, y1, depth + 1)
        if (x1 - x0) > (y1 - y0):
            d.line([(m, y0), (m, y1)], fill=(24, 24, 26), width=22)
        else:
            d.line([(x0, m), (x1, m)], fill=(24, 24, 26), width=22)

    split(0, 0, W, W, 0)
    return img


def art_circles(seed):
    rng = random.Random(seed)
    img = vgradient((30, 40, 70), (80, 60, 100))
    d = ImageDraw.Draw(img)
    for _ in range(26):
        x, y, r = rng.uniform(0, W), rng.uniform(0, W), rng.uniform(60, 300)
        cols = [(240, 180, 60), (220, 80, 90), (90, 180, 200), (250, 240, 220), (120, 200, 120)]
        for k in range(rng.randint(2, 5)):
            rr = r * (1 - k * 0.22)
            d.ellipse([x - rr, y - rr, x + rr, y + rr], fill=rng.choice(cols))
    for _ in range(10):
        d.line([(rng.uniform(0, W), rng.uniform(0, W)), (rng.uniform(0, W), rng.uniform(0, W))],
               fill=(250, 240, 220), width=rng.randint(4, 14))
    return img


def art_glass(seed):
    rng = np.random.default_rng(seed)
    n = 70
    pts = rng.uniform(0, W, size=(n, 2))
    cols = np.array([[int(x) for x in c] for c in [
        (196, 50, 60), (240, 170, 40), (40, 110, 170), (60, 150, 110), (150, 70, 160), (240, 220, 180), (230, 110, 60)]])
    pal = cols[rng.integers(0, len(cols), n)]
    small = 600
    yy, xx = np.mgrid[0:small, 0:small] * (W / small)
    d = (xx[..., None] - pts[:, 0]) ** 2 + (yy[..., None] - pts[:, 1]) ** 2
    srt = np.sort(d, axis=2)
    idx = np.argmin(d, axis=2)
    img = pal[idx].astype(np.float64)
    edge = (np.sqrt(srt[..., 1]) - np.sqrt(srt[..., 0])) < 7
    img[edge] = [30, 26, 30]
    shade = 0.85 + 0.15 * np.sin(xx / 90.0) * np.cos(yy / 70.0)
    img *= shade[..., None]
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB").resize((W, W), Image.NEAREST).filter(ImageFilter.SMOOTH)


def landmark_lighthouse(seed):
    rng = random.Random(seed)
    img = vgradient((140, 190, 230), (240, 226, 200))
    d = ImageDraw.Draw(img)
    d.rectangle([0, W * 0.68, W, W], fill=(50, 110, 150))
    for _ in range(80):
        y = rng.uniform(W * 0.7, W)
        x = rng.uniform(0, W)
        d.line([(x, y), (x + rng.uniform(30, 120), y)], fill=(190, 220, 235), width=4)
    d.polygon([(W * 0.35, W), (W * 0.45, W * 0.62), (W * 0.8, W * 0.6), (W, W * 0.72), (W, W)], fill=(110, 96, 80))
    d.polygon([(W * 0.45, W * 0.62), (W * 0.8, W * 0.6), (W, W * 0.72), (W, W * 0.66), (W * 0.78, W * 0.56), (W * 0.47, W * 0.58)], fill=(110, 160, 80))
    bx, top, base = W * 0.64, W * 0.2, W * 0.58
    for i in range(6):  # striped tower
        y0 = top + (base - top) * i / 6
        y1 = top + (base - top) * (i + 1) / 6
        w0 = 60 + (y0 - top) * 0.12
        w1 = 60 + (y1 - top) * 0.12
        d.polygon([(bx - w0, y0), (bx + w0, y0), (bx + w1, y1), (bx - w1, y1)], fill=(220, 60, 50) if i % 2 == 0 else (250, 246, 240))
    d.rectangle([bx - 70, top - 70, bx + 70, top], fill=(60, 60, 70))
    d.rectangle([bx - 50, top - 60, bx + 50, top - 10], fill=(255, 230, 140))
    d.polygon([(bx - 80, top - 70), (bx + 80, top - 70), (bx, top - 150)], fill=(40, 40, 50))
    d.polygon([(bx, top - 35), (0, top - 160), (0, top + 60)], fill=(255, 245, 200))
    return img


def landmark_windmill(seed):
    rng = random.Random(seed)
    img = vgradient((170, 210, 240), (250, 240, 220))
    d = ImageDraw.Draw(img)
    for _ in range(6):  # clouds
        cx, cy = rng.uniform(0, W), rng.uniform(W * 0.05, W * 0.35)
        for k in range(6):
            r = rng.uniform(50, 110)
            d.ellipse([cx + k * 50 - r, cy - r * 0.6, cx + k * 50 + r, cy + r * 0.6], fill=(255, 255, 255))
    colors = [(230, 80, 90), (250, 200, 70), (240, 130, 160), (180, 90, 200), (250, 250, 240)]
    for row in range(14):  # tulip field stripes
        y0 = W * 0.6 + row * row * 2.4
        d.rectangle([0, y0, W, y0 + 18 + row * 4], fill=colors[row % len(colors)])
        d.rectangle([0, y0 + 18 + row * 4, W, y0 + 26 + row * 5], fill=(80, 140, 60))
    cx, cy = W * 0.5, W * 0.38
    d.polygon([(cx - 90, W * 0.62), (cx + 90, W * 0.62), (cx + 55, cy), (cx - 55, cy)], fill=(120, 80, 60))
    d.polygon([(cx - 70, cy), (cx + 70, cy), (cx, cy - 90)], fill=(70, 50, 40))
    d.rectangle([cx - 22, W * 0.55, cx + 22, W * 0.62], fill=(60, 40, 30))
    a0 = rng.random()
    for k in range(4):
        a = a0 + k * math.pi / 2
        ex, ey = cx + math.cos(a) * 330, cy - 30 + math.sin(a) * 330
        px, py = math.cos(a + math.pi / 2) * 40, math.sin(a + math.pi / 2) * 40
        d.polygon([(cx, cy - 30), (ex, ey), (ex + px, ey + py), (cx + px * 0.3, cy - 30 + py * 0.3)], fill=(240, 235, 225))
        d.line([(cx, cy - 30), (ex, ey)], fill=(80, 60, 50), width=8)
    return img


def landmark_bridge(seed):
    rng = random.Random(seed)
    img = vgradient((240, 200, 170), (180, 200, 220))
    d = ImageDraw.Draw(img)
    water = W * 0.66
    d.rectangle([0, water, W, W], fill=(90, 120, 150))
    deck = W * 0.42
    d.rectangle([0, deck, W, deck + 70], fill=(170, 150, 120))
    arches = 4
    span = W / arches
    for k in range(arches):
        x0 = k * span
        d.rectangle([x0, deck + 70, x0 + span, water], fill=(170, 150, 120))
        d.ellipse([x0 + span * 0.12, deck + 130, x0 + span * 0.88, water + (water - deck) * 0.8], fill=(200, 196, 200))
    d.rectangle([0, water, W, W], fill=(90, 120, 150))
    for k in range(arches):  # reflections of arches
        x0 = k * span
        d.arc([x0 + span * 0.12, water - 60, x0 + span * 0.88, water + 260], 0, 180, fill=(140, 125, 110), width=26)
    for x in range(0, W, 24):  # parapet stones
        d.rectangle([x, deck - 30, x + 18, deck], fill=(150, 130, 100))
    for _ in range(90):
        y = rng.uniform(water + 10, W)
        x = rng.uniform(0, W)
        d.line([(x, y), (x + rng.uniform(30, 140), y)], fill=(170, 190, 210), width=4)
    return img


def colors_spectrum(seed):
    yy, xx = np.mgrid[0:W, 0:W] / W
    h = (xx + 0.15 * np.sin(yy * 6 + seed)) % 1.0
    s = 0.55 + 0.35 * yy
    v = 0.98 - 0.15 * yy
    i = np.floor(h * 6).astype(int)
    f = h * 6 - i
    p, q, t = v * (1 - s), v * (1 - s * f), v * (1 - s * (1 - f))
    i = i % 6
    r = np.choose(i, [v, q, p, p, t, v]); g = np.choose(i, [t, v, v, q, p, p]); b = np.choose(i, [p, p, t, v, v, q])
    return Image.fromarray((np.dstack([r, g, b]) * 255).astype(np.uint8), "RGB")


def colors_stripes(seed):
    rng = random.Random(seed)
    img = Image.new("RGB", (W, W))
    d = ImageDraw.Draw(img)
    y = 0
    base = [(240, 110, 90), (250, 190, 90), (120, 190, 160), (70, 130, 180), (160, 110, 180), (250, 230, 200)]
    while y < W * 1.5:
        h = rng.uniform(40, 140)
        c = rng.choice(base)
        d.polygon([(0, y), (W, y - W * 0.4), (W, y - W * 0.4 + h), (0, y + h)], fill=c)
        y += h
    return img


def colors_confetti(seed, density=900, small=False):
    rng = random.Random(seed)
    img = Image.new("RGB", (W, W), (250, 246, 238))
    d = ImageDraw.Draw(img)
    palette = [(235, 80, 90), (250, 180, 50), (70, 170, 140), (60, 120, 200), (170, 90, 190), (250, 120, 160)]
    for _ in range(density):
        x, y = rng.uniform(0, W), rng.uniform(0, W)
        s = rng.uniform(8, 24) if small else rng.uniform(16, 46)
        c = rng.choice(palette)
        shape = rng.random()
        if shape < 0.4:
            d.ellipse([x - s, y - s, x + s, y + s], fill=c)
        elif shape < 0.75:
            a = rng.random() * math.pi
            d.polygon([(x + math.cos(a + k * math.pi / 2) * s, y + math.sin(a + k * math.pi / 2) * s * 0.5) for k in range(4)], fill=c)
        else:
            d.polygon([(x, y - s), (x + s, y + s), (x - s, y + s)], fill=c)
    return img


def challenge_waves(seed):
    yy, xx = np.mgrid[0:W, 0:W] / W
    z = np.sin((xx * 22 + np.sin(yy * 9 + seed) * 2.2) * math.pi) * 0.5 + 0.5
    c1, c2 = np.array([30, 70, 120]), np.array([170, 215, 230])
    img = c1 + (c2 - c1) * z[..., None]
    return Image.fromarray(img.astype(np.uint8), "RGB")


def challenge_fog(seed):
    rng = np.random.default_rng(seed)
    small = rng.random((12, 12))
    img = Image.fromarray((small * 255).astype(np.uint8), "L").resize((W, W), Image.BICUBIC).filter(ImageFilter.GaussianBlur(30))
    a = np.asarray(img) / 255.0
    c1, c2 = np.array([200, 190, 210]), np.array([110, 120, 150])
    rgb = c1 + (c2 - c1) * a[..., None]
    return Image.fromarray(rgb.astype(np.uint8), "RGB")


def challenge_pebbles(seed):
    rng = random.Random(seed)
    img = Image.new("RGB", (W, W), (120, 110, 100))
    d = ImageDraw.Draw(img)
    for _ in range(2600):
        x, y = rng.uniform(0, W), rng.uniform(0, W)
        r = rng.uniform(14, 40)
        g = rng.randint(120, 210)
        c = (g, g - rng.randint(0, 20), g - rng.randint(10, 40))
        d.ellipse([x - r, y - r * 0.75, x + r, y + r * 0.75], fill=c)
    return img


def mystery_balloons(seed):
    rng = random.Random(seed)
    img = vgradient((130, 190, 240), (250, 225, 200))
    d = ImageDraw.Draw(img)
    for _ in range(9):
        x, y, r = rng.uniform(100, W - 100), rng.uniform(100, W * 0.75), rng.uniform(70, 150)
        c = rng.choice([(230, 70, 70), (250, 190, 60), (80, 170, 120), (90, 120, 220), (200, 100, 200)])
        for k in range(6):  # striped envelope
            d.pieslice([x - r, y - r * 1.15, x + r, y + r * 1.15], 180 + k * 30, 180 + (k + 1) * 30,
                       fill=c if k % 2 == 0 else (250, 246, 236))
        d.ellipse([x - r, y - r * 0.4, x + r, y + r * 1.0], fill=c)
        d.line([(x - r * 0.5, y + r * 0.9), (x - r * 0.2, y + r * 1.5)], fill=(80, 60, 40), width=4)
        d.line([(x + r * 0.5, y + r * 0.9), (x + r * 0.2, y + r * 1.5)], fill=(80, 60, 40), width=4)
        d.rectangle([x - r * 0.22, y + r * 1.5, x + r * 0.22, y + r * 1.75], fill=(140, 100, 60))
    return img


def mystery_teapots(seed):
    rng = random.Random(seed)
    img = Image.new("RGB", (W, W), (240, 228, 210))
    d = ImageDraw.Draw(img)
    for y in range(0, W, 300):
        d.rectangle([0, y + 250, W, y + 280], fill=(150, 110, 80))
        for x in range(60, W, 290):
            c = rng.choice([(70, 130, 160), (200, 90, 80), (110, 160, 110), (230, 180, 70)])
            cx, cy = x + 90, y + 170
            d.ellipse([cx - 80, cy - 70, cx + 80, cy + 80], fill=c)
            d.polygon([(cx + 70, cy), (cx + 135, cy - 60), (cx + 120, cy - 70), (cx + 60, cy - 20)], fill=c)
            d.arc([cx - 125, cy - 50, cx - 45, cy + 40], 90, 270, fill=c, width=16)
            d.ellipse([cx - 40, cy - 92, cx + 40, cy - 60], fill=mix(c, (30, 30, 30), 0.3))
            d.ellipse([cx - 12, cy - 112, cx + 12, cy - 88], fill=mix(c, (30, 30, 30), 0.3))
    return img


def mystery_hotair_night(seed):
    rng = random.Random(seed)
    img = vgradient((12, 20, 50), (60, 50, 110))
    d = ImageDraw.Draw(img)
    for _ in range(500):
        x, y, r = rng.uniform(0, W), rng.uniform(0, W * 0.8), rng.uniform(1, 4)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 250, 220))
    d.ellipse([W * 0.15, W * 0.1, W * 0.35, W * 0.3], fill=(250, 240, 200))
    d.ellipse([W * 0.2, W * 0.08, W * 0.4, W * 0.28], fill=(20, 26, 58))
    pts = [(0, W)]
    for x in range(0, W + 50, 50):
        pts.append((x, W * 0.82 - rng.uniform(0, 120)))
    pts.append((W, W))
    d.polygon(pts, fill=(18, 22, 30))
    for _ in range(40):  # window lights
        x, y = rng.uniform(0, W), rng.uniform(W * 0.86, W * 0.98)
        d.rectangle([x, y, x + 14, y + 18], fill=(250, 210, 110))
    return img


def mystery_shells(seed):
    rng = random.Random(seed)
    img = vgradient((236, 214, 170), (214, 186, 140))
    d = ImageDraw.Draw(img)
    for _ in range(26):
        x, y, r = rng.uniform(60, W - 60), rng.uniform(60, W - 60), rng.uniform(50, 120)
        c = rng.choice([(250, 200, 180), (240, 230, 220), (230, 160, 130), (200, 170, 200)])
        a = rng.random() * 360
        d.pieslice([x - r, y - r, x + r, y + r], a, a + 180, fill=c)
        for k in range(7):
            ang = math.radians(a + 180 * k / 6)
            d.line([(x, y), (x + math.cos(ang) * r, y + math.sin(ang) * r)], fill=mix(c, (120, 80, 60), 0.4), width=4)
    return img


def bonus_lanterns(seed):
    rng = random.Random(seed)
    img = vgradient((20, 24, 60), (80, 40, 90))
    d = ImageDraw.Draw(img)
    for _ in range(26 + seed % 7 * 3):
        x, y, s = rng.uniform(0, W), rng.uniform(W * 0.15, W), rng.uniform(90, 210)
        c = rng.choice([(250, 160, 60), (250, 100, 80), (250, 210, 120)])
        d.line([(x, 0), (x, y - s)], fill=(60, 50, 60), width=3)
        d.ellipse([x - s * 0.7, y - s, x + s * 0.7, y + s], fill=c)
        for k in range(1, 4):
            d.arc([x - s * 0.7 * k / 4, y - s, x + s * 0.7 * k / 4, y + s], 270, 90, fill=mix(c, (120, 40, 30), 0.4), width=3)
            d.arc([x - s * 0.7 * k / 4, y - s, x + s * 0.7 * k / 4, y + s], 90, 270, fill=mix(c, (120, 40, 30), 0.4), width=3)
        d.rectangle([x - s * 0.3, y - s - 10, x + s * 0.3, y - s + 6], fill=(60, 40, 40))
    return img.filter(ImageFilter.SMOOTH_MORE)


def bonus_mosaic(seed):
    rng = random.Random(seed)
    img = Image.new("RGB", (W, W), (240, 236, 226))
    d = ImageDraw.Draw(img)
    t = 80
    pals = [[(30, 90, 140), (60, 150, 170), (230, 190, 90), (240, 236, 226), (200, 90, 70)],
            [(200, 160, 110), (240, 220, 180), (120, 150, 140), (90, 110, 130), (230, 200, 150)],
            [(240, 120, 100), (250, 190, 160), (60, 150, 160), (250, 240, 225), (200, 80, 90)]]
    pal = pals[(seed - 1) % len(pals)]
    ox, oy = W * (0.3 + 0.2 * seed), W * (0.7 - 0.15 * seed)
    for gy in range(0, W, t):
        for gx in range(0, W, t):
            cx, cy = gx + t / 2, gy + t / 2
            ring = int(math.hypot(cx - ox, cy - oy) / (t * 1.3))
            c = pal[ring % len(pal)]
            m = 5
            if rng.random() < 0.5:
                d.rectangle([gx + m, gy + m, gx + t - m, gy + t - m], fill=c)
            else:
                d.polygon([(cx, gy + m), (gx + t - m, cy), (cx, gy + t - m), (gx + m, cy)], fill=c)
    return img


STARTER = [
    # id, title, category, function, seed
    ("flowers-meadow", "Wildflower Meadow", "Flowers", flowers_meadow, 11),
    ("flowers-bouquet", "Rose Bouquet", "Flowers", flowers_bouquet, 12),
    ("flowers-sunflowers", "Sunflower Field", "Flowers", flowers_sunflowers, 13),
    ("nature-mountains", "Evening Mountains", "Nature", nature_mountains, 21),
    ("nature-lake", "Still Lake", "Nature", nature_lake, 22),
    ("nature-forest", "Morning Forest", "Nature", nature_forest, 23),
    ("animals-koi", "Koi Pond", "Animals", animals_koi, 31),
    ("animals-birds", "Birds at Sunset", "Animals", animals_birds, 32),
    ("animals-ladybugs", "Ladybug Leaves", "Animals", animals_ladybugs, 33),
    ("art-blocks", "Primary Blocks", "Art", art_blocks, 41),
    ("art-circles", "Night Circles", "Art", art_circles, 42),
    ("art-glass", "Stained Glass", "Art", art_glass, 43),
    ("landmarks-lighthouse", "Harbour Lighthouse", "Landmarks", landmark_lighthouse, 51),
    ("landmarks-windmill", "Tulip Windmill", "Landmarks", landmark_windmill, 52),
    ("landmarks-bridge", "Old Stone Bridge", "Landmarks", landmark_bridge, 53),
    ("colors-spectrum", "Soft Spectrum", "Colors", colors_spectrum, 61),
    ("colors-stripes", "Ribbon Stripes", "Colors", colors_stripes, 62),
    ("colors-confetti", "Party Confetti", "Colors", colors_confetti, 63),
    ("challenge-waves", "Endless Waves", "Challenging Images", challenge_waves, 71),
    ("challenge-fog", "Lavender Fog", "Challenging Images", challenge_fog, 72),
    ("challenge-pebbles", "River Pebbles", "Challenging Images", challenge_pebbles, 73),
]

MYSTERY = [
    ("mystery-1", "Mystery Picture 1", "Colors", mystery_balloons, 81),
    ("mystery-2", "Mystery Picture 2", "Art", mystery_teapots, 82),
    ("mystery-3", "Mystery Picture 3", "Landmarks", mystery_hotair_night, 83),
    ("mystery-4", "Mystery Picture 4", "Nature", mystery_shells, 84),
]

BONUS = [
    ("lantern-glow", "Lantern Glow", 60, [
        ("bonus-lanterns-1", "Lantern Festival", "Art", bonus_lanterns, 91),
        ("bonus-lanterns-2", "Paper Lanterns", "Art", bonus_lanterns, 92),
        ("bonus-lanterns-3", "Lantern Night", "Art", bonus_lanterns, 93),
    ]),
    ("seaside-mosaics", "Seaside Mosaics", 120, [
        ("bonus-mosaic-1", "Harbour Tiles", "Colors", bonus_mosaic, 1),
        ("bonus-mosaic-2", "Sandy Tiles", "Colors", bonus_mosaic, 2),
        ("bonus-mosaic-3", "Coral Tiles", "Colors", bonus_mosaic, 3),
        ("bonus-confetti-fine", "Tiny Confetti", "Challenging Images",
         lambda s: colors_confetti(s, density=3200, small=True), 4),
    ]),
]

LICENSE = {
    "author": "GentleFit Jigsaw project (procedurally generated)",
    "license": "CC0-1.0",
    "licenseUrl": "https://creativecommons.org/publicdomain/zero/1.0/",
    "source": "tools/generate_assets.py",
}


def build_images():
    os.makedirs(OUT_IMG, exist_ok=True)
    manifest = {"version": 1, "puzzles": [], "collections": []}

    def add(pid, title, cat, fn, seed, kind, collection=None):
        finish(fn(seed), pid, seed)
        entry = {"id": pid, "title": title, "category": cat, "asset": f"puzzles/{pid}.jpg",
                 "kind": kind, **LICENSE, "sourceDetail": f"{fn.__name__ if hasattr(fn, '__name__') else 'confetti'}(seed={seed})"}
        if collection:
            entry["collectionId"] = collection
        manifest["puzzles"].append(entry)
        print("wrote", pid)

    for pid, title, cat, fn, seed in STARTER:
        add(pid, title, cat, fn, seed, "starter")
    for pid, title, cat, fn, seed in MYSTERY:
        add(pid, title, cat, fn, seed, "mystery")
    for cid, ctitle, cost, items in BONUS:
        manifest["collections"].append({"id": cid, "title": ctitle, "cost": cost,
                                        "puzzleIds": [i[0] for i in items]})
        for pid, title, cat, fn, seed in items:
            add(pid, title, cat, fn, seed, "bonus", collection=cid)
    with open(os.path.join(OUT_IMG, "manifest.json"), "w") as f:
        json.dump(manifest, f, indent=2)


# ----------------------------------------------------------------- sounds
def write_wav(path, samples, rate=22050):
    with wave.open(path, "w") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, s)) * 26000)) for s in samples))


def build_sounds():
    out = os.path.join(ASSETS, "sounds")
    os.makedirs(out, exist_ok=True)
    rate = 22050
    # soft wooden "tock" for a snapped piece
    n = int(rate * 0.09)
    snap = [math.sin(2 * math.pi * 520 * i / rate) * math.exp(-i / (rate * 0.018)) * 0.8 +
            math.sin(2 * math.pi * 1040 * i / rate) * math.exp(-i / (rate * 0.008)) * 0.25 for i in range(n)]
    write_wav(os.path.join(out, "snap.wav"), snap, rate)
    # gentle three-note chime on completion
    notes = [523.25, 659.25, 783.99]
    n = int(rate * 1.4)
    chime = []
    for i in range(n):
        t = i / rate
        s = 0.0
        for k, f in enumerate(notes):
            t0 = k * 0.18
            if t >= t0:
                s += math.sin(2 * math.pi * f * (t - t0)) * math.exp(-(t - t0) / 0.5) * 0.3
        chime.append(s)
    write_wav(os.path.join(out, "complete.wav"), chime, rate)


# ----------------------------------------------------------------- sample remote catalog
CATS = [("flowers", "Flowers", "bloom"), ("nature", "Nature", "hills"), ("animals", "Animals", "fishes"),
        ("art", "Art", "mosaic"), ("landmarks", "Landmarks", "arches"), ("colors", "Colors", "spectrum"),
        ("challenging", "Challenging Images", "confetti")]
PER_CATEGORY = 36
PAGE_SIZE = 12
ADJ = ["Quiet", "Golden", "Gentle", "Bright", "Misty", "Sunny", "Soft", "Velvet", "Cosy", "Calm", "Amber", "Silver"]
NOUN = {"bloom": "Blossoms", "hills": "Hills", "fishes": "Fish", "mosaic": "Mosaic", "arches": "Arches",
        "spectrum": "Spectrum", "confetti": "Confetti"}


def build_sample_catalog():
    import datetime
    base = os.path.join(ASSETS, "sample-catalog")
    os.makedirs(os.path.join(base, "pages"), exist_ok=True)
    rng = random.Random(2026)
    index = {
        "format": "gentlefit-catalog/1",
        "catalogVersion": "sample-2026-11-27",
        "generatedAt": "2026-11-27T00:00:00Z",
        "totalCount": PER_CATEGORY * len(CATS),
        "pageSize": PAGE_SIZE,
        "categories": [],
        "daily": "daily.json",
        "note": "Sample catalog bundled with the app. Images use gen:// URLs that the app draws on-device.",
    }
    all_ids = []
    by_id = {}
    for slug, name, style in CATS:
        pages = PER_CATEGORY // PAGE_SIZE
        index["categories"].append({"id": slug, "name": name, "count": PER_CATEGORY, "pageCount": pages,
                                    "pagePath": f"pages/{slug}-{{page}}.json"})
        n = 0
        for p in range(1, pages + 1):
            items = []
            for _ in range(PAGE_SIZE):
                n += 1
                seed = rng.randint(1, 10_000_000)
                pid = f"sample-{slug}-{n:03d}"
                all_ids.append(pid)
                items.append(item := {
                    "id": pid,
                    "title": f"{rng.choice(ADJ)} {NOUN[style]} {n}",
                    "category": name,
                    "imageUrl": f"gen://{style}/{seed}",
                    "thumbnailUrl": f"gen://{style}/{seed}",
                    "width": 1200, "height": 1200,
                    "author": "GentleFit Jigsaw sample generator",
                    "license": "CC0-1.0",
                    "licenseUrl": "https://creativecommons.org/publicdomain/zero/1.0/",
                    "sourceUrl": "https://github.com/robertlangat/Gentlefitjigsaw/blob/main/docs/CATALOG_FORMAT.md",
                    "mysteryEligible": n % 9 == 0,
                })
                by_id[pid] = item
            with open(os.path.join(base, "pages", f"{slug}-{p}.json"), "w") as f:
                json.dump({"category": slug, "page": p, "pageCount": pages, "items": items}, f, indent=1)
    daily = {"days": {}, "items": []}
    start = datetime.date(2026, 11, 1)
    for i in range(92):  # Nov 2026 - Jan 2027
        daily["days"][(start + datetime.timedelta(days=i)).isoformat()] = all_ids[(i * 37) % len(all_ids)]
    daily["items"] = [by_id[i] for i in sorted(set(daily["days"].values()))]
    with open(os.path.join(base, "daily.json"), "w") as f:
        json.dump(daily, f, indent=1)
    with open(os.path.join(base, "index.json"), "w") as f:
        json.dump(index, f, indent=2)


if __name__ == "__main__":
    build_images()
    build_sounds()
    build_sample_catalog()
