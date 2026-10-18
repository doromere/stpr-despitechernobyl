#!/usr/bin/env python3
"""Рисует текстуры эффектов лучевой болезни: «мушки» (floater_0..4) и виньетку (vignette).
Все картинки мягкие, нарисованы с запасом разрешения и уменьшены, чтобы не было видно пикселей.
Свои картинки кладите в assets/despitechernobyl/textures/gui/radiation_fx/ под теми же именами: игра возьмёт их.
Запуск из корня репозитория: python tools/gen_radiation_effects.py   (нужны numpy и Pillow)
Внимание: повторный запуск перезапишет файлы с теми же именами.
"""
import os

import numpy as np
from PIL import Image, ImageFilter

DST = "src/main/resources/assets/despitechernobyl/textures/gui/radiation_fx/"
BIG = 512      # рисуем в два раза крупнее
OUT = 256
INK = (26, 24, 28)  # тёмный, чуть холодный: пятна на светлом небе и в тени читаются одинаково
rng = np.random.RandomState(11)

Y, X = np.mgrid[0:BIG, 0:BIG].astype(np.float32)
X = X / BIG * 2 - 1   # -1..1
Y = Y / BIG * 2 - 1


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def ellipse(cx, cy, rx, ry, angle=0.0):
    """Расстояние до центра эллипса, 1.0 на его границе."""
    a = np.deg2rad(angle)
    dx, dy = X - cx, Y - cy
    u = dx * np.cos(a) + dy * np.sin(a)
    v = -dx * np.sin(a) + dy * np.cos(a)
    return np.sqrt((u / rx) ** 2 + (v / ry) ** 2)


def body(d, rim=0.55, fill=0.22, width=0.30):
    """Прозрачное «стекло»: тёмный мягкий ободок и слабая заливка внутри (как настоящая мушка)."""
    inside = 1 - smooth(0.88, 1.0, d)
    ring = np.exp(-((d - 0.82) / width) ** 2) * inside
    return np.clip(fill * inside + rim * ring, 0, 1)


def finish(alpha, blur=2.0):
    img = Image.fromarray((np.clip(alpha, 0, 1) * 255).astype(np.uint8), "L")
    img = img.filter(ImageFilter.GaussianBlur(blur)).resize((OUT, OUT), Image.LANCZOS)
    a = np.asarray(img)
    rgba = np.zeros((OUT, OUT, 4), np.uint8)
    rgba[..., 0], rgba[..., 1], rgba[..., 2] = INK
    rgba[..., 3] = a
    return Image.fromarray(rgba, "RGBA")


def floater_blob():
    a = np.zeros_like(X)
    for cx, cy, rx, ry, ang in ((-0.05, 0.0, 0.46, 0.30, 25), (0.22, 0.12, 0.30, 0.20, -40), (-0.25, -0.12, 0.26, 0.2, 60)):
        a = np.maximum(a, body(ellipse(cx, cy, rx, ry, ang)))
    return finish(a, 4.5)


def floater_beads():
    a = np.zeros_like(X)
    pts = [(-0.70, 0.35, 0.20), (-0.38, 0.16, 0.17), (-0.05, 0.02, 0.15), (0.24, -0.08, 0.12), (0.50, -0.24, 0.10), (0.70, -0.4, 0.07)]
    for cx, cy, r in pts:
        a = np.maximum(a, body(ellipse(cx, cy, r, r), rim=0.6, fill=0.16))
    return finish(a, 3.2)


def floater_strand():
    a = np.zeros_like(X)
    t = np.linspace(-0.85, 0.85, 400)
    for tt in t:
        cx = tt
        cy = 0.28 * np.sin(tt * 3.2) + 0.1 * np.sin(tt * 9 + 1)
        w = 0.035 + 0.02 * np.sin(tt * 6 + 2) ** 2 + 0.02 * (1 - abs(tt) / 0.85)
        a = np.maximum(a, 0.55 * (1 - smooth(0.6, 1.0, ellipse(cx, cy, w, w))))
    for cx, cy, r in ((-0.35, 0.05, 0.09), (0.40, 0.2, 0.07)):
        a = np.maximum(a, body(ellipse(cx, cy, r, r), rim=0.6, fill=0.2))
    return finish(a, 3.4)


def floater_rings():
    a = np.zeros_like(X)
    for cx, cy, r in ((-0.15, 0.05, 0.42), (0.28, -0.10, 0.28), (0.05, 0.30, 0.2)):
        a = np.maximum(a, body(ellipse(cx, cy, r, r * 0.9, 15), rim=0.7, fill=0.08, width=0.18))
    return finish(a, 3.6)


def floater_cloud():
    noise = rng.rand(64, 64).astype(np.float32)
    big = np.asarray(Image.fromarray((noise * 255).astype(np.uint8)).resize((BIG, BIG), Image.BICUBIC).filter(ImageFilter.GaussianBlur(40))) / 255.0
    big = (big - big.min()) / (big.max() - big.min() + 1e-6)
    a = (1 - smooth(0.55, 1.0, np.sqrt(X * X + Y * Y))) * smooth(0.35, 0.8, big) * 0.8
    return finish(a, 6.0)


def vignette():
    w, h = 512, 288
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    nx = (xx / (w - 1) * 2 - 1)
    ny = (yy / (h - 1) * 2 - 1)
    d = np.sqrt(nx * nx * 0.85 + ny * ny * 1.15) / 1.0
    a = smooth(0.45, 1.25, d) ** 1.4
    a = a + (rng.rand(h, w).astype(np.float32) - 0.5) * (1.5 / 255)  # лёгкий шум против полос на плавных градиентах
    rgba = np.zeros((h, w, 4), np.uint8)
    rgba[..., 3] = (np.clip(a, 0, 1) * 255).astype(np.uint8)
    return Image.fromarray(rgba, "RGBA")


def main():
    os.makedirs(DST, exist_ok=True)
    for i, make in enumerate((floater_blob, floater_beads, floater_strand, floater_rings, floater_cloud)):
        make().save(DST + "floater_%d.png" % i, optimize=True)
    vignette().save(DST + "vignette.png", optimize=True)
    print("OK:", len(os.listdir(DST)), "файлов в", DST)


if __name__ == "__main__":
    main()
