#!/usr/bin/env python3
"""Рисует мягкое круглое пятно света для эффектов артефактов: textures/fx/artifact_glow.png (белое, яркое в центре, плавно прозрачное к краю).
Из него игра рисует ореол вокруг артефакта, свечение на земле и искры (цвет подставляет сама). Запуск из корня репозитория: python tools/gen_artifact_fx_textures.py
Нужны Pillow и numpy: pip install pillow numpy."""
import os
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "despitechernobyl", "textures", "fx", "artifact_glow.png")


def main():
    n = 128
    y, x = np.mgrid[0:n, 0:n]
    r = np.sqrt(((x + 0.5) / n * 2 - 1) ** 2 + ((y + 0.5) / n * 2 - 1) ** 2)
    t = np.clip(1.0 - r, 0.0, 1.0)
    core = t ** 3.0                      # яркое ядро
    halo = (t ** 1.6) * 0.55             # широкий мягкий ореол
    a = np.clip(core * 0.9 + halo, 0.0, 1.0)
    rgba = np.zeros((n, n, 4), dtype=np.uint8)
    rgba[..., 0:3] = 255
    rgba[..., 3] = (a * 255).astype(np.uint8)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    Image.fromarray(rgba, "RGBA").save(OUT, optimize=True)
    print("OK:", os.path.relpath(OUT, ROOT))


if __name__ == "__main__":
    main()
