"""Текстуры аномалии «Жгучий пух» (нужны Pillow и numpy). Запуск из корня репозитория: python tools/gen_fuzz_textures.py [--preview файл.png]

1. Атлас прядей textures/fx/fuzz_strands.png (512×512): четыре колонки по 128 пикселей, в каждой своя прядь высотой 512 (сверху её закрепление у потолка,
   снизу свободный конец). Прядь это пучок тонких извилистых волокон (лианы, мох, пух) на мягкой пушистой основе; ширина и боковая «волна» у каждой своя.
   Цвет белый с предумноженной прозрачностью (rgb = альфа): оттенок и непрозрачность клиент задаёт цветом вершин (FuzzRenderer).
2. Хлопок textures/fx/fuzz_flake.png (64×64): пушинка с торчащими волосками, тоже белая с предумноженной прозрачностью.
3. Значок-маркер блока textures/blocks/anomaly_fuzz.png (32×32): несколько прядей на тёмном фоне, оранжевый ободок как у остальных маркеров.
Сам вид столба в игре собирает FuzzRenderer из десятков таких прядей.
"""
import os
import sys
import numpy as np
from PIL import Image, ImageFilter

ROOT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures")
RIM = np.array([232, 148, 40], dtype=float)
W, H = 128, 512


def smooth(x, a, b):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def noise1d(rng, n, cells):
    """Гладкий шум 0..1 длиной n: случайные значения в узлах, между ними косинусная интерполяция."""
    g = rng.rand(cells + 2)
    x = np.linspace(0, cells, n, endpoint=False)
    i = x.astype(int)
    f = x - i
    f = (1 - np.cos(f * np.pi)) / 2
    return g[i] * (1 - f) + g[i + 1] * f


def noise2d(rng, h, w, cells_y, cells_x):
    g = rng.rand(cells_y + 3, cells_x + 3)
    im = Image.fromarray((g * 255).astype(np.uint8)).resize(((cells_x + 3) * 16, (cells_y + 3) * 16), Image.BICUBIC)
    a = np.asarray(im).astype(float) / 255.0
    a = a[16:16 + cells_y * 16, 16:16 + cells_x * 16]
    return np.asarray(Image.fromarray((a * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)).astype(float) / 255.0


def make_strand(seed):
    rng = np.random.RandomState(seed)
    ys = np.linspace(0, 1, H)
    xs = np.linspace(-1, 1, W)
    X, Y = np.meshgrid(xs, ys)
    # силуэт: ширина гуляет по длине, к концу сужается; ось пряди извивается
    half = (0.42 + 0.22 * noise1d(rng, H, 7)) * (1.0 - 0.35 * ys)  # не шире 0.64 от половины кадра: края пряди не упираются в границу текстуры
    center = 0.12 * (noise1d(rng, H, 3) - 0.5) + 0.06 * (noise1d(rng, H, 9) - 0.5)
    d = np.abs(X - center[:, None]) / half[:, None]
    body = 1.0 - smooth(d, 0.25, 1.05)
    # пушистая основа: мягкий шум, вытянутый вдоль пряди
    fuzz = noise2d(rng, H, W, 8, 5) * 0.6 + noise2d(rng, H, W, 24, 14) * 0.4
    base = body * (0.30 + 0.55 * smooth(fuzz, 0.25, 0.75))
    # волокна: тонкие извилистые линии разной длины
    fib = np.zeros((H, W))
    for fi in range(70):
        x0 = rng.uniform(-0.75, 0.75)
        # большинство волокон растёт от самого верха (закрепление у потолка), остальные короткие и начинаются где угодно
        y0 = rng.uniform(0.0, 0.06) if fi < 48 else rng.uniform(0.0, 0.8)
        ln = rng.uniform(0.55, 1.0) if fi < 48 else rng.uniform(0.25, 0.7) * (1.0 - y0 + 0.2)
        n0 = int(y0 * H)
        n1 = min(H, int((y0 + ln) * H))
        if n1 - n0 < 8:
            continue
        t = np.arange(n0, n1)
        s = (t - n0) / float(n1 - n0)
        path = x0 * (1.0 - 0.25 * ys[t]) + rng.uniform(0.02, 0.07) * np.sin(rng.uniform(4, 14) * ys[t] * 6.28 + rng.uniform(0, 6.28))
        env = smooth(s, 0.0, 0.12) * (1.0 - smooth(s, 0.70, 1.0)) * rng.uniform(0.35, 1.0)
        sig = rng.uniform(0.010, 0.026)
        fib[n0:n1] += np.exp(-((X[n0:n1] - path[:, None]) / sig) ** 2) * env[:, None]
    fib *= body ** 0.6
    a = np.clip(base + 0.70 * fib, 0, 1)
    # мелкая зернистость и мягкий низ
    a *= 0.85 + 0.15 * noise2d(rng, H, W, 64, 32)
    a *= 1.0 - smooth(ys, 0.86, 1.0)[:, None]
    a = np.clip(a * 1.15, 0, 0.97)
    return a


def make_atlas(path):
    sheet = np.zeros((H, W * 4, 4), dtype=np.uint8)
    for k in range(4):
        a = make_strand(910 + 17 * k)
        v = (a * 255).astype(np.uint8)
        sheet[:, k * W:(k + 1) * W] = np.stack([v, v, v, v], axis=-1)  # предумноженная прозрачность: rgb = альфа
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(sheet, "RGBA").save(path)
    return sheet


def make_flake(path):
    n = 64
    rng = np.random.RandomState(77)
    ys, xs = np.mgrid[0:n, 0:n].astype(float)
    c = (n - 1) / 2.0
    dx = (xs - c) / (n / 2.0)
    dy = (ys - c) / (n / 2.0)
    r = np.hypot(dx, dy)
    ang = np.arctan2(dy, dx)
    a = 0.55 * np.exp(-(r / 0.22) ** 2) + 0.20 * np.exp(-(r / 0.45) ** 2)
    for _ in range(12):  # короткие мягкие волоски
        th = rng.uniform(0, 6.28)
        ln = rng.uniform(0.35, 0.6)
        da = np.abs(((ang - th + np.pi) % (2 * np.pi)) - np.pi)
        a += 0.28 * np.exp(-(da / 0.09) ** 2) * (1.0 - smooth(r, ln * 0.4, ln)) * smooth(r, 0.0, 0.1)
    a = np.clip(a, 0, 1) * (1.0 - smooth(r, 0.85, 1.0))
    v = (np.clip(a, 0, 1) * 255).astype(np.uint8)
    Image.fromarray(np.stack([v, v, v, v], axis=-1), "RGBA").save(path)


def make_marker(path, sheet):
    size = 32
    base = np.zeros((size, size, 4))
    rng = np.random.RandomState(5)
    base[..., :3] = np.array([42, 36, 28], dtype=float)
    for k, ox in enumerate((6, 13, 20)):
        v = sheet[:, (k % 4) * W:((k % 4) + 1) * W, 3].astype(float) / 255.0
        small = np.asarray(Image.fromarray((v * 255).astype(np.uint8)).resize((14, size), Image.BICUBIC)).astype(float) / 255.0
        for yy in range(size):
            for xx in range(14):
                px = ox - 4 + xx
                if 0 <= px < size:
                    a = small[yy, xx] * 0.9
                    base[yy, px, :3] = base[yy, px, :3] * (1 - a) + np.array([205, 205, 198]) * a
    ys, xs = np.mgrid[0:size, 0:size].astype(float)
    c = (size - 1) / 2.0
    d = np.hypot(xs - c, ys - c) / (size / 2.0 - 0.5)
    rim = np.clip((d - 0.84) / 0.16, 0, 1)
    for k in range(3):
        base[..., k] = base[..., k] * (1 - rim) + RIM[k] * rim
    base[..., 3] = np.where(d <= 1.0, 255, 0)
    Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGBA").save(path)


def preview(path, sheet, flake_path):
    """Кадры для глаз: прядь на светлом небе и на тёмном фоне, хлопок."""
    tiles = []
    for bg in ((150, 180, 225), (22, 24, 22)):
        row = Image.new("RGB", (W * 4 + 80, H), bg)
        for k in range(4):
            a = sheet[:, k * W:(k + 1) * W, 3].astype(float) / 255.0
            col = np.array([0.90, 0.90, 0.86])
            img = np.full((H, W, 3), bg, dtype=float)
            img = img * (1 - a[..., None]) + a[..., None] * col * 255.0
            row.paste(Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)), (k * W, 0))
        fl = np.asarray(Image.open(flake_path).convert("RGBA")).astype(float)[..., 3] / 255.0
        fimg = np.full((64, 64, 3), bg, dtype=float)
        fimg = fimg * (1 - fl[..., None]) + fl[..., None] * np.array([0.9, 0.9, 0.86]) * 255.0
        row.paste(Image.fromarray(np.clip(fimg, 0, 255).astype(np.uint8)).resize((64, 64)), (W * 4 + 8, 8))
        tiles.append(row)
    out = Image.new("RGB", (tiles[0].width * 2, H))
    out.paste(tiles[0], (0, 0))
    out.paste(tiles[1], (tiles[0].width, 0))
    out.save(path)


if __name__ == "__main__":
    sheet_ = make_atlas(os.path.join(ROOT, "fx", "fuzz_strands.png"))
    flake_path_ = os.path.join(ROOT, "fx", "fuzz_flake.png")
    make_flake(flake_path_)
    make_marker(os.path.join(ROOT, "blocks", "anomaly_fuzz.png"), sheet_)
    if "--preview" in sys.argv:
        preview(sys.argv[sys.argv.index("--preview") + 1], sheet_, flake_path_)
    print("ok")
