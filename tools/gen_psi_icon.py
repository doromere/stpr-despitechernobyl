#!/usr/bin/env python3
"""Делает значок пси-излучения 256x256 (буква пси и волны по бокам) из макета автора art/ui/psi-hud-mockup-v1.png:
белый на прозрачном, цвет задаёт игра. Берём квадрат со значком, находим серые линии, сглаживаем края.
Запуск из корня репозитория: python tools/gen_psi_icon.py
"""
from PIL import Image, ImageFilter

SRC = "art/ui/psi-hud-mockup-v1.png"
OUT = "src/main/resources/assets/despitechernobyl/textures/gui/psi_icon.png"
THRESHOLD = 85  # яркость между фоном квадрата (около 38) и линиями значка (около 125)
BOX = (40, 40, 185, 185)  # внутренняя часть квадрата со значком (без рамки)

src = Image.open(SRC).convert("L").crop(BOX)
big = src.resize((src.width * 8, src.height * 8), Image.LANCZOS).filter(ImageFilter.GaussianBlur(4))
mask = big.point(lambda v: 255 if v > THRESHOLD else 0).filter(ImageFilter.GaussianBlur(3))
mask = mask.crop(mask.getbbox())
side = max(mask.size)
pad = int(side * 0.06)
canvas = Image.new("L", (side + 2 * pad, side + 2 * pad), 0)
canvas.paste(mask, ((canvas.width - mask.width) // 2, (canvas.height - mask.height) // 2))
canvas = canvas.resize((256, 256), Image.LANCZOS)
img = Image.new("RGBA", (256, 256), (255, 255, 255, 0))
img.putalpha(canvas)
img.save(OUT)
print("OK:", OUT)
