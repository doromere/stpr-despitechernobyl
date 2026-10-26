#!/usr/bin/env python3
"""
Рисует текстуры для аномалии «Карусель»: textures/fx/whirl_flash.png (вспышка, 128x128) и whirl_glow.png (мягкая серая точка, 64x64).

Что на картинке (серая по просьбе автора): мягкий светящийся шар без резкого края, закрученные рукава от центра, тонкое светлое кольцо у\nграницы и яркая сердцевина. Игра плавно показывает шар при броске и плавно гасит. Цвет хранится «предумноженным» на прозрачность
(яркие места светятся добавлением, но закрывают фон), как у текстур пламени Жарки.

Запуск (нужны Pillow и numpy: pip install pillow numpy), из корня репозитория:
    python tools/gen_whirl_textures.py
Ключи: --out папка (куда писать вместо ресурсов игры), --preview файл.png (картинка на небе и на тёмном фоне).
Свою рисовку можно положить поверх файла (то же имя, квадрат любого размера): игра подхватит после перезапуска.
"""
import argparse
import os

import numpy as np
from PIL import Image

SIZE = 128
OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'despitechernobyl', 'textures', 'fx')


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def ring_noise(theta, seed, freq):
    """Гладкий периодический шум по углу (сумма синусов со случайными фазами)."""
    rng = np.random.RandomState(seed)
    total = np.zeros_like(theta)
    for k in range(1, 7):
        total += rng.uniform(0.5, 1.0) / k * np.sin(theta * k * freq + rng.uniform(0, 6.283))
    return total / 1.6


def value_noise(x, y, seed):
    """Гладкий шум по узлам решётки (по массивам)."""
    rng = np.random.RandomState(seed)
    grid = rng.rand(66, 66)
    xi = np.floor(x).astype(int) % 64
    yi = np.floor(y).astype(int) % 64
    fx, fy = x - np.floor(x), y - np.floor(y)
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = grid[yi, xi] * (1 - fx) + grid[yi, xi + 1] * fx
    b = grid[yi + 1, xi] * (1 - fx) + grid[yi + 1, xi + 1] * fx
    return a * (1 - fy) + b * fy


def fbm(x, y, seed):
    return 0.55 * value_noise(x, y, seed) + 0.3 * value_noise(x * 2.1, y * 2.1, seed + 1) + 0.15 * value_noise(x * 4.3, y * 4.3, seed + 2)


def flash(size=SIZE):
    """Серая «гравитационная» сфера: мягкий светящийся шар с закрученными рукавами, тонким светлым кольцом и яркой сердцевиной, без резкого края."""
    xs = (np.arange(size) + 0.5 - size / 2.0) / (size / 2.0)
    X, Y = np.meshgrid(xs, xs)
    r = np.sqrt(X * X + Y * Y)
    th = np.arctan2(Y, X)
    warp = fbm(X * 3.0 + 10.0, Y * 3.0 + 10.0, 5)                                    # лёгкая рябь границ
    rr = r * (1.0 + 0.10 * (warp - 0.5))
    body = (1.0 - smoothstep(0.15, 0.97, rr)) ** 1.35                                   # мягкое тело без обреза
    twist = th + 3.2 * rr + 2.2 * (fbm(X * 2.2 + 3.0, Y * 2.2 + 3.0, 9) - 0.5)         # закрутка: рукава вьются от центра
    arms = 0.5 + 0.5 * np.sin(3.0 * twist)
    fine = fbm(X * 7.0 + 20.0, Y * 7.0 + 20.0, 13)                                      # мелкая зернистость внутри
    core = np.exp(-(rr / 0.30) ** 2)
    ring = np.exp(-((rr - 0.80) / 0.045) ** 2)                                          # тонкое светлое кольцо у края
    ring *= 0.55 + 0.45 * fbm(X * 5.0 + 40.0, Y * 5.0 + 40.0, 17)
    inten = 0.50 * body * (0.40 + 0.50 * arms + 0.25 * fine) + 1.1 * core + 0.55 * ring
    lum = 1.0 - np.exp(-1.7 * inten)
    tint = np.array([0.93, 0.95, 1.0])
    rgb = lum[..., None] * tint
    alpha = np.clip(0.80 * body * (0.6 + 0.4 * arms) + 0.9 * core + 0.4 * ring, 0.0, 1.0)
    window = 1.0 - smoothstep(0.90, 1.0, r)
    rgb = np.clip(rgb * window[..., None], 0.0, 1.0)
    alpha = alpha * window
    return np.concatenate([rgb, alpha[..., None]], axis=-1)


def glow(size=64):
    """Мягкая нейтральная точка (серо-белое свечение без цвета): сияние вокруг вспышки и яркая точка в центре купола."""
    xs = (np.arange(size) + 0.5 - size / 2.0) / (size / 2.0)
    X, Y = np.meshgrid(xs, xs)
    k = np.clip(1.0 - np.sqrt(X * X + Y * Y), 0.0, 1.0)
    prof = (k * k * (3.0 - 2.0 * k)) ** 1.4
    rgb = np.stack([prof, prof, prof], axis=-1)
    return np.concatenate([rgb, (prof * 0.55)[..., None]], axis=-1)


def to_image(arr):
    return Image.fromarray((np.clip(arr, 0.0, 1.0) * 255.0 + 0.5).astype(np.uint8), 'RGBA')


def preview(arr, path):
    out = []
    for bg in ([0.47, 0.63, 0.92], [0.05, 0.05, 0.07]):
        a = arr[..., 3:4]
        rgb = arr[..., :3] + np.array(bg) * (1.0 - a)
        out.append((np.clip(rgb, 0, 1) * 255).astype(np.uint8))
    Image.fromarray(np.concatenate(out, axis=1), 'RGB').resize((SIZE * 4, SIZE * 2), Image.LANCZOS).save(path)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--out', default=OUT)
    ap.add_argument('--preview')
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    arr = flash()
    to_image(arr).save(os.path.join(args.out, 'whirl_flash.png'))
    to_image(glow()).save(os.path.join(args.out, 'whirl_glow.png'))
    print('готово:', os.path.abspath(args.out))
    if args.preview:
        preview(arr, args.preview)
        print('предпросмотр:', args.preview)


if __name__ == '__main__':
    main()
