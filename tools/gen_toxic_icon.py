#!/usr/bin/env python3
"""Рисует значок биоопасности 256x256: белый на прозрачном, цвет задаёт игра.
Запуск из корня репозитория: python tools/gen_toxic_icon.py
"""
import math
from PIL import Image, ImageDraw

OUT = "src/main/resources/assets/despitechernobyl/textures/gui/toxic_biohazard.png"
S = 1024  # рисуем крупно, потом уменьшаем: края получаются гладкими
c = S // 2
R = S * 0.46


def disc(draw, cx, cy, r, fill):
    draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=fill)


# три «лепестка»: кольца, развёрнутые на 120 градусов, внутри каждого вырез полумесяцем
layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(layer)
W = (255, 255, 255, 255)
Z = (0, 0, 0, 0)
for k in range(3):
    ang = math.radians(90 + 120 * k)
    cx = c + math.cos(ang) * R * 0.42
    cy = c - math.sin(ang) * R * 0.42
    disc(d, cx, cy, R * 0.56, W)
    # внутренний вырез кольца, сдвинутый к центру значка: получается полумесяц
    disc(d, cx - math.cos(ang) * R * 0.10, cy + math.sin(ang) * R * 0.10, R * 0.40, Z)
# центр: чистим, потом рисуем кольцо и ядро
disc(d, c, c, R * 0.30, Z)
disc(d, c, c, R * 0.22, W)
disc(d, c, c, R * 0.13, Z)
disc(d, c, c, R * 0.06, W)
# три прорези между лепестками (к краю), чтобы лепестки читались отдельно
for k in range(3):
    ang = math.radians(30 + 120 * k)
    x0, y0 = c, c
    x1, y1 = c + math.cos(ang) * R * 1.2, c - math.sin(ang) * R * 1.2
    d.line([x0, y0, x1, y1], fill=Z, width=int(R * 0.07))
disc(d, c, c, R * 0.06, W)
layer.resize((256, 256), Image.LANCZOS).save(OUT)
print("OK:", OUT)
