"""Значок-маркер аномалии «Плазма» (32×32): тёмный стеклянный шар с лиловыми нитями из центра. Запуск из корня репозитория:
python tools/gen_plasma_textures.py  (нужны Pillow и numpy). Сам вид в игре рисует PlasmaGlobe, текстур у него нет."""
import os
import numpy as np
from PIL import Image

ROOT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures", "blocks")
RIM = np.array([232, 148, 40], dtype=float)  # оранжевый ободок, как у остальных маркеров аномалий


def make_marker(name):
    size = 32
    rng = np.random.RandomState(21)
    ys, xs = np.mgrid[0:size, 0:size].astype(float)
    c = (size - 1) / 2.0
    d = np.hypot(xs - c, ys - c) / (size / 2.0 - 0.5)
    out = np.zeros((size, size, 4))
    # шар: тёмный фиолетовый градиент, светлее к краю (стекло)
    glass = np.stack([18 + 26 * d ** 3, 10 + 14 * d ** 3, 34 + 52 * d ** 3], axis=-1)
    out[..., :3] = glass
    # нити из центра
    angles = rng.rand(9) * np.pi * 2
    glow = np.zeros((size, size))
    for a in angles:
        wob = rng.rand() * 6
        for s in np.linspace(0.0, 0.86, 90):
            ang = a + 0.35 * np.sin(s * 9 + wob)
            x = c + np.cos(ang) * s * (size / 2.0 - 1)
            y = c + np.sin(ang) * s * (size / 2.0 - 1)
            xi, yi = int(round(x)), int(round(y))
            if 0 <= xi < size and 0 <= yi < size:
                glow[yi, xi] = max(glow[yi, xi], 1.0 - 0.55 * s)
    core = np.clip(1.0 - d / 0.22, 0, 1)
    glow = np.maximum(glow, core)
    tint = np.array([200, 130, 255], dtype=float)
    white = np.array([255, 240, 255], dtype=float)
    for k in range(3):
        out[..., k] = out[..., k] * (1 - glow) + (tint[k] * (1 - core) + white[k] * core) * glow
    out[..., 3] = np.where(d <= 1.0, 255, 0)
    rim = np.clip((d - 0.84) / 0.16, 0, 1)
    for k in range(3):
        out[..., k] = out[..., k] * (1 - rim) + RIM[k] * rim
    Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(ROOT, name))


make_marker("anomaly_plasma.png")
print("ok")
