#!/usr/bin/env python3
"""Делает виньетки химии (тёмно-зелёная), пси-излучения (тёмно-фиолетовая) жара (тёмно-красная) и выброса (почти чёрно-красная) из виньетки радиации (та же форма).
Запуск из корня репозитория: python tools/gen_toxic_effects.py
"""
from PIL import Image

SRC = "src/main/resources/assets/despitechernobyl/textures/gui/radiation_fx/vignette.png"
OUTS = {
    "src/main/resources/assets/despitechernobyl/textures/gui/toxic_vignette.png": (12, 36, 10),
    "src/main/resources/assets/despitechernobyl/textures/gui/psi_vignette.png": (30, 12, 48),
    "src/main/resources/assets/despitechernobyl/textures/gui/thermal_vignette.png": (58, 10, 4),
    "src/main/resources/assets/despitechernobyl/textures/gui/emission_vignette.png": (30, 2, 3),
}
for out, (r, g, b) in OUTS.items():
    img = Image.open(SRC).convert("RGBA")
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            px[x, y] = (r, g, b, px[x, y][3])
    img.save(out)
    print("OK:", out)
