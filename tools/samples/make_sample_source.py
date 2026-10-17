#!/usr/bin/env python3
"""
Создаёт пример «как из Blender»: ammo_crate_source.obj/.mtl/.png (центр модели в нуле, четырёхугольники, UV,
в .mtl абсолютный путь к текстуре). Нужен только для проверки конвейера: tools/prepare_obj.py.
Запуск: python tools/samples/make_sample_source.py   (нужен Pillow)
"""
import os
import random
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
verts, uvs, normals, faces = [], [], [], []

# Области текстуры 64x64 в координатах OBJ (v вверх): (u0, v0, u1, v1)
SIDE = (0.0, 0.5, 0.5, 1.0)    # доски (левая верхняя четверть картинки)
FRONT = (0.5, 0.5, 1.0, 1.0)   # лицо с замком (правая верхняя)
TOP = (0.0, 0.0, 0.5, 0.5)     # крышка (левая нижняя)
METAL = (0.5, 0.0, 1.0, 0.5)   # металл (правая нижняя)


def add_quad(p, n, region):
    base = len(verts)
    verts.extend(p)
    normals.append(n)
    ni = len(normals)
    u0, v0, u1, v1 = region
    uv = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
    ub = len(uvs)
    uvs.extend(uv)
    faces.append([(base + i + 1, ub + i + 1, ni) for i in range(4)])


def box(x0, y0, z0, x1, y1, z1, side, front, top):
    # Лицо модели смотрит на +z (так Blender «видит» перед при экспорте по умолчанию).
    add_quad([(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], (0, 0, 1), front)      # +z
    add_quad([(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)], (0, 0, -1), side)      # -z
    add_quad([(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)], (1, 0, 0), side)       # +x
    add_quad([(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], (-1, 0, 0), side)      # -x
    add_quad([(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)], (0, 1, 0), top)        # +y
    add_quad([(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)], (0, -1, 0), top)       # -y


# Ящик с центром в нуле: ширина 0.8, высота 0.45, глубина 0.5 (модель специально не прижата к полу)
box(-0.40, -0.20, -0.25, 0.40, 0.17, 0.25, SIDE, FRONT, TOP)     # корпус
box(-0.42, 0.17, -0.27, 0.42, 0.25, 0.27, SIDE, FRONT, TOP)      # крышка
box(-0.47, -0.02, -0.07, -0.40, 0.10, 0.07, METAL, METAL, METAL) # ручка слева
box(0.40, -0.02, -0.07, 0.47, 0.10, 0.07, METAL, METAL, METAL)   # ручка справа
for fx in (-0.34, 0.30):
    for fz in (-0.20, 0.16):
        box(fx, -0.25, fz, fx + 0.04, -0.20, fz + 0.04, METAL, METAL, METAL)  # ножки

with open(os.path.join(HERE, "ammo_crate_source.obj"), "w", newline="\n") as f:
    f.write("# sample exported like Blender (Y up, -Z forward)\nmtllib ammo_crate_source.mtl\no AmmoCrate\n")
    for v in verts:
        f.write("v %.4f %.4f %.4f\n" % v)
    for t in uvs:
        f.write("vt %.4f %.4f\n" % t)
    for n in normals:
        f.write("vn %.4f %.4f %.4f\n" % n)
    f.write("usemtl Crate\ns off\n")
    for face in faces:
        f.write("f " + " ".join("%d/%d/%d" % c for c in face) + "\n")
with open(os.path.join(HERE, "ammo_crate_source.mtl"), "w", newline="\n") as f:
    f.write("newmtl Crate\nKd 0.8 0.8 0.8\nmap_Kd C:\\Users\\artist\\textures\\ammo_crate_source.png\n")

# --- текстура 64x64 ---
img = Image.new("RGB", (64, 64))
d = ImageDraw.Draw(img)
rnd = random.Random(5)


def noisy(box_, base, amount=14):
    x0, y0, x1, y1 = box_
    for y in range(y0, y1):
        for x in range(x0, x1):
            k = rnd.randint(-amount, amount)
            d.point((x, y), tuple(max(0, min(255, c + k)) for c in base))


wood = (146, 104, 58)
noisy((0, 0, 32, 32), wood)           # SIDE (картинка: верхняя левая)
for y in (7, 15, 23):
    d.line([0, y, 31, y], fill=(88, 58, 30))
d.rectangle([0, 0, 31, 31], outline=(104, 70, 36))
noisy((32, 0, 64, 32), wood)          # FRONT
for y in (7, 15, 23):
    d.line([32, y, 63, y], fill=(88, 58, 30))
d.rectangle([32, 0, 63, 31], outline=(104, 70, 36))
d.rectangle([44, 12, 51, 19], fill=(94, 98, 102), outline=(40, 42, 44))   # замок
d.rectangle([46, 15, 49, 18], fill=(210, 176, 60))
noisy((0, 32, 32, 64), (130, 92, 50)) # TOP
d.rectangle([0, 32, 31, 63], outline=(98, 66, 34))
noisy((32, 32, 64, 64), (96, 100, 104), 10)  # METAL
d.rectangle([32, 32, 63, 63], outline=(60, 62, 66))
img.save(os.path.join(HERE, "ammo_crate_source.png"))
print("sample written to", HERE, "verts", len(verts), "faces", len(faces))
