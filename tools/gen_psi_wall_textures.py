"""Значок-маркер аномалии «Пси-искажение» (32×32): тёмная плитка с вертикальными лиловыми волнами. Запуск из корня репозитория:
python tools/gen_psi_wall_textures.py  (нужны Pillow и numpy). Сам вид стены в игре рисует шейдер (PsiWallShader), текстур у него нет."""
import os
import numpy as np
from PIL import Image

ROOT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures", "blocks")
RIM = np.array([232, 148, 40], dtype=float)  # оранжевый ободок, как у остальных маркеров аномалий


def make_marker(name):
    size = 32
    ys, xs = np.mgrid[0:size, 0:size].astype(float)
    out = np.zeros((size, size, 4))
    base = np.array([22, 14, 40], dtype=float)
    for k in range(3):
        out[..., k] = base[k]
    # вертикальные волны: чем выше, тем сильнее изгиб, яркость по гребням
    wave = np.sin(xs * 0.65 + np.sin(ys * 0.35) * 2.2) * 0.5 + 0.5
    wave2 = np.sin(xs * 1.4 - ys * 0.2 + 1.3) * 0.5 + 0.5
    glow = np.clip(wave ** 6 * 0.9 + wave2 ** 10 * 0.5, 0, 1)
    tint = np.array([190, 130, 255], dtype=float)
    for k in range(3):
        out[..., k] = out[..., k] * (1 - glow) + tint[k] * glow
    c = (size - 1) / 2.0
    d = np.maximum(np.abs(xs - c), np.abs(ys - c)) / (size / 2.0 - 0.5)
    out[..., 3] = 255
    rim = np.clip((d - 0.84) / 0.16, 0, 1)
    for k in range(3):
        out[..., k] = out[..., k] * (1 - rim) + RIM[k] * rim
    Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(ROOT, name))


make_marker("anomaly_psi_wall.png")
print("ok")
