#!/usr/bin/env python3
"""Делает значок биоопасности 256x256 из картинки автора art/ui/biohazard-reference.png: белый на прозрачном, цвет задаёт игра.
Картинку-образец (серый значок на тёмном фоне) обрезаем по значку, увеличиваем, сглаживаем края и сжимаем до 256x256.
Запуск из корня репозитория: python tools/gen_toxic_icon.py
"""
from PIL import Image, ImageFilter

SRC = "art/ui/biohazard-reference.png"
OUT = "src/main/resources/assets/despitechernobyl/textures/gui/toxic_biohazard.png"
THRESHOLD = 95  # яркость между фоном (около 40) и значком (около 145)

src = Image.open(SRC).convert("L")
# справа в образце видна линия края окна: отрезаем полосу
src = src.crop((0, 0, src.width - 12, src.height))
big = src.resize((src.width * 8, src.height * 8), Image.LANCZOS).filter(ImageFilter.GaussianBlur(6))
mask = big.point(lambda v: 255 if v > THRESHOLD else 0).filter(ImageFilter.GaussianBlur(3))
box = mask.getbbox()
mask = mask.crop(box)
side = max(mask.size)
pad = int(side * 0.04)
canvas = Image.new("L", (side + 2 * pad, side + 2 * pad), 0)
canvas.paste(mask, ((canvas.width - mask.width) // 2, (canvas.height - mask.height) // 2))
canvas = canvas.resize((256, 256), Image.LANCZOS)
img = Image.new("RGBA", (256, 256), (255, 255, 255, 0))
img.putalpha(canvas)
img.save(OUT)
print("OK:", OUT)
