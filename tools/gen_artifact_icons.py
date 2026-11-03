#!/usr/bin/env python3
"""Рисует значки артефактов-заглушек: светящийся шар своего цвета и рисунка. Это ЗАГЛУШКИ вместо настоящих 3D-моделей автора.
Каждому артефакту: плоская текстура предмета 32x32 (textures/items/<имя>.png) и гладкая иконка для инвентаря 128x128 (textures/gui/icons/<имя>.png).

Запуск из корня репозитория:  python tools/gen_artifact_icons.py
Нужен Pillow:                 pip install pillow
Внимание: повторный запуск перезапишет файлы с теми же именами. Свои значки кладите поверх (те же имена), генератор тогда не нужен.
"""
import math
import os
import random
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX = os.path.join(ROOT, "src", "main", "resources", "assets", "despitechernobyl", "textures")

# имя: (основной цвет, цвет свечения, рисунок)
ARTIFACTS = {
    "porcupine": ((92, 70, 118), (190, 120, 255), "spikes"),
    "slug": ((150, 190, 40), (230, 255, 110), "drop"),
    "ember": ((38, 30, 30), (255, 130, 30), "cracks"),
    "spark": ((60, 110, 220), (190, 230, 255), "zigzag"),
    "spring": ((110, 130, 150), (220, 235, 255), "coil"),
    "zone_heart": ((170, 20, 40), (255, 190, 170), "ring"),
}


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c)


def draw(name, size):
    base, glow, motif = ARTIFACTS[name]
    s = size * 4
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    # свечение вокруг
    halo = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    hd = ImageDraw.Draw(halo)
    c = s / 2
    r = s * 0.40
    hd.ellipse((c - r * 1.18, c - r * 1.18, c + r * 1.18, c + r * 1.18), fill=glow + (90,))
    halo = halo.filter(ImageFilter.GaussianBlur(s * 0.035))
    img = Image.alpha_composite(img, halo)
    d = ImageDraw.Draw(img)
    # шар: несколько кругов от тёмного края к светлому центру
    steps = 24
    for i in range(steps):
        t = i / (steps - 1)
        rr = r * (1.0 - 0.82 * t)
        col = tuple(int(base[k] * (0.55 + 0.7 * t) + glow[k] * 0.25 * t * t) for k in range(3))
        ox = -r * 0.18 * t
        oy = -r * 0.22 * t
        d.ellipse((c + ox - rr, c + oy - rr, c + ox + rr, c + oy + rr), fill=tuple(max(0, min(255, v)) for v in col) + (255,))
    rnd = random.Random(sum(ord(ch) for ch in name))
    if motif == "spikes":
        for k in range(14):
            a = k * math.pi * 2 / 14 + rnd.random() * 0.15
            l0, l1 = r * 0.92, r * (1.22 + 0.12 * rnd.random())
            d.line((c + math.cos(a) * l0, c + math.sin(a) * l0, c + math.cos(a) * l1, c + math.sin(a) * l1), fill=shade(glow, 0.9) + (255,), width=max(2, int(s * 0.02)))
    elif motif == "drop":
        d.ellipse((c - r * 0.55, c - r * 0.5, c - r * 0.1, c - r * 0.05), fill=(255, 255, 255, 150))
        d.polygon([(c, c - r * 1.15), (c - r * 0.28, c - r * 0.8), (c + r * 0.28, c - r * 0.8)], fill=shade(base, 1.1) + (255,))
    elif motif == "cracks":
        for k in range(6):
            a = k * math.pi / 3 + rnd.random() * 0.4
            x, y = c, c
            pts = [(x, y)]
            for _ in range(4):
                a += (rnd.random() - 0.5) * 0.9
                x += math.cos(a) * r * 0.22
                y += math.sin(a) * r * 0.22
                pts.append((x, y))
            d.line(pts, fill=glow + (255,), width=max(2, int(s * 0.02)))
    elif motif == "zigzag":
        pts = [(c - r * 0.55, c + r * 0.1), (c - r * 0.15, c - r * 0.35), (c + r * 0.05, c + r * 0.05), (c + r * 0.5, c - r * 0.3)]
        d.line(pts, fill=(255, 255, 255, 255), width=max(3, int(s * 0.03)))
    elif motif == "coil":
        for k in range(5):
            yy = c - r * 0.55 + k * r * 0.27
            d.arc((c - r * 0.6, yy - r * 0.12, c + r * 0.6, yy + r * 0.12), 0, 180, fill=shade(glow, 1.0) + (255,), width=max(2, int(s * 0.025)))
    elif motif == "ring":
        d.ellipse((c - r * 0.78, c - r * 0.78, c + r * 0.78, c + r * 0.78), outline=(255, 215, 120, 255), width=max(2, int(s * 0.03)))
        d.ellipse((c - r * 0.4, c - r * 0.5, c - r * 0.05, c - r * 0.15), fill=(255, 255, 255, 140))
    # блик
    d.ellipse((c - r * 0.5, c - r * 0.58, c - r * 0.2, c - r * 0.3), fill=(255, 255, 255, 110))
    return img.resize((size, size), Image.LANCZOS)


def main():
    os.makedirs(os.path.join(TEX, "items"), exist_ok=True)
    os.makedirs(os.path.join(TEX, "gui", "icons"), exist_ok=True)
    for name in ARTIFACTS:
        small = draw(name, 32)
        # плоская текстура предмета без гладкой границы: края чуть жёстче, чтобы не расплывалась при показе в мире
        alpha = small.getchannel("A").point(lambda v: 255 if v > 90 else (v * 2 if v > 40 else 0))
        small.putalpha(alpha)
        small.save(os.path.join(TEX, "items", name + ".png"))
        draw(name, 128).save(os.path.join(TEX, "gui", "icons", name + ".png"))
        print("OK:", name)


if __name__ == "__main__":
    main()
