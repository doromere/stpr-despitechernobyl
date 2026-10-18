#!/usr/bin/env python3
"""
Генератор временных текстур (32x32) для контейнеров и предметов.

Запуск из корня проекта:   python tools/gen_placeholder_textures.py
Нужен Pillow:              pip install pillow

Это ЗАГЛУШКИ: нарисованы кодом, чтобы в игре сразу было что-то узнаваемое.
Когда нарисуете свою текстуру, просто положите PNG с тем же именем в
src/main/resources/assets/despitechernobyl/textures/{blocks,items}/ - генератор запускать не нужно.
Внимание: повторный запуск ПЕРЕЗАПИШЕТ файлы с теми же именами (ваши правки пропадут).
"""
import os
import random
from PIL import Image, ImageDraw

SIZE = 32
OUT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures")


def clamp(v):
    return max(0, min(255, int(v)))


def shade(color, k):
    return tuple(clamp(c + k) for c in color[:3])


def new_img(color):
    return Image.new("RGBA", (SIZE, SIZE), color + (255,))


def noise(img, amount, seed, vertical=False, horizontal=False):
    """Лёгкая зернистость (с опциональной направленностью волокон)."""
    rnd = random.Random(seed)
    px = img.load()
    col = [rnd.randint(-amount, amount) for _ in range(SIZE)]
    row = [rnd.randint(-amount, amount) for _ in range(SIZE)]
    for y in range(SIZE):
        for x in range(SIZE):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            k = rnd.randint(-amount // 2, amount // 2)
            if vertical:
                k += col[x]
            if horizontal:
                k += row[y]
            px[x, y] = (clamp(r + k), clamp(g + k), clamp(b + k), a)


def frame(img, color, width=2):
    d = ImageDraw.Draw(img)
    for i in range(width):
        d.rectangle([i, i, SIZE - 1 - i, SIZE - 1 - i], outline=color + (255,))


def rivets(img, points, base):
    px = img.load()
    for x, y in points:
        px[x, y] = shade(base, -45) + (255,)
        if x + 1 < SIZE and y + 1 < SIZE:
            px[x + 1, y + 1] = shade(base, 25) + (255,)


def rust(img, seed, count=7):
    rnd = random.Random(seed)
    px = img.load()
    for _ in range(count):
        cx, cy = rnd.randint(2, SIZE - 3), rnd.randint(2, SIZE - 3)
        for _ in range(rnd.randint(5, 14)):
            x, y = cx + rnd.randint(-2, 2), cy + rnd.randint(-2, 3)
            if 0 <= x < SIZE and 0 <= y < SIZE:
                r, g, b, a = px[x, y]
                px[x, y] = (clamp(r * 0.55 + 95), clamp(g * 0.55 + 45), clamp(b * 0.5 + 15), a)


def save(img, kind, name):
    folder = os.path.join(OUT, kind)
    os.makedirs(folder, exist_ok=True)
    img.save(os.path.join(folder, name + ".png"))


# ---------------------------------------------------------------------------- деревянный ящик
WOOD = (150, 106, 56)


def wood_side(seed, front=False):
    img = new_img(WOOD)
    d = ImageDraw.Draw(img)
    # доски
    for i, y in enumerate((2, 10, 18, 26)):
        d.rectangle([2, y, SIZE - 3, y + 6], fill=shade(WOOD, (i % 2) * 9 - 4) + (255,))
        d.line([2, y + 7, SIZE - 3, y + 7], fill=shade(WOOD, -62) + (255,))
    noise(img, 16, seed, horizontal=True)
    d = ImageDraw.Draw(img)
    # рама и диагональная перекладина
    frame(img, shade(WOOD, -50), 2)
    d.line([3, 3, SIZE - 4, SIZE - 4], fill=shade(WOOD, -22) + (255,), width=3)
    d.line([3, 4, SIZE - 4, SIZE - 3], fill=shade(WOOD, -55) + (255,))
    if front:  # прорезь-ручка и трафарет
        d.rectangle([11, 8, 20, 11], fill=shade(WOOD, -80) + (255,))
        d.rectangle([11, 8, 20, 8], fill=shade(WOOD, -35) + (255,))
        d.rectangle([9, 21, 22, 23], fill=(120, 40, 30, 255))
    rivets(img, [(4, 4), (27, 4), (4, 27), (27, 27)], (130, 130, 130))
    return img


def wood_top(seed):
    img = new_img(WOOD)
    d = ImageDraw.Draw(img)
    for i, x in enumerate((2, 10, 18, 26)):
        d.rectangle([x, 2, x + 6, SIZE - 3], fill=shade(WOOD, (i % 2) * 8 - 3) + (255,))
        d.line([x + 7, 2, x + 7, SIZE - 3], fill=shade(WOOD, -62) + (255,))
    noise(img, 16, seed, vertical=True)
    frame(img, shade(WOOD, -50), 2)
    rivets(img, [(4, 4), (27, 4), (4, 27), (27, 27)], (130, 130, 130))
    return img


# ---------------------------------------------------------------------------- металлический шкафчик
METAL = (118, 126, 132)


def locker_side(seed):
    img = new_img(METAL)
    noise(img, 12, seed, vertical=True)
    frame(img, shade(METAL, -48), 2)
    d = ImageDraw.Draw(img)
    d.rectangle([5, 5, SIZE - 6, SIZE - 6], outline=shade(METAL, -25) + (255,))
    rust(img, seed, 6)
    rivets(img, [(4, 4), (27, 4), (4, 27), (27, 27)], METAL)
    return img


def locker_front(seed):
    img = new_img(METAL)
    noise(img, 12, seed, vertical=True)
    d = ImageDraw.Draw(img)
    # две дверцы
    for x0, x1 in ((2, 15), (16, 29)):
        d.rectangle([x0, 2, x1, SIZE - 3], fill=shade(METAL, 4) + (255,), outline=shade(METAL, -50) + (255,))
        d.rectangle([x0 + 2, 4, x1 - 2, SIZE - 5], outline=shade(METAL, -22) + (255,))
        for y in (6, 8, 10, 12):  # вентиляционные прорези
            d.line([x0 + 4, y, x1 - 4, y], fill=shade(METAL, -75) + (255,))
            d.line([x0 + 4, y + 1, x1 - 4, y + 1], fill=shade(METAL, 18) + (255,))
    d.line([15, 2, 15, SIZE - 3], fill=shade(METAL, -70) + (255,))
    # ручки и замок
    d.rectangle([12, 16, 13, 21], fill=(205, 208, 210, 255), outline=(60, 62, 64, 255))
    d.rectangle([18, 16, 19, 21], fill=(205, 208, 210, 255), outline=(60, 62, 64, 255))
    d.ellipse([13, 24, 18, 28], fill=(70, 72, 74, 255), outline=(40, 40, 42, 255))
    d.point([15, 26], fill=(190, 160, 60, 255))
    rust(img, seed + 1, 7)
    frame(img, shade(METAL, -55), 1)
    return img


def locker_top(seed):
    img = new_img(shade(METAL, -8))
    noise(img, 12, seed)
    frame(img, shade(METAL, -55), 2)
    d = ImageDraw.Draw(img)
    d.rectangle([5, 5, SIZE - 6, SIZE - 6], outline=shade(METAL, -30) + (255,))
    rust(img, seed, 5)
    return img


# ---------------------------------------------------------------------------- военный ящик
OLIVE = (84, 94, 58)
STEEL = (96, 100, 102)


def mil_base(seed):
    img = new_img(OLIVE)
    noise(img, 10, seed, horizontal=True)
    d = ImageDraw.Draw(img)
    for y in (9, 22):  # рёбра жёсткости
        d.line([2, y, SIZE - 3, y], fill=shade(OLIVE, -38) + (255,))
        d.line([2, y + 1, SIZE - 3, y + 1], fill=shade(OLIVE, 16) + (255,))
    frame(img, shade(OLIVE, -45), 2)
    # стальные уголки
    for cx, cy in ((0, 0), (SIZE - 7, 0), (0, SIZE - 7), (SIZE - 7, SIZE - 7)):
        d.rectangle([cx, cy, cx + 6, cy + 6], fill=STEEL + (255,), outline=shade(STEEL, -45) + (255,))
        d.point([cx + 3, cy + 3], fill=shade(STEEL, -60) + (255,))
    return img


def mil_side(seed):
    img = mil_base(seed)
    d = ImageDraw.Draw(img)
    rnd = random.Random(seed)
    for row in range(2):  # трафаретные «буквы»
        x = 9
        while x < 24:
            w = rnd.randint(1, 3)
            d.rectangle([x, 13 + row * 4, x + w, 15 + row * 4], fill=(214, 210, 184, 255))
            x += w + 2
    return img


def mil_front(seed):
    img = mil_base(seed)
    d = ImageDraw.Draw(img)
    # защёлки
    for x in (8, 21):
        d.rectangle([x, 4, x + 3, 9], fill=STEEL + (255,), outline=shade(STEEL, -55) + (255,))
        d.point([x + 1, 7], fill=(40, 40, 40, 255))
    # жёлтая маркировка и знак
    d.rectangle([9, 13, 22, 20], outline=(215, 175, 40, 255))
    d.line([11, 15, 20, 15], fill=(215, 175, 40, 255))
    d.line([11, 18, 17, 18], fill=(215, 175, 40, 255))
    d.rectangle([5, 25, 26, 25], fill=(215, 175, 40, 255))
    return img


def mil_top(seed):
    img = new_img(shade(OLIVE, -6))
    noise(img, 10, seed)
    frame(img, shade(OLIVE, -45), 2)
    d = ImageDraw.Draw(img)
    d.rectangle([5, 5, SIZE - 6, SIZE - 6], outline=shade(OLIVE, -30) + (255,))
    d.rectangle([11, 13, 20, 18], fill=shade(OLIVE, -42) + (255,), outline=shade(OLIVE, -64) + (255,))
    for cx, cy in ((0, 0), (SIZE - 7, 0), (0, SIZE - 7), (SIZE - 7, SIZE - 7)):
        d.rectangle([cx, cy, cx + 6, cy + 6], fill=STEEL + (255,), outline=shade(STEEL, -45) + (255,))
    return img


# ---------------------------------------------------------------------------- иконки предметов
def icon():
    return Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))


def outline(img, color=(25, 22, 20, 255)):
    src = img.copy()
    spx, px = src.load(), img.load()
    for y in range(SIZE):
        for x in range(SIZE):
            if spx[x, y][3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < SIZE and 0 <= ny < SIZE and spx[nx, ny][3] > 0:
                        px[x, y] = color
                        break
    return img


def grad_rect(img, box, top, bottom):
    x0, y0, x1, y1 = box
    px = img.load()
    for y in range(y0, y1 + 1):
        t = (y - y0) / max(1, y1 - y0)
        c = tuple(clamp(top[i] + (bottom[i] - top[i]) * t) for i in range(3)) + (255,)
        for x in range(x0, x1 + 1):
            px[x, y] = c


def icon_bandage():
    img = icon()
    d = ImageDraw.Draw(img)
    d.ellipse([5, 9, 24, 28], fill=(232, 228, 214, 255))
    d.ellipse([9, 13, 20, 24], fill=(190, 186, 172, 255))
    d.ellipse([12, 16, 17, 21], fill=(110, 100, 88, 255))
    d.arc([6, 10, 23, 27], 200, 330, fill=(255, 252, 240, 255))
    d.polygon([(20, 22), (28, 27), (27, 30), (18, 26)], fill=(240, 236, 224, 255))
    d.line([(21, 24), (27, 28)], fill=(200, 196, 182, 255))
    d.rectangle([5, 17, 10, 18], fill=(176, 52, 46, 255))
    return outline(img)


def icon_canned_food():
    img = icon()
    d = ImageDraw.Draw(img)
    grad_rect(img, (7, 10, 24, 26), (150, 154, 158), (92, 96, 100))
    grad_rect(img, (7, 14, 24, 22), (196, 74, 40), (150, 44, 28))
    d.line([(7, 14), (24, 14)], fill=(228, 220, 190, 255))
    d.line([(7, 22), (24, 22)], fill=(228, 220, 190, 255))
    d.ellipse([7, 7, 24, 13], fill=(186, 190, 194, 255), outline=(70, 72, 76, 255))
    d.ellipse([10, 8, 21, 12], outline=(130, 134, 138, 255))
    d.ellipse([7, 23, 24, 29], fill=(92, 96, 100, 255))
    d.rectangle([12, 16, 19, 19], fill=(240, 210, 120, 255))
    d.line([(8, 11), (8, 25)], fill=(214, 218, 222, 255))
    return outline(img)


def icon_scrap_metal():
    img = icon()
    d = ImageDraw.Draw(img)
    d.polygon([(4, 20), (14, 10), (24, 14), (22, 24), (8, 27)], fill=(112, 116, 120, 255), outline=(60, 62, 66, 255))
    d.polygon([(11, 17), (20, 12), (27, 19), (21, 26)], fill=(146, 150, 154, 255), outline=(70, 72, 76, 255))
    d.line([(12, 18), (19, 14)], fill=(210, 214, 218, 255))
    d.ellipse([15, 19, 19, 23], fill=(70, 72, 76, 255))
    rust(img, 3, 3)
    return outline(img)


def icon_medkit():
    img = icon()
    d = ImageDraw.Draw(img)
    d.rectangle([11, 4, 20, 8], outline=(60, 60, 62, 255), width=1)
    grad_rect(img, (4, 8, 27, 27), (236, 236, 232), (190, 190, 186))
    d.rectangle([4, 8, 27, 27], outline=(70, 70, 72, 255))
    d.rectangle([14, 11, 17, 24], fill=(200, 38, 38, 255))
    d.rectangle([9, 16, 22, 19], fill=(200, 38, 38, 255))
    d.line([(5, 9), (26, 9)], fill=(255, 255, 255, 255))
    d.rectangle([4, 24, 27, 27], fill=(168, 168, 164, 255), outline=(70, 70, 72, 255))
    return outline(img)


def icon_anti_rad():
    """Автоинъектор с зелёным раствором."""
    img = icon()
    d = ImageDraw.Draw(img)
    d.rectangle([14, 3, 17, 7], fill=(170, 174, 178, 255), outline=(60, 62, 66, 255))  # поршень
    d.rectangle([10, 7, 21, 9], fill=(70, 74, 80, 255), outline=(30, 30, 34, 255))
    grad_rect(img, (11, 10, 20, 24), (200, 232, 210), (120, 190, 140))  # корпус с раствором
    d.rectangle([11, 10, 20, 24], outline=(50, 70, 56, 255))
    d.rectangle([12, 16, 19, 23], fill=(70, 214, 96, 255))  # раствор
    d.line([(13, 11), (13, 22)], fill=(235, 255, 240, 255))  # блик
    d.rectangle([9, 24, 22, 25], fill=(70, 74, 80, 255), outline=(30, 30, 34, 255))
    d.line([(15, 26), (15, 29)], fill=(200, 204, 208, 255))  # игла
    d.line([(16, 26), (16, 29)], fill=(150, 154, 158, 255))
    return outline(img)


def icon_gas_mask_filter():
    img = icon()
    d = ImageDraw.Draw(img)
    grad_rect(img, (8, 9, 23, 25), (110, 124, 84), (62, 74, 48))
    d.ellipse([8, 5, 23, 12], fill=(40, 42, 40, 255), outline=(20, 20, 20, 255))
    d.ellipse([11, 6, 20, 10], fill=(66, 70, 66, 255))
    for y in (14, 18, 22):
        d.line([(8, y), (23, y)], fill=(40, 52, 32, 255))
        d.line([(8, y + 1), (23, y + 1)], fill=(138, 152, 108, 255))
    d.ellipse([8, 22, 23, 28], fill=(62, 74, 48, 255))
    d.rectangle([13, 25, 18, 29], fill=(150, 154, 158, 255), outline=(60, 62, 64, 255))
    return outline(img)


def icon_microchip():
    img = icon()
    d = ImageDraw.Draw(img)
    for i in range(4):
        y = 8 + i * 4
        d.rectangle([3, y, 7, y + 1], fill=(214, 178, 70, 255))
        d.rectangle([24, y, 28, y + 1], fill=(214, 178, 70, 255))
        x = 9 + i * 4
        d.rectangle([x, 3, x + 1, 7], fill=(214, 178, 70, 255))
        d.rectangle([x, 24, x + 1, 28], fill=(214, 178, 70, 255))
    grad_rect(img, (7, 7, 24, 24), (50, 150, 100), (26, 100, 66))
    d.rectangle([7, 7, 24, 24], outline=(14, 60, 40, 255))
    d.rectangle([11, 11, 20, 20], fill=(30, 32, 36, 255), outline=(10, 10, 12, 255))
    d.point([12, 12], fill=(210, 210, 214, 255))
    d.line([(11, 22), (20, 22)], fill=(110, 220, 170, 255))
    d.line([(9, 9), (9, 14)], fill=(110, 220, 170, 255))
    return outline(img)


def icon_classified_documents():
    img = icon()
    d = ImageDraw.Draw(img)
    d.polygon([(6, 8), (21, 5), (27, 24), (11, 27)], fill=(236, 232, 214, 255), outline=(90, 84, 70, 255))
    grad_rect(img, (4, 10, 24, 28), (212, 184, 118), (172, 140, 82))
    d.rectangle([4, 10, 24, 28], outline=(86, 66, 34, 255))
    d.rectangle([4, 10, 11, 12], fill=(186, 156, 94, 255), outline=(86, 66, 34, 255))
    d.rectangle([7, 16, 21, 21], fill=(196, 42, 36, 255))
    d.line([(8, 18), (20, 18)], fill=(250, 214, 208, 255))
    d.line([(7, 24), (17, 24)], fill=(120, 96, 52, 255))
    return outline(img)


def icon_suit(base_top, base_bottom, accent):
    img = icon()
    d = ImageDraw.Draw(img)
    d.polygon([(8, 4), (12, 4), (16, 8), (20, 4), (24, 4), (27, 9), (27, 28), (5, 28), (5, 9)], fill=base_top)
    grad_rect(img, (6, 10, 26, 27), base_top[:3], base_bottom)
    d.rectangle([6, 10, 26, 27], outline=(30, 32, 30, 255))
    d.line([(16, 8), (16, 27)], fill=(30, 32, 30, 255))
    for y in (15, 20, 25):
        d.line([(7, y), (25, y)], fill=accent)
    d.rectangle([8, 4, 11, 8], fill=(60, 64, 58, 255))
    d.rectangle([21, 4, 24, 8], fill=(60, 64, 58, 255))
    return outline(img)


def icon_backpack(top, bottom):
    img = icon()
    d = ImageDraw.Draw(img)
    d.rectangle([12, 3, 19, 7], outline=(40, 38, 34, 255), width=1)
    grad_rect(img, (7, 7, 24, 28), top, bottom)
    d.rectangle([7, 7, 24, 28], outline=(34, 32, 28, 255))
    d.rectangle([10, 17, 21, 25], outline=(34, 32, 28, 255), fill=tuple(clamp(c - 14) for c in bottom) + (255,))
    d.line([(7, 13), (24, 13)], fill=(34, 32, 28, 255))
    d.rectangle([14, 19, 17, 22], fill=(190, 170, 90, 255))
    return outline(img)


def icon_artifact_container():
    img = icon()
    d = ImageDraw.Draw(img)
    grad_rect(img, (6, 9, 25, 27), (120, 124, 130), (70, 74, 80))
    d.rectangle([6, 9, 25, 27], outline=(26, 28, 32, 255))
    d.rectangle([9, 5, 22, 9], fill=(90, 94, 100, 255), outline=(26, 28, 32, 255))
    d.ellipse([12, 14, 19, 21], fill=(40, 200, 120, 255), outline=(16, 80, 50, 255))
    d.point([14, 16], fill=(210, 255, 230, 255))
    d.rectangle([8, 24, 23, 26], fill=(54, 58, 62, 255))
    return outline(img)


def icon_nvg():
    img = icon()
    d = ImageDraw.Draw(img)
    grad_rect(img, (4, 12, 27, 24), (74, 80, 72), (40, 44, 40))
    d.rectangle([4, 12, 27, 24], outline=(20, 22, 20, 255))
    for cx in (10, 21):
        d.ellipse([cx - 5, 9, cx + 5, 21], fill=(30, 34, 30, 255), outline=(14, 16, 14, 255))
        d.ellipse([cx - 3, 11, cx + 3, 17], fill=(60, 200, 90, 255))
        d.point([cx - 1, 12], fill=(220, 255, 230, 255))
    d.rectangle([14, 11, 17, 14], fill=(54, 58, 52, 255))
    return outline(img)


def icon_detector():
    img = icon()
    d = ImageDraw.Draw(img)
    grad_rect(img, (9, 6, 22, 27), (92, 96, 96), (56, 60, 60))
    d.rectangle([9, 6, 22, 27], outline=(22, 24, 24, 255))
    d.rectangle([11, 8, 20, 15], fill=(30, 70, 50, 255), outline=(10, 30, 20, 255))
    d.line([(12, 12), (15, 10), (17, 13), (19, 9)], fill=(110, 240, 160, 255))
    d.ellipse([12, 18, 15, 21], fill=(200, 60, 50, 255))
    d.ellipse([17, 18, 20, 21], fill=(210, 190, 60, 255))
    d.line([(16, 6), (16, 2)], fill=(150, 154, 158, 255), width=2)
    return outline(img)


def icon_module_plate():
    img = icon()
    d = ImageDraw.Draw(img)
    d.polygon([(16, 3), (26, 8), (26, 18), (16, 29), (6, 18), (6, 8)], fill=(110, 116, 122, 255), outline=(26, 28, 32, 255))
    d.polygon([(16, 7), (22, 10), (22, 17), (16, 24), (10, 17), (10, 10)], fill=(150, 158, 166, 255))
    d.ellipse([13, 11, 19, 17], fill=(230, 200, 60, 255), outline=(110, 90, 20, 255))
    return outline(img)


def icon_titanium_mesh():
    img = icon()
    d = ImageDraw.Draw(img)
    grad_rect(img, (5, 5, 26, 26), (176, 182, 190), (120, 126, 134))
    d.rectangle([5, 5, 26, 26], outline=(40, 44, 50, 255))
    for i in range(7, 26, 4):
        d.line([(i, 5), (5, i)], fill=(70, 76, 84, 255))
        d.line([(i, 26), (26, i)], fill=(70, 76, 84, 255))
        d.line([(5, 31 - i), (31 - i, 5)], fill=(210, 216, 224, 255))
    return outline(img)


def icon_radiation_zone():
    img = Image.new("RGBA", (SIZE, SIZE), (30, 34, 30, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, SIZE - 1, SIZE - 1], outline=(70, 160, 70, 255))
    cx, cy, r = SIZE // 2, SIZE // 2, 12
    for start in (-90 + 30, 30 + 30 - 120 + 120, 150 + 30):
        d.pieslice([cx - r, cy - r, cx + r, cy + r], start, start + 60, fill=(230, 210, 50, 255))
    d.ellipse([cx - 3, cy - 3, cx + 3, cy + 3], fill=(30, 34, 30, 255))
    d.ellipse([cx - 2, cy - 2, cx + 2, cy + 2], fill=(230, 210, 50, 255))
    return img


def main():
    save(wood_side(1), "blocks", "wooden_crate_side")
    save(wood_side(2, front=True), "blocks", "wooden_crate_front")
    save(wood_top(3), "blocks", "wooden_crate_top")
    save(locker_side(4), "blocks", "metal_locker_side")
    save(locker_front(5), "blocks", "metal_locker_front")
    save(locker_top(6), "blocks", "metal_locker_top")
    save(mil_side(7), "blocks", "military_crate_side")
    save(mil_front(8), "blocks", "military_crate_front")
    save(mil_top(9), "blocks", "military_crate_top")
    save(icon_bandage(), "items", "bandage")
    save(icon_canned_food(), "items", "canned_food")
    save(icon_scrap_metal(), "items", "scrap_metal")
    save(icon_medkit(), "items", "medkit")
    save(icon_anti_rad(), "items", "anti_rad")
    save(icon_gas_mask_filter(), "items", "gas_mask_filter")
    save(icon_microchip(), "items", "microchip")
    save(icon_classified_documents(), "items", "classified_documents")
    save(icon_suit((92, 108, 78, 255), (60, 72, 50), (140, 156, 110, 255)), "items", "suit_stalker")
    save(icon_suit((200, 190, 60, 255), (150, 140, 40), (60, 60, 40, 255)), "items", "suit_hazmat")
    save(icon_backpack((104, 112, 84), (70, 78, 56)), "items", "backpack_small")
    save(icon_backpack((86, 88, 96), (54, 56, 64)), "items", "backpack_large")
    save(icon_artifact_container(), "items", "artifact_container")
    save(icon_nvg(), "items", "nvg_pn14")
    save(icon_detector(), "items", "detector_echo")
    save(icon_module_plate(), "items", "module_rad_plate")
    save(icon_titanium_mesh(), "items", "module_titanium_mesh")
    save(icon_radiation_zone(), "blocks", "radiation_zone")
    print("OK: текстуры записаны в", OUT)


if __name__ == "__main__":
    import sys
    if sys.argv[1:] == ["anti_rad"]:  # только новая иконка, остальные файлы (возможно, ваши) не трогаем
        save(icon_anti_rad(), "items", "anti_rad")
    else:
        main()
