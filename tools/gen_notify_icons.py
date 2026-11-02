#!/usr/bin/env python3
"""Значки для окна сообщений (уведомления): info, warning, emission, trade, friend, squad. 256x256, белое на прозрачном
(цвет задаёт игра: в окне значок тёмный на белом блоке). Значок опасности это готовый `radiation_trefoil.png`.
Форма рисуется в четырёхкратном размере и сжимается: края гладкие.
Запуск из корня репозитория: python tools/gen_notify_icons.py
"""
import os
from PIL import Image, ImageDraw

OUT_DIR = "src/main/resources/assets/despitechernobyl/textures/gui/notify"
SIZE = 256
K = 4


def new():
    img = Image.new("L", (SIZE * K, SIZE * K), 0)
    return img, ImageDraw.Draw(img)


def s(*v):
    return [x * K for x in v]


def save(img, name):
    mask = img.resize((SIZE, SIZE), Image.LANCZOS)
    out = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0))
    out.putalpha(mask)
    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, name + ".png")
    out.save(path)
    print("OK:", path)


def person(d, cx, head_cy, head_r, body_top, body_w, body_h, fill=255):
    d.ellipse(s(cx - head_r, head_cy - head_r, cx + head_r, head_cy + head_r), fill=fill)
    d.ellipse(s(cx - body_w / 2, body_top, cx + body_w / 2, body_top + body_h), fill=fill)


# info: кольцо с буквой i
img, d = new()
d.ellipse(s(16, 16, 240, 240), fill=255)
d.ellipse(s(38, 38, 218, 218), fill=0)
d.ellipse(s(112, 66, 144, 98), fill=255)
d.rounded_rectangle(s(113, 114, 143, 192), radius=10 * K, fill=255)
save(img, "info")

# warning: треугольник с восклицательным знаком (знак вырезан)
img, d = new()
d.polygon(s(128, 20, 240, 220, 16, 220), fill=255)
d.rounded_rectangle(s(113, 88, 143, 164), radius=10 * K, fill=0)
d.ellipse(s(112, 180, 144, 212), fill=0)
save(img, "warning")

# emission: молния
img, d = new()
d.polygon(s(156, 10, 64, 146, 116, 146, 92, 246, 194, 100, 142, 100), fill=255)
save(img, "emission")

# trade: две встречные стрелки
img, d = new()
d.rectangle(s(24, 80, 170, 112), fill=255)
d.polygon(s(166, 54, 232, 96, 166, 138), fill=255)
d.rectangle(s(86, 144, 232, 176), fill=255)
d.polygon(s(90, 118, 24, 160, 90, 202), fill=255)
save(img, "trade")

# friend: человек и плюс
img, d = new()
person(d, 100, 84, 42, 140, 156, 190)
d.rectangle(s(196, 78, 216, 148), fill=255)
d.rectangle(s(171, 103, 241, 123), fill=255)
save(img, "friend")

# squad: три человека, средний впереди
img, d = new()
person(d, 44, 104, 26, 140, 88, 130)
person(d, 212, 104, 26, 140, 88, 130)
# вокруг среднего оставляем зазор, чтобы силуэты не слипались
d.ellipse(s(128 - 46, 56 - 46, 128 + 46, 56 + 46), fill=0)
d.ellipse(s(128 - 84, 120, 128 + 84, 120 + 190), fill=0)
person(d, 128, 74, 38, 126, 152, 190)
save(img, "squad")
