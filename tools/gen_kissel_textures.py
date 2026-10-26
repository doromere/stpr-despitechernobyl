"""Текстуры аномалии «Кисель» (нужны Pillow и numpy). Запуск из корня репозитория: python tools/gen_kissel_textures.py

1. Значки-маркеры блоков (32×32): рваная плёнка с тёмными проплешинами, как в игре (жёлтая по референсу автора и бирюзовая), оранжевый
   ободок как у остальных маркеров (anomaly_kissel.png, anomaly_kissel_cyan.png).
2. Атлас дымки textures/fx/kissel_mist.png (256×256, 2×2 кадра по 128): мягкие рваные клубы пара. Цвет в картинке белый с предумноженной
   прозрачностью (rgb = альфа), оттенок и непрозрачность клиент задаёт цветом вершин (KisselRenderer).
Сам вид плёнки в игре рисует шейдер (KisselShader), текстур у неё нет.
"""
import os
import numpy as np
from PIL import Image, ImageFilter

ROOT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures")
RIM = np.array([232, 148, 40], dtype=float)


def value_noise(size, cells, rng):
    """Гладкий шум 0..1: случайная сетка cells×cells, растянутая до size×size бикубикой."""
    g = rng.rand(cells + 3, cells + 3)
    im = Image.fromarray((g * 255).astype(np.uint8)).resize(((cells + 3) * 8, (cells + 3) * 8), Image.BICUBIC)
    a = np.asarray(im).astype(float) / 255.0
    off = 8
    a = a[off:off + cells * 8, off:off + cells * 8]
    return np.asarray(Image.fromarray((a * 255).astype(np.uint8)).resize((size, size), Image.BICUBIC)).astype(float) / 255.0


def fbm(size, rng, base=4, octaves=5):
    total = np.zeros((size, size))
    amp = 0.5
    norm = 0.0
    for o in range(octaves):
        total += amp * value_noise(size, base * 2 ** o, rng)
        norm += amp
        amp *= 0.5
    return total / norm


def smooth(x, a, b):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def make_marker(name, bright, mid, dark, seed):
    size = 32
    rng = np.random.RandomState(seed)
    ys, xs = np.mgrid[0:size, 0:size].astype(float)
    c = (size - 1) / 2.0
    d = np.hypot(xs - c, ys - c) / (size / 2.0 - 0.5)
    f = fbm(size, rng, base=3, octaves=4) + 0.10 - 0.22 * smooth(d, 0.3, 1.0)
    th = smooth(f, 0.40, 0.58)
    bright, mid, dark = (np.array(v, dtype=float) for v in (bright, mid, dark))
    col = dark[None, None, :] * (1 - smooth(th, 0.05, 0.55))[..., None] + mid[None, None, :] * smooth(th, 0.05, 0.55)[..., None]
    col = col * (1 - smooth(th, 0.55, 1.0))[..., None] + bright[None, None, :] * smooth(th, 0.55, 1.0)[..., None]
    out = np.zeros((size, size, 4))
    base = np.array([40, 34, 24], dtype=float)  # грязь под плёнкой
    alpha = 0.3 + 0.64 * smooth(th, 0.0, 0.75)
    out[..., :3] = base * (1 - alpha[..., None]) + col * 255.0 * alpha[..., None]
    inside = d <= 1.0
    rim = np.clip((d - 0.84) / 0.16, 0, 1)
    for k in range(3):
        out[..., k] = out[..., k] * (1 - rim) + RIM[k] * rim
    out[..., 3] = np.where(inside, 255, 0)
    out = np.clip(out, 0, 255).astype(np.uint8)
    Image.fromarray(out, "RGBA").save(os.path.join(ROOT, "blocks", name))


def make_mist(path):
    size = 128
    sheet = np.zeros((size * 2, size * 2, 4), dtype=np.uint8)
    ys, xs = np.mgrid[0:size, 0:size].astype(float)
    c = (size - 1) / 2.0
    for frame in range(4):
        rng = np.random.RandomState(500 + frame)
        d = np.hypot(xs - c, ys - c) / (size / 2.0)
        window = 1.0 - smooth(d, 0.35, 1.0)  # к краю кадра прозрачность ноль
        # рваные пряди: шум вытянут по вертикали (пар поднимается), два слоя с разной частотой
        big = fbm(size, rng, base=3, octaves=5)
        big = np.asarray(Image.fromarray((big * 255).astype(np.uint8)).crop((0, size // 4, size, size * 3 // 4)).resize((size, size), Image.BICUBIC)).astype(float) / 255.0
        fine = fbm(size, rng, base=6, octaves=4)
        n = 0.65 * big + 0.35 * fine
        lo, hi = np.percentile(n, 5), np.percentile(n, 95)
        nn = np.clip((n - lo) / (hi - lo), 0, 1)  # шум растянут на весь диапазон: без этого клуб получается сплошным шаром
        wisp = smooth(nn + 0.60 * window - 0.82, 0.0, 0.75)
        a = np.clip(wisp * window ** 0.7, 0, 1) ** 1.15 * 0.9
        a = np.asarray(Image.fromarray((a * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(2.2))).astype(float) / 255.0
        a = np.where(d < 1.0, a * (1.0 - smooth(d, 0.8, 1.0)), 0)
        v = (a * 255).astype(np.uint8)
        tile = np.stack([v, v, v, v], axis=-1)  # предумноженная прозрачность: rgb = альфа
        r, cc = divmod(frame, 2)
        sheet[r * size:(r + 1) * size, cc * size:(cc + 1) * size] = tile
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(sheet, "RGBA").save(path)


make_marker("anomaly_kissel.png", (0.655, 0.615, 0.027), (0.41, 0.35, 0.027), (0.23, 0.18, 0.016), 3)
make_marker("anomaly_kissel_cyan.png", (0.03, 0.60, 0.58), (0.03, 0.37, 0.38), (0.015, 0.18, 0.19), 11)
make_mist(os.path.join(ROOT, "fx", "kissel_mist.png"))
print("ok")
