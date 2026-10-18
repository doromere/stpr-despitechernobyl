#!/usr/bin/env python3
"""Рисует значки для панели здоровья и выносливости (HUD): cross, bolt, food, drop, weight, ammo.
Белые на прозрачном фоне, 128x128, нарисованы с запасом и уменьшены (гладкие края); цвет задаёт игра.
Свои значки кладите в assets/despitechernobyl/textures/gui/hud/ под теми же именами: игра возьмёт их.
Запуск из корня репозитория: python tools/gen_status_icons.py   (нужен Pillow)
Внимание: повторный запуск перезапишет файлы с теми же именами.
"""
import math
import os

from PIL import Image, ImageDraw

DST = "src/main/resources/assets/despitechernobyl/textures/gui/hud/"
OUT = 128
K = 4  # во сколько раз рисуем крупнее, потом уменьшаем
W = OUT * K


def canvas():
    img = Image.new("L", (W, W), 0)
    return img, ImageDraw.Draw(img)


def pt(x, y):
    return (x * W, y * W)


def poly(d, points):
    d.polygon([pt(x, y) for x, y in points], fill=255)


def rrect(d, x0, y0, x1, y1, r):
    d.rounded_rectangle([x0 * W, y0 * W, x1 * W, y1 * W], radius=r * W, fill=255)


def finish(img, name):
    small = img.resize((OUT, OUT), Image.LANCZOS)
    out = Image.new("RGBA", (OUT, OUT), (255, 255, 255, 0))
    out.putalpha(small)
    out.save(DST + name + ".png", optimize=True)


def cross():
    img, d = canvas()
    rrect(d, 0.06, 0.34, 0.94, 0.66, 0.03)
    rrect(d, 0.34, 0.06, 0.66, 0.94, 0.03)
    finish(img, "cross")


def bolt():
    img, d = canvas()
    poly(d, [(0.62, 0.02), (0.10, 0.60), (0.43, 0.56), (0.30, 0.98), (0.92, 0.38), (0.58, 0.43)])
    finish(img, "bolt")


def food():
    img, d = canvas()
    # вилка: три зубца, перемычка, ручка
    for x in (0.17, 0.28, 0.39):
        rrect(d, x - 0.025, 0.10, x + 0.025, 0.46, 0.02)
    rrect(d, 0.145, 0.38, 0.415, 0.52, 0.05)
    rrect(d, 0.255, 0.46, 0.305, 0.92, 0.025)
    # нож: изогнутое лезвие и ручка
    poly(d, [(0.62, 0.10), (0.70, 0.10), (0.78, 0.22), (0.80, 0.52), (0.62, 0.52)])
    rrect(d, 0.64, 0.46, 0.72, 0.92, 0.03)
    finish(img, "food")


def drop():
    img, d = canvas()
    cx, cy, r = 0.5, 0.62, 0.27
    d.ellipse([(cx - r) * W, (cy - r) * W, (cx + r) * W, (cy + r) * W], fill=255)
    poly(d, [(0.5, 0.06), (cx + r * math.cos(math.radians(25)), cy - r * math.sin(math.radians(25))),
             (cx - r * math.cos(math.radians(25)), cy - r * math.sin(math.radians(25)))])
    finish(img, "drop")


def weight():
    img, d = canvas()
    poly(d, [(0.34, 0.30), (0.66, 0.30), (0.88, 0.86), (0.12, 0.86)])
    rrect(d, 0.10, 0.80, 0.90, 0.92, 0.04)
    d.ellipse([0.39 * W, 0.08 * W, 0.61 * W, 0.34 * W], fill=255)
    d.ellipse([0.455 * W, 0.15 * W, 0.545 * W, 0.255 * W], fill=0)  # дырка в кольце
    finish(img, "weight")


def ammo():
    """Изогнутый магазин автомата сбоку: губы сверху, корпус дугой вправо, прорези-рёбра, донце."""
    img, d = canvas()
    left, right = [], []
    for k in range(61):
        tt = k / 60.0
        cx = 0.30 + 0.42 * tt ** 1.8
        half = 0.17 + 0.05 * tt + (0.03 if tt > 0.94 else 0.0)  # донце чуть шире корпуса
        y = 0.10 + 0.86 * tt
        left.append((cx - half, y))
        right.append((cx + half, y))
    poly(d, left + right[::-1])
    # губы подачи: узкий выступ сверху
    poly(d, [(0.22, 0.02), (0.48, 0.02), (0.52, 0.12), (0.18, 0.12)])
    # прорези-рёбра поперёк корпуса (прозрачные)
    for tt in (0.25, 0.42, 0.59, 0.76):
        cx = 0.30 + 0.42 * tt ** 1.8
        y = 0.10 + 0.86 * tt
        slope = 0.42 * 1.8 * tt ** 0.8 / 0.86
        half = 0.17 + 0.05 * tt
        dx = half * 0.62
        d.line([pt(cx - dx - 0.02, y - slope * (-dx) * 0.0 + 0.05), pt(cx + dx - 0.02, y - 0.05)], fill=0, width=int(0.022 * W))
    finish(img, "ammo")


def main():
    os.makedirs(DST, exist_ok=True)
    for make in (cross, bolt, food, drop, weight, ammo):
        make()
    print("OK:", len(os.listdir(DST)), "значков в", DST)


if __name__ == "__main__":
    main()
