"""Значки-маркеры аномалии «Кисель» (32×32): тёмная лужа с светящимися жилками и пузырьками, оранжевый ободок как у остальных маркеров.
Запуск из корня репозитория: python tools/gen_kissel_textures.py (нужны Pillow и numpy). Сам вид в игре рисует шейдер (KisselRenderer)."""
import math
import os
import numpy as np
from PIL import Image

OUT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures", "blocks")
SIZE = 32
RIM = (232, 148, 40)


def veins(x, y, seed):
    rng = np.random.RandomState(seed)
    f = np.zeros_like(x)
    for k in range(4):
        fx, fy = rng.uniform(0.15, 0.45, 2)
        px, py = rng.uniform(0, 6.28, 2)
        f += np.sin(x * fx * 2 + np.sin(y * fy + px) * 2.2 + py) * np.cos(y * fy * 2 + np.sin(x * fx + py) * 2.0 + px)
    f = 1.0 - np.abs(f) / 2.0
    return np.clip((f - 0.55) / 0.4, 0, 1) ** 1.5


def make(name, glow, base, seed):
    ys, xs = np.mgrid[0:SIZE, 0:SIZE].astype(float)
    cx = cy = (SIZE - 1) / 2.0
    d = np.hypot(xs - cx, ys - cy) / (SIZE / 2.0 - 0.5)
    v = veins(xs, ys, seed)
    img = np.zeros((SIZE, SIZE, 4))
    fill = np.clip(0.30 + 0.25 * (1 - d), 0, 1)
    for c in range(3):
        img[..., c] = base[c] * fill + glow[c] * (0.25 * (1 - d) + 0.85 * v) * 1.0
    # пузырьки: светлое кольцо с бликом
    rng = np.random.RandomState(seed + 7)
    for _ in range(3):
        bx, by = rng.uniform(8, 24, 2)
        br = rng.uniform(1.8, 3.2)
        r = np.hypot(xs - bx, ys - by)
        ring = np.exp(-((r - br) * 1.6) ** 2)
        hi = np.exp(-(np.hypot(xs - bx + br * 0.4, ys - by + br * 0.4) * 1.5) ** 2)
        for c in range(3):
            img[..., c] += 0.55 * glow[c] * ring + 0.7 * hi
    img = np.clip(img, 0, 1) * 255
    inside = d <= 1.0
    rim = (d > 0.84) & inside
    out = np.zeros((SIZE, SIZE, 4), dtype=np.uint8)
    out[..., :3] = img[..., :3].astype(np.uint8)
    out[..., 3] = np.where(inside, 255, 0)
    t = np.clip((d - 0.84) / 0.16, 0, 1)
    for c in range(3):
        out[..., c] = np.where(rim, (out[..., c] * (1 - t) + RIM[c] * t).astype(np.uint8), out[..., c])
    Image.fromarray(out, "RGBA").save(os.path.join(OUT, name))


make("anomaly_kissel.png", (0.45, 1.0, 0.12), (0.05, 0.28, 0.02), 3)
make("anomaly_kissel_cyan.png", (0.12, 0.95, 1.0), (0.02, 0.22, 0.28), 11)
print("ok")
