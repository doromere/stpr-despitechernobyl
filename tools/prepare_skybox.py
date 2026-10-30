#!/usr/bin/env python3
"""Превращает кубические скайбоксы .dds (как у S.T.A.L.K.E.R. / X-Ray) в шесть PNG-граней для игры.

Запуск из корня проекта (нужен Pillow: pip install pillow):
    python tools/prepare_skybox.py                 # все файлы из art/sky/*.dds
    python tools/prepare_skybox.py art/sky/cloudy_3.dds

Что умеет: кубическая карта .dds (флаг CUBEMAP, шесть граней подряд, без mip-уровней), сжатие DXT1, DXT3 и DXT5 (несжатые форматы тоже).
Результат: src/main/resources/assets/despitechernobyl/textures/sky/<имя>_<грань>.png, грани px nx py ny pz nz (порядок граней в .dds: +X -X +Y -Y +Z -Z).
Маленькие карты (например 32x32, это обычно цвет освещения, а не небо) тоже переводятся, но показывать их как небо не нужно.
Исходные .dds лежат в art/sky/ и в репозитории (решение автора).
"""
import glob
import io
import os
import struct
import sys

from PIL import Image

OUT = os.path.join("src", "main", "resources", "assets", "despitechernobyl", "textures", "sky")
FACES = ["px", "nx", "py", "ny", "pz", "nz"]
CUBEMAP_FLAG = 0x200
BLOCK_BYTES = {b"DXT1": 8, b"DXT3": 16, b"DXT5": 16}


def convert(path):
    data = open(path, "rb").read()
    if data[:4] != b"DDS ":
        raise SystemExit("не .dds: " + path)
    height, width = struct.unpack("<II", data[12:20])
    caps2 = struct.unpack("<I", data[112:116])[0]
    if not caps2 & CUBEMAP_FLAG:
        raise SystemExit("это не кубическая карта (нет флага CUBEMAP): " + path)
    fourcc = data[84:88]
    if fourcc not in BLOCK_BYTES:
        raise SystemExit("пока поддерживаются DXT1, DXT3, DXT5; в файле %r: %s" % (fourcc, path))
    face_bytes = (width // 4) * (height // 4) * BLOCK_BYTES[fourcc]
    if len(data) - 128 < 6 * face_bytes:
        raise SystemExit("в файле меньше шести граней или есть mip-уровни: " + path)
    header = bytearray(data[:128])
    header[112:116] = struct.pack("<I", 0)  # одна обычная текстура
    name = os.path.splitext(os.path.basename(path))[0]
    os.makedirs(OUT, exist_ok=True)
    for i, face in enumerate(FACES):
        chunk = data[128 + i * face_bytes:128 + (i + 1) * face_bytes]
        image = Image.open(io.BytesIO(bytes(header) + chunk))
        image.load()
        image.convert("RGB").save(os.path.join(OUT, "%s_%s.png" % (name, face)), optimize=True)
    print("OK %s: %dx%d, 6 граней -> %s" % (name, width, height, OUT))


def main():
    paths = sys.argv[1:] or sorted(glob.glob(os.path.join("art", "sky", "*.dds")))
    if not paths:
        raise SystemExit("нет файлов: положите .dds в art/sky/")
    for p in paths:
        convert(p)


if __name__ == "__main__":
    main()
