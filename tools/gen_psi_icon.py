#!/usr/bin/env python3
"""Делает значок пси-излучения 256x256 (мозг) из картинки автора art/ui/psi-icon-brain.png: белый на прозрачном, цвет задаёт игра.
Картинка автора: чёрный мозг на светлом (или прозрачном) фоне. Берём форму мозга, обрезаем по границам и ставим в квадрат.
Запуск из корня репозитория: python tools/gen_psi_icon.py
"""
from PIL import Image

SRC = "art/ui/psi-icon-brain.png"
OUT = "src/main/resources/assets/despitechernobyl/textures/gui/psi_icon.png"

src = Image.open(SRC).convert("RGBA")
# форма = непрозрачное и тёмное: считаем «чернильность» пикселя по яркости и прозрачности
gray = src.convert("L")
alpha = src.getchannel("A")
mask = Image.new("L", src.size)
mask.putdata([int(255 * (1 - g / 255.0) * (a / 255.0)) for g, a in zip(gray.getdata(), alpha.getdata())])
mask = mask.crop(mask.getbbox())
side = max(mask.size)
pad = int(side * 0.04)
canvas = Image.new("L", (side + 2 * pad, side + 2 * pad), 0)
canvas.paste(mask, ((canvas.width - mask.width) // 2, (canvas.height - mask.height) // 2))
canvas = canvas.resize((256, 256), Image.LANCZOS)
img = Image.new("RGBA", (256, 256), (255, 255, 255, 0))
img.putalpha(canvas)
img.save(OUT)
print("OK:", OUT)
