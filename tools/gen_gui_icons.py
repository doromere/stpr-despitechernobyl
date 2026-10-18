#!/usr/bin/env python3
"""Делает серые гладкие иконки 128x128 для экрана инвентаря из текстур предметов 32x32 (заглушки, пока нет своих силуэтов).
Свои иконки кладите в assets/despitechernobyl/textures/gui/icons/<имя предмета>.png (любой размер, прозрачный фон): они заменят эти.
Запуск из корня репозитория: python tools/gen_gui_icons.py [имя ...]  (с именами делает только эти иконки, например: anti_rad)
"""
import os
import sys
from PIL import Image, ImageFilter, ImageOps

SRC = "src/main/resources/assets/despitechernobyl/textures/items/"
DST = "src/main/resources/assets/despitechernobyl/textures/gui/icons/"
N = 128

os.makedirs(DST, exist_ok=True)
for name in sorted(os.listdir(SRC)):
    if not name.endswith(".png") or (sys.argv[1:] and name[:-4] not in sys.argv[1:]):
        continue
    im = Image.open(SRC + name).convert("RGBA")
    alpha = im.split()[3].resize((N, N), Image.BICUBIC).filter(ImageFilter.GaussianBlur(2.2))
    alpha = alpha.point(lambda v: 255 if v > 118 else 0).filter(ImageFilter.GaussianBlur(1.1))
    lum = ImageOps.grayscale(im.convert("RGB")).resize((N, N), Image.LANCZOS)
    lum = lum.point(lambda v: int(62 + v * 0.42))
    Image.merge("RGBA", (lum, lum, lum, alpha)).save(DST + name)
print("OK:", len(os.listdir(DST)), "иконок")
