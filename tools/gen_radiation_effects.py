#!/usr/bin/env python3
"""Рисует текстуры эффектов лучевой болезни: серый шум (noise, бесшовный) и виньетку (vignette).
Свои картинки кладите в assets/despitechernobyl/textures/gui/radiation_fx/ под теми же именами: игра возьмёт их.
Запуск из корня репозитория: python tools/gen_radiation_effects.py   (нужны numpy и Pillow)
Внимание: повторный запуск перезапишет файлы с теми же именами.
"""
import os

import numpy as np
from PIL import Image, ImageFilter

DST = "src/main/resources/assets/despitechernobyl/textures/gui/radiation_fx/"
rng = np.random.RandomState(11)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def noise_tile():
    """Бесшовный серый шум 256x256 (как у телевизора без сигнала). Игра каждый кадр сдвигает и переворачивает его случайно,
    поэтому шум «бежит». Чуть смягчён, чтобы на экране зерно было мелким и без жёстких квадратов."""
    n = 256
    base = rng.rand(n, n).astype(np.float32)
    # смягчаем по кругу (3x3 копии, потом вырезаем середину), иначе на стыках плиток будет шов
    wrapped = np.tile(base, (3, 3))
    img = Image.fromarray((wrapped * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.55))
    soft = np.asarray(img, dtype=np.float32)[n:2 * n, n:2 * n] / 255.0
    soft = (soft - soft.mean()) / (soft.std() + 1e-6)      # растягиваем контраст после смягчения
    value = np.clip(0.5 + soft * 0.23, 0, 1)
    return Image.fromarray((value * 255).astype(np.uint8), "L")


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
    noise_tile().save(DST + "noise.png", optimize=True)
    vignette().save(DST + "vignette.png", optimize=True)
    print("OK:", len(os.listdir(DST)), "файлов в", DST)


if __name__ == "__main__":
    main()
