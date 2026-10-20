#!/usr/bin/env python3
"""Рисует значок биоопасности 256x256 (три крючковатых «когтя» и кольцо в центре): белый на прозрачном, цвет задаёт игра.
Запуск из корня репозитория: python tools/gen_toxic_icon.py
"""
import math
from PIL import Image, ImageDraw

OUT = "src/main/resources/assets/despitechernobyl/textures/gui/toxic_biohazard.png"
S = 1024  # рисуем крупно, потом уменьшаем: края получаются гладкими
c = S / 2
R = S * 0.46
W = 255


def disc(img, cx, cy, r, value):
    """Круг на слое-маске: value 255 рисует, 0 стирает."""
    d = ImageDraw.Draw(img)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=value)


def at(angle_deg, dist):
    a = math.radians(angle_deg)
    return c + math.cos(a) * dist, c - math.sin(a) * dist


mask = Image.new("L", (S, S), 0)
for k in range(3):
    ang = 90 + 120 * k
    # коготь: большой круг минус круг, сдвинутый к центру, получается полумесяц, вогнутый к центру значка
    cx, cy = at(ang, R * 0.42)
    disc(mask, cx, cy, R * 0.56, W)
for k in range(3):
    ang = 90 + 120 * k
    ix, iy = at(ang, R * 0.30)
    disc(mask, ix, iy, R * 0.51, 0)
# просвет между когтями и кольцом
disc(mask, c, c, R * 0.27, 0)
# центральное кольцо и точка
disc(mask, c, c, R * 0.22, W)
disc(mask, c, c, R * 0.145, 0)
disc(mask, c, c, R * 0.065, W)
# три тонкие прорези от кольца между когтями, чтобы «когти» читались отдельными
for k in range(3):
    ang = math.radians(30 + 120 * k)
    d = ImageDraw.Draw(mask)
    d.line([c, c, c + math.cos(ang) * R * 1.2, c - math.sin(ang) * R * 1.2], fill=0, width=int(R * 0.09))
disc(mask, c, c, R * 0.22, W)
disc(mask, c, c, R * 0.145, 0)
disc(mask, c, c, R * 0.065, W)

img = Image.new("RGBA", (S, S), (255, 255, 255, 0))
img.putalpha(mask)
img.resize((256, 256), Image.LANCZOS).save(OUT)
print("OK:", OUT)
