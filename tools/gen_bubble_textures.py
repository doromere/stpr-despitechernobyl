"""Значки пространственного пузыря: маркеры блоков (anomaly_bubble, bubble_exit, 32x32) и иконка инструмента-связывателя (items/bubble_linker.png).
Запуск из корня репозитория: python tools/gen_bubble_textures.py (нужны Pillow и numpy). Сам вид пузыря в игре рисует шейдер (SpaceBubbleShader),
текстур у него нет."""
import os
import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures")
RIM = np.array([232, 148, 40], dtype=float)  # оранжевый ободок, как у остальных маркеров аномалий


def marker(name, exit_):
    size = 32
    ys, xs = np.mgrid[0:size, 0:size].astype(float)
    c = (size - 1) / 2.0
    d = np.maximum(np.abs(xs - c), np.abs(ys - c)) / (size / 2.0 - 0.5)
    dc = np.hypot(xs - c, ys - c) / (size / 2.0 - 0.5)
    out = np.zeros((size, size, 4))
    base = np.array([14, 20, 34], dtype=float)
    for k in range(3):
        out[..., k] = base[k]
    if not exit_:
        # шар: светлое кольцо и дуга внутри
        ringm = np.exp(-((dc - 0.62) / 0.07) ** 2)
        arcs = np.exp(-((np.hypot(xs - c - 4, ys - c + 3) / (size / 2.0) - 0.38) / 0.05) ** 2) * (xs > c - 2)
        glow = np.clip(ringm * 0.95 + arcs * 0.6, 0, 1)
        tint = np.array([200, 225, 255], dtype=float)
    else:
        # выход: стрелка вверх в круге
        ringm = np.exp(-((dc - 0.62) / 0.07) ** 2) * 0.6
        shaft = (np.abs(xs - c) < 1.2) & (ys > c - 8) & (ys < c + 9)
        head = (ys < c - 4) & (ys > c - 10) & (np.abs(xs - c) < (ys - (c - 10)) * 0.9 + 0.5)
        glow = np.clip(ringm + shaft * 0.9 + head * 0.9, 0, 1)
        tint = np.array([140, 240, 255], dtype=float)
    for k in range(3):
        out[..., k] = out[..., k] * (1 - glow) + tint[k] * glow
    out[..., 3] = 255
    rim = np.clip((d - 0.84) / 0.16, 0, 1)
    for k in range(3):
        out[..., k] = out[..., k] * (1 - rim) + RIM[k] * rim
    Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(ROOT, "blocks", name))


marker("anomaly_bubble.png", False)
marker("bubble_exit.png", True)
im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
dr = ImageDraw.Draw(im)
dr.line([(9, 23), (23, 9)], fill=(120, 230, 255, 255), width=2)
dr.ellipse([3, 17, 15, 29], outline=(220, 235, 255, 255), width=2)
dr.ellipse([17, 3, 29, 15], outline=(220, 235, 255, 255), width=2)
dr.ellipse([8, 22, 10, 24], fill=(255, 255, 255, 255))
dr.ellipse([22, 8, 24, 10], fill=(255, 255, 255, 255))
im.save(os.path.join(ROOT, "items", "bubble_linker.png"))
print("ok")
