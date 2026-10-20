#!/usr/bin/env python3
"""Делает зеленоватую виньетку отравления из виньетки радиации (та же форма, цвет тёмно-зелёный).
Запуск из корня репозитория: python tools/gen_toxic_effects.py
"""
from PIL import Image

SRC = "src/main/resources/assets/despitechernobyl/textures/gui/radiation_fx/vignette.png"
OUT = "src/main/resources/assets/despitechernobyl/textures/gui/toxic_vignette.png"
img = Image.open(SRC).convert("RGBA")
px = img.load()
for y in range(img.height):
    for x in range(img.width):
        a = px[x, y][3]
        px[x, y] = (12, 36, 10, a)
img.save(OUT)
print("OK:", OUT)
