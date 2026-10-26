#!/usr/bin/env python3
"""
Рисует текстуры пламени для аномалии «Жарка»: textures/fx/fry_flame.png и textures/fx/fry_blob.png.

  fry_flame.png  8 кадров по 64x128 в ряд (512x128): язык пламени-«копьё» (узкий у земли, шире в верхней трети, рваный кончик),
                 бело-жёлтое ядро, оранжевое тело, красный край. Кадры отличаются шумом; игра плавно переходит от кадра к кадру.
  fry_blob.png   8 кадров по 64x64 в ряд (512x64): круглый «огненный шар» с горячим ядром и рваным краем.

Запуск (нужен Pillow: pip install pillow), из корня репозитория:
    python tools/gen_fry_textures.py
Свою рисовку можно положить поверх этих файлов (те же имена и раскладка кадров в ряд): игра подхватит. Чтобы увидеть результат на фоне неба и
на тёмном фоне, добавьте ключ --preview <файл.png>.
"""
import math
import os
import random
import sys

from PIL import Image

FRAMES = 8
FLAME_W, FLAME_H = 64, 128
BLOB_W, BLOB_H = 64, 64
OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'despitechernobyl', 'textures', 'fx')


def smoothstep(a, b, x):
    t = max(0.0, min(1.0, (x - a) / (b - a)))
    return t * t * (3.0 - 2.0 * t)


def lerp(a, b, t):
    return a + (b - a) * t


class Noise:
    """Гладкий шум по узлам решётки (value noise) и сумма из трёх октав."""

    def __init__(self, seed):
        self.seed = seed
        self.cache = {}

    def node(self, ix, iy):
        key = (ix, iy)
        v = self.cache.get(key)
        if v is None:
            v = random.Random(ix * 73856093 ^ iy * 19349663 ^ self.seed * 83492791).random()
            self.cache[key] = v
        return v

    def value(self, x, y):
        ix, iy = math.floor(x), math.floor(y)
        fx, fy = x - ix, y - iy
        fx = fx * fx * fx * (fx * (fx * 6 - 15) + 10)
        fy = fy * fy * fy * (fy * (fy * 6 - 15) + 10)
        a = lerp(self.node(ix, iy), self.node(ix + 1, iy), fx)
        b = lerp(self.node(ix, iy + 1), self.node(ix + 1, iy + 1), fx)
        return lerp(a, b, fy)

    def fbm(self, x, y):
        return (self.value(x, y) * 0.55 + self.value(x * 2.1, y * 2.1) * 0.30 + self.value(x * 4.3, y * 4.3) * 0.15)


def ramp(hot):
    """Цвет огня по жару 0..1: красный край, оранжевое тело, жёлтое, бело-жёлтое ядро."""
    stops = [(0.0, (150, 30, 12)), (0.10, (190, 45, 15)), (0.30, (240, 110, 30)), (0.60, (255, 205, 80)), (0.88, (255, 246, 208)), (1.0, (255, 252, 235))]
    hot = max(0.0, min(1.0, hot))
    for i in range(len(stops) - 1):
        a, ca = stops[i]
        b, cb = stops[i + 1]
        if hot <= b:
            t = (hot - a) / (b - a)
            return tuple(int(lerp(ca[k], cb[k], t)) for k in range(3))
    return stops[-1][1]


def tongue_shape(v):
    """Профиль ширины вдоль высоты: у земли точка, максимум около 55% высоты, к кончику сходит на нет (как FryLook.tongueShape)."""
    v = max(0.0, min(1.0, v))
    return math.sin(math.pi * v ** 1.16) ** 0.9


def flame_frame(f):
    n = Noise(1000 + f)
    img = Image.new('RGBA', (FLAME_W, FLAME_H))
    px = img.load()
    for y in range(FLAME_H):
        v = 1.0 - (y + 0.5) / FLAME_H
        for x in range(FLAME_W):
            u = (x + 0.5) / FLAME_W
            hw = 0.42 * tongue_shape(v)
            n1 = n.fbm(u * 3.2 + 0.7 * f, v * 4.2 - 1.1 * f)
            n2 = n.fbm(u * 8.0 - 0.3 * f + 40.0, v * 11.0 - 2.4 * f)
            c = (n1 - 0.5) * 2.0
            e = (n2 - 0.5) * 2.0
            warp = c * 0.17 * (0.25 + 0.75 * v)
            d = abs((u - 0.5) + warp) / max(hw, 1e-3)
            # жёсткий край с «пальцами»: чем выше, тем сильнее шум по краю
            inten = (1.0 - d) * 1.5 + e * 0.55 * (0.25 + 0.75 * v) - 0.10
            top = 1.0 - smoothstep(0.70 + 0.08 * e, 1.0, v + 0.20 * c)  # сходит на нет только у самого кончика
            alpha = smoothstep(0.0, 0.28, inten) * top
            hot = max(0.0, min(1.0, inten)) ** 1.5 * (1.05 - 0.55 * v) * 0.88
            hot += 0.30 * max(0.0, 1.0 - d * 1.8) * (1.0 - v) ** 1.3  # горячая жила вдоль оси внизу
            hot *= 1.0 - 0.75 * smoothstep(0.60, 0.95, v)  # у кончика краснеет (в референсе розовато-красный кончик)
            r, g, b = ramp(hot)
            px[x, y] = (r, g, b, int(255 * max(0.0, min(1.0, alpha)) ** 0.9))
    return img


def blob_frame(f):
    n = Noise(2000 + f)
    img = Image.new('RGBA', (BLOB_W, BLOB_H))
    px = img.load()
    for y in range(BLOB_H):
        v = 1.0 - (y + 0.5) / BLOB_H
        for x in range(BLOB_W):
            u = (x + 0.5) / BLOB_W
            dx = (u - 0.5) * 2.0
            dy = (v - 0.5) * 2.0
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            nn = n.fbm(math.cos(ang) * 1.4 + 0.5 * f + 5.0, math.sin(ang) * 1.4 - 0.9 * f + r * 1.6)
            edge = 0.60 + 0.34 * (nn - 0.5) * 2.0
            inten = 1.0 - r / max(edge, 0.2)
            inten += (n.fbm(u * 6.0 + f + 90.0, v * 6.0 - 1.3 * f) - 0.5) * 0.35
            inten = max(0.0, min(1.0, inten)) ** 0.85
            hot = inten * (1.1 - 0.25 * r)
            rr, gg, bb = ramp(hot)
            a = int(255 * max(0.0, min(1.0, inten * 1.8)) ** 0.9)
            px[x, y] = (rr, gg, bb, a)
    return img


def atlas(maker, w, h):
    out = Image.new('RGBA', (w * FRAMES, h))
    for f in range(FRAMES):
        out.paste(maker(f), (f * w, 0))
    return out


def preview(flame, blob, path):
    """Показывает кадры на фоне неба и на тёмном фоне (увеличение вдвое)."""
    bgs = [(120, 160, 235, 255), (14, 14, 20, 255)]
    pw = FLAME_W * FRAMES * 2
    ph = (FLAME_H + BLOB_H) * 2
    sheet = Image.new('RGBA', (pw, ph * len(bgs)))
    for i, bg in enumerate(bgs):
        back = Image.new('RGBA', (pw, ph), bg)
        fl = flame.resize((flame.width * 2, flame.height * 2), Image.LANCZOS)
        bl = blob.resize((blob.width * 2, blob.height * 2), Image.LANCZOS)
        back.alpha_composite(fl, (0, 0))
        back.alpha_composite(bl, (0, fl.height))
        sheet.paste(back, (0, i * ph))
    sheet.convert('RGB').save(path)


def main():
    flame = atlas(flame_frame, FLAME_W, FLAME_H)
    blob = atlas(blob_frame, BLOB_W, BLOB_H)
    os.makedirs(OUT, exist_ok=True)
    flame.save(os.path.join(OUT, 'fry_flame.png'))
    blob.save(os.path.join(OUT, 'fry_blob.png'))
    print('готово:', os.path.abspath(OUT))
    if '--preview' in sys.argv:
        path = sys.argv[sys.argv.index('--preview') + 1]
        preview(flame, blob, path)
        print('предпросмотр:', path)


if __name__ == '__main__':
    main()
