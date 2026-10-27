"""Значок-маркер аномалии «Пар» (32×32): тёмная плитка с поднимающимися белыми клубами. Запуск из корня репозитория: python tools/gen_steam_textures.py
(нужны Pillow и numpy). Сами клубы пара в игре рисуются спрайтами из атласа textures/fx/kissel_cloud.png (общий с облаками «Киселя»), отдельной текстуры нет."""
import os
import numpy as np
from PIL import Image

ROOT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures", "blocks")
RIM = np.array([232, 148, 40], dtype=float)  # оранжевый ободок, как у остальных маркеров аномалий

size = 32
ys, xs = np.mgrid[0:size, 0:size].astype(float)
c = (size - 1) / 2.0
d = np.maximum(np.abs(xs - c), np.abs(ys - c)) / (size / 2.0 - 0.5)
out = np.zeros((size, size, 4))
base = np.array([28, 30, 38], dtype=float)
for k in range(3):
    out[..., k] = base[k]
glow = np.zeros((size, size))
for (cx, cy, r, a) in [(15, 25, 6, 0.9), (12, 18, 5, 0.75), (19, 14, 5, 0.7), (14, 8, 4, 0.55), (20, 5, 3, 0.4)]:
    glow = np.maximum(glow, np.exp(-(((xs - cx) ** 2 + (ys - cy) ** 2) / (2 * (r / 1.6) ** 2))) * a)
tint = np.array([235, 240, 245], dtype=float)
for k in range(3):
    out[..., k] = out[..., k] * (1 - glow) + tint[k] * glow
out[..., 3] = 255
rim = np.clip((d - 0.84) / 0.16, 0, 1)
for k in range(3):
    out[..., k] = out[..., k] * (1 - rim) + RIM[k] * rim
Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(ROOT, "anomaly_steam.png"))
print("ok")
