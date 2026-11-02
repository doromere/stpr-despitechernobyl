#!/usr/bin/env python3
"""Делает значок термического заражения 256x256 (пламя с вырезом внутри): белый на прозрачном, цвет задаёт игра.
Форму рисуем кривыми Безье в четырёхкратном размере и сжимаем: края получаются гладкими.
Запуск из корня репозитория: python tools/gen_thermal_icon.py
"""
from PIL import Image, ImageDraw

OUT = "src/main/resources/assets/despitechernobyl/textures/gui/thermal_icon.png"
SIZE = 256
SCALE = 4


def bezier(p0, p1, p2, p3, steps=48):
    pts = []
    for i in range(steps):
        t = i / steps
        u = 1 - t
        x = u ** 3 * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t ** 3 * p3[0]
        y = u ** 3 * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t ** 3 * p3[1]
        pts.append((x * SCALE, y * SCALE))
    return pts


def chain(start, segments):
    pts = []
    cur = start
    for c1, c2, end in segments:
        pts += bezier(cur, c1, c2, end)
        cur = end
    return pts


# внешний контур пламени: снизу по часовой стрелке вверх к острию и обратно
OUTER = chain((128, 244), [
    ((62, 244), (30, 200), (34, 150)),
    ((38, 112), (70, 92), (88, 56)),
    ((98, 36), (122, 26), (136, 6)),
    ((134, 42), (152, 62), (172, 86)),
    ((202, 112), (224, 142), (220, 178)),
    ((216, 218), (178, 244), (128, 244)),
])

# вырез внутри (язычок помельче)
INNER = chain((128, 224), [
    ((96, 224), (80, 200), (88, 176)),
    ((94, 154), (116, 142), (124, 112)),
    ((150, 130), (178, 150), (172, 186)),
    ((168, 210), (152, 224), (128, 224)),
])

big = Image.new("L", (SIZE * SCALE, SIZE * SCALE), 0)
draw = ImageDraw.Draw(big)
draw.polygon(OUTER, fill=255)
draw.polygon(INNER, fill=0)
mask = big.resize((SIZE, SIZE), Image.LANCZOS)
img = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0))
img.putalpha(mask)
img.save(OUT)
print("OK:", OUT)
