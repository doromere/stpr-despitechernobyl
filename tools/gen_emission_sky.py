#!/usr/bin/env python3
"""Делает небо выброса (заглушку) для своего неба: textures/sky/emission_<px|nx|py|ny|pz|nz>.png.
Это временное небо по мотивам вашего референса (S.T.A.L.K.E.R. 2): тёмно-синее грозовое небо, оранжевое зарево над горизонтом с одной стороны,
тёмные тучи и тонкие светящиеся ленты высоко над головой. Всё считается по направлению взгляда, поэтому грани сходятся без швов.
Когда будет настоящее небо выброса, положите его .dds в art/sky/emission.dds и запустите python tools/prepare_skybox.py: файлы заменятся
(имя `emission` игра берёт для выброса из настройки sky.emissionName).
Запуск из корня репозитория: python tools/gen_emission_sky.py [размер грани, по умолчанию 512]  (нужны numpy и Pillow)
"""
import os
import sys

import numpy as np
from PIL import Image

OUT_DIR = "src/main/resources/assets/despitechernobyl/textures/sky"
FACES = ["px", "nx", "py", "ny", "pz", "nz"]
GLOW_AZIMUTH = np.radians(35.0)  # в какой стороне горизонт горит сильнее всего


def direction(face, sc, tc):
    """Те же формулы, что у SkySphere.direction (кубическая карта OpenGL): (sc, tc) -> направление."""
    one = np.ones_like(sc)
    if face == 0:
        return np.stack([one, -tc, -sc], axis=-1)
    if face == 1:
        return np.stack([-one, -tc, sc], axis=-1)
    if face == 2:
        return np.stack([sc, one, tc], axis=-1)
    if face == 3:
        return np.stack([sc, -one, -tc], axis=-1)
    if face == 4:
        return np.stack([sc, -tc, one], axis=-1)
    return np.stack([-sc, -tc, -one], axis=-1)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def lerp(a, b, t):
    return a + (b - a) * t[..., None]


def rnd(ix, iy, iz, seed):
    n = ix * 127.1 + iy * 311.7 + iz * 74.7 + seed * 19.19
    s = np.sin(n) * 43758.5453
    return s - np.floor(s)


def value_noise(p, seed):
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    ix, iy, iz = np.floor(x), np.floor(y), np.floor(z)
    fx, fy, fz = x - ix, y - iy, z - iz
    fx, fy, fz = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy), fz * fz * (3 - 2 * fz)
    out = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (fx if dx else 1 - fx) * (fy if dy else 1 - fy) * (fz if dz else 1 - fz)
                out = out + w * rnd(ix + dx, iy + dy, iz + dz, seed)
    return out


def fbm(p, seed, octaves=5):
    total, amp, freq, norm = 0.0, 0.5, 1.0, 0.0
    for o in range(octaves):
        total = total + amp * value_noise(p * freq, seed + o * 7)
        norm += amp
        amp *= 0.5
        freq *= 2.03
    return total / norm


def sky_color(d):
    n = np.linalg.norm(d, axis=-1, keepdims=True)
    d = d / n
    y = d[..., 1]
    az = np.arctan2(d[..., 2], d[..., 0])
    sector = 0.5 + 0.5 * np.cos(az - GLOW_AZIMUTH)

    zenith = np.array([0.05, 0.07, 0.15])
    mid = np.array([0.20, 0.14, 0.25])
    ground_top = np.array([0.075, 0.05, 0.045])
    ground_low = np.array([0.03, 0.025, 0.025])
    up = lerp(np.broadcast_to(mid, d.shape), np.broadcast_to(zenith, d.shape), smooth(0.02, 0.85, y))
    down = lerp(np.broadcast_to(ground_top, d.shape), np.broadcast_to(ground_low, d.shape), smooth(0.0, 0.9, -y))
    col = np.where((y >= 0.0)[..., None], up, down)

    # тучи: полосами вдоль горизонта (по вертикали сжаты), тёмные, у горизонта подсвечены зарёвом
    horizon = np.exp(-(y / 0.20) ** 2)
    cloud_p = np.stack([d[..., 0] * 3.2, d[..., 1] * 7.5, d[..., 2] * 3.2], axis=-1)
    cloud = smooth(0.42, 0.78, fbm(cloud_p, 3))
    glow = horizon * (0.20 + 0.80 * sector ** 2)
    col = col * (1.0 - 0.60 * cloud[..., None] * smooth(-0.1, 0.5, y)[..., None])
    col = col + (glow * (1.0 - 0.55 * cloud))[..., None] * np.array([1.0, 0.42, 0.08]) * 1.15
    col = col + (glow * cloud * 0.55)[..., None] * np.array([1.0, 0.55, 0.15])  # светящиеся края туч над зарёвом

    # светящиеся ленты высоко над головой: линии, где гладкий шум проходит через 0.5
    warp = fbm(d * 2.0 + 11.0, 40) * 0.8
    r = fbm(np.stack([d[..., 0] * 2.1 + warp, d[..., 1] * 2.1, d[..., 2] * 2.1 - warp], axis=-1), 21, 4)
    ribbon = np.exp(-((r - 0.5) / 0.034) ** 2) * smooth(0.03, 0.40, y) * (0.55 + 0.45 * sector)
    col = col + ribbon[..., None] * np.array([1.0, 0.66, 0.24]) * 0.85
    return np.clip(col, 0.0, 1.0)


def main():
    size = int(sys.argv[1]) if len(sys.argv) > 1 else 512
    os.makedirs(OUT_DIR, exist_ok=True)
    idx = (np.arange(size) + 0.5) / size * 2.0 - 1.0
    sc, tc = np.meshgrid(idx, idx)  # строка = tc (сверху вниз), столбец = sc
    faces = {}
    for f, name in enumerate(FACES):
        rgb = sky_color(direction(f, sc, tc))
        img = Image.fromarray((rgb * 255.0 + 0.5).astype("uint8"), "RGB")
        path = os.path.join(OUT_DIR, "emission_%s.png" % name)
        img.save(path)
        faces[name] = img
        print("OK:", path)
    # крест для просмотра рядом с файлами не кладём; при желании: python tools/gen_emission_sky.py 256 и склейте грани сами


if __name__ == "__main__":
    main()
