"""Значок-маркер аномалии «Маятник» (32×32): тёмная плитка, светлая полоса и яркая волна-линза на ней. Запуск из корня репозитория:
python tools/gen_pendulum_textures.py (нужны Pillow и numpy). Сам вид волны в игре рисует шейдер (PendulumShader), текстур у неё нет."""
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
base = np.array([16, 22, 36], dtype=float)
for k in range(3):
    out[..., k] = base[k]
glow = np.zeros((size, size))
glow[np.abs(ys - c) < 5] = 0.18
wave = np.exp(-((xs - c - 3) / 3.0) ** 2) * np.clip(1 - np.abs(ys - c) / 9.0, 0, 1)
glow = np.clip(glow + wave * 0.9, 0, 1)
tint = np.array([170, 210, 255], dtype=float)
for k in range(3):
    out[..., k] = out[..., k] * (1 - glow) + tint[k] * glow
out[..., 3] = 255
rim = np.clip((d - 0.84) / 0.16, 0, 1)
for k in range(3):
    out[..., k] = out[..., k] * (1 - rim) + RIM[k] * rim
Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(ROOT, "anomaly_pendulum.png"))
print("ok")
