#!/usr/bin/env python3
"""
Рисует текстуры для аномалии «Карусель»: textures/fx/whirl_flash.png (вспышка, 128x128) и whirl_glow.png (мягкая серая точка, 64x64).

Что на картинке (форма по кадрам видео-референса автора, цвет серый по просьбе автора): светлый шар с белой серединой, светящийся светло-серый край
с рваной границей, мягкое серое сияние вокруг и маленькое тёмное пятно в центре (брошенный болт). Цвет хранится «предумноженным» на прозрачность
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


def flash(size=SIZE):
    xs = (np.arange(size) + 0.5 - size / 2.0) / (size / 2.0)
    X, Y = np.meshgrid(xs, xs)
    r = np.sqrt(X * X + Y * Y)
    th = np.arctan2(Y, X)
    edge = 0.66 + 0.045 * ring_noise(th, 3, 1.0) + 0.02 * ring_noise(th, 8, 3.0)   # рваная граница шара
    d = r - edge
    body = 1.0 - smoothstep(-0.04, 0.05, d)                                      # сам шар
    glow = np.exp(-np.clip(d, 0.0, None) / 0.11) * (1.0 - smoothstep(0.55, 1.0, r)) * (d > -0.03)  # сияние снаружи
    streak = 1.0 + 0.10 * ring_noise(th, 11, 4.0)                                   # лёгкие лучи
    inner = np.clip(r / np.maximum(edge, 1e-3), 0.0, 1.2)
    # цвет шара: белый центр, жёлтая середина, оранжевый край (линейно, потом гамма)
    white = np.array([1.0, 1.0, 1.0])
    yellow = np.array([0.88, 0.90, 0.93])
    orange = np.array([0.62, 0.65, 0.70])
    t1 = smoothstep(0.22, 0.66, inner)[..., None]
    t2 = smoothstep(0.60, 1.0, inner)[..., None]
    col = white * (1 - t1) + yellow * t1
    col = col * (1 - t2) + orange * t2
    rgb = col * (body * streak)[..., None]
    alpha = np.clip(body * 0.97, 0.0, 1.0)
    # сияние снаружи: оранжевое, почти чистое добавление
    g = (glow * 0.8)[..., None]
    rgb = rgb + g * np.array([0.75, 0.78, 0.82])
    alpha = np.clip(alpha + glow * 0.25, 0.0, 1.0)
    # серое пятно в центре (болт)
    dot = 1.0 - smoothstep(0.045, 0.085, r)
    rgb = rgb * (1 - dot[..., None] * 0.9) + dot[..., None] * 0.42
    alpha = np.maximum(alpha, dot)
    window = 1.0 - smoothstep(0.92, 1.0, r)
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
