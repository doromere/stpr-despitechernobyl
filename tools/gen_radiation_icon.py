#!/usr/bin/env python3
"""Рисует значок радиации (трилистник) 256x256: белый на прозрачном, цвет задаёт игра.
Запуск из корня репозитория: python tools/gen_radiation_icon.py
"""
from PIL import Image, ImageDraw

OUT = "src/main/resources/assets/despitechernobyl/textures/gui/radiation_trefoil.png"
S = 1024  # рисуем крупно, потом уменьшаем: края получаются гладкими
img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
c = S // 2
R = int(S * 0.46)
box = [c - R, c - R, c + R, c + R]
for start in (240, 0, 120):  # три лопасти по 60 градусов: вверх, вправо-вниз, влево-вниз
    d.pieslice(box, start, start + 60, fill=(255, 255, 255, 255))
hole = int(R * 0.27)
d.ellipse([c - hole, c - hole, c + hole, c + hole], fill=(0, 0, 0, 0))
core = int(R * 0.17)
d.ellipse([c - core, c - core, c + core, c + core], fill=(255, 255, 255, 255))
img.resize((256, 256), Image.LANCZOS).save(OUT)
print("OK:", OUT)
