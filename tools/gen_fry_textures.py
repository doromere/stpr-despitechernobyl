#!/usr/bin/env python3
"""
Рисует текстуры пламени для аномалии «Жарка»: textures/fx/fry_flame.png и textures/fx/fry_spark.png.

  fry_flame.png  16 кадров по 128x192 (сетка 4x4, 512x768): жизнь одного клуба пламени от вспышки до растворения. Первый кадр это горячая
                 яркая завязь, к середине клуб вытягивается вверх и рвётся на волокна, в конце тонкие красные клочья тают (последний кадр
                 почти прозрачный). Игра рисует в столбе десятки таких клубов вразнобой, каждый проигрывает кадры по своему возрасту, поэтому
                 в сумме получается текучий поток огня, а не одна картинка.
  fry_spark.png  мягкая светящаяся точка 64x64: искры и угольки.

Как нарисовано. Каждый кадр это маленький объёмный рендер: плотность клуба строится из шума Перлина (изогнутого «вихревым» шумом, растянутого
вдоль потока, с прокруткой вверх по возрасту), температура даёт цвет чёрного тела (красный → оранжевый → жёлтый → белый), свет копится вдоль луча
зрения с поглощением сажей. Яркость считается в линейном HDR и сжимается плёнкой (1 - exp), поэтому горячие места белеют сами, как на фото.
Картинки хранятся с «предумноженной» прозрачностью: цвет уже умножен на непрозрачность, а яркие места могут светиться почти без закрытия фона
(игра рисует их смешиванием «один, один минус прозрачность»). Картинка с обычной прозрачностью тоже подойдёт, но края будут ярче.

Запуск (нужны Pillow и numpy: pip install pillow numpy), из корня репозитория:
    python tools/gen_fry_textures.py
Ключи: --preview файл.png (кадры на небе и на тёмном фоне, плюс «столб» из кадров), --out папка (куда писать вместо ресурсов игры),
--frames N (рисовать только первые N кадров, для быстрых проб). Свою рисовку можно положить поверх файлов (те же имена и раскладка 4x4):
игра подхватит после перезапуска.
"""
import argparse
import math
import os

import numpy as np
from PIL import Image

FRAMES = 16
COLS, ROWS = 4, 4
FW, FH = 128, 192
SPARK = 64
OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'despitechernobyl', 'textures', 'fx')


# ---------- шум Перлина (3D, сразу по массивам)

def _hash(ix, iy, iz, seed):
    h = (ix.astype(np.uint64) * np.uint64(73856093)) ^ (iy.astype(np.uint64) * np.uint64(19349663)) \
        ^ (iz.astype(np.uint64) * np.uint64(83492791)) ^ np.uint64((seed * 2654435761) & 0xFFFFFFFF)
    h ^= h >> np.uint64(13)
    h = (h * np.uint64(1274126177)) & np.uint64(0xFFFFFFFF)
    h ^= h >> np.uint64(16)
    return (h & np.uint64(15)).astype(np.int64)


def _grad(h, x, y, z):
    u = np.where(h < 8, x, y)
    v = np.where(h < 4, y, np.where((h == 12) | (h == 14), x, z))
    return np.where((h & 1) == 0, u, -u) + np.where((h & 2) == 0, v, -v)


def _fade(t):
    return t * t * t * (t * (t * 6.0 - 15.0) + 10.0)


def perlin3(x, y, z, seed=0):
    xf0, yf0, zf0 = np.floor(x), np.floor(y), np.floor(z)
    xf, yf, zf = x - xf0, y - yf0, z - zf0
    xi, yi, zi = xf0.astype(np.int64), yf0.astype(np.int64), zf0.astype(np.int64)
    u, v, w = _fade(xf), _fade(yf), _fade(zf)

    def g(dx, dy, dz):
        return _grad(_hash(xi + dx, yi + dy, zi + dz, seed), xf - dx, yf - dy, zf - dz)

    x00 = g(0, 0, 0) + u * (g(1, 0, 0) - g(0, 0, 0))
    x10 = g(0, 1, 0) + u * (g(1, 1, 0) - g(0, 1, 0))
    x01 = g(0, 0, 1) + u * (g(1, 0, 1) - g(0, 0, 1))
    x11 = g(0, 1, 1) + u * (g(1, 1, 1) - g(0, 1, 1))
    y0 = x00 + v * (x10 - x00)
    y1 = x01 + v * (x11 - x01)
    return y0 + w * (y1 - y0)


def fbm3(x, y, z, octaves, seed=0, gain=0.52):
    total = 0.0
    amp = 1.0
    norm = 0.0
    f = 1.0
    for o in range(octaves):
        total = total + amp * perlin3(x * f, y * f, z * f, seed + o * 31)
        norm += amp
        amp *= gain
        f *= 2.03
    return total / norm


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


# ---------- цвет огня

# температура (условные единицы) -> линейный цвет излучения (красный → оранжевый → жёлтый → почти белый)
STOPS_T = np.array([0.00, 0.20, 0.40, 0.60, 0.80, 1.00, 1.30])
STOPS_C = np.array([
    [0.03, 0.002, 0.000],
    [0.30, 0.020, 0.001],
    [0.80, 0.070, 0.004],
    [1.00, 0.200, 0.010],
    [1.00, 0.400, 0.040],
    [1.00, 0.620, 0.140],
    [1.00, 0.850, 0.420],
])


def flame_color(t):
    """Линейный цвет излучения по температуре (массив любой формы -> массив с лишней осью цвета)."""
    t = np.clip(t, 0.0, 1.3)
    return np.stack([np.interp(t, STOPS_T, STOPS_C[:, k]) for k in range(3)], axis=-1)


def film(e):
    """Плёнка: линейная яркость в 0..1, горячее белеет, края не обрезаются."""
    return 1.0 - np.exp(-e)


def srgb(c):
    return np.clip(c, 0.0, 1.0) ** (1.0 / 2.2)


# ---------- кадр жизни клуба

def puff_frame(a, variant=0, w=FW, h=FH, nz=12):
    """
    Один кадр: возраст клуба a от 0 (вспышка) до 1 (растворился). Возвращает массив h x w x 4, цвет предумножен на прозрачность.
    Координаты в полуширинах кадра: x от -1 до 1, y от -1.5 до 1.5 (вверх), z вглубь.
    """
    seed = 17 + variant * 5
    xs = (np.arange(w) + 0.5 - w / 2.0) / (w / 2.0)
    ys = (h / 2.0 - (np.arange(h) + 0.5)) / (w / 2.0)
    X, Y = np.meshgrid(xs, ys)

    rw = 0.52 + 0.30 * math.sqrt(a)           # полуширина тела клуба растёт
    rh = 0.70 + 0.60 * a ** 0.8                # тело вытягивается вверх
    cy = -0.36 + 0.50 * a                      # центр тела внутри кадра ползёт вверх
    cool = 1.0 - 0.66 * a                      # газ остывает (но остаётся красно-оранжевым: днём на ярком небе нужен огонь, а не тёмный дым)
    dissolve = 0.02 + 0.46 * a ** 1.15         # порог: чем старше, тем сильнее рвётся на волокна
    scroll = a * 1.9                           # узор шума течёт вверх вместе с газом
    life = smoothstep(0.0, 0.16, 1.0 - a)      # последние кадры уходят в прозрачность

    energy = np.zeros((h, w, 3))
    trans = np.ones((h, w))
    dz = 1.7 / nz
    eps = 0.04
    for k in range(nz):
        z = -0.85 + (k + 0.5) * dz

        # вихревой шум: смещение без сжатия, даёт завитки как у настоящего газа
        def psi(px, py):
            return fbm3(px * 1.15, py * 0.80 - scroll * 0.7, z * 1.15 + 5.1, 3, seed + 1)

        dpx = (psi(X + eps, Y) - psi(X - eps, Y)) / (2.0 * eps)
        dpy = (psi(X, Y + eps) - psi(X, Y - eps)) / (2.0 * eps)
        amp = 0.17 + 0.22 * a
        height = np.clip((Y - (cy - rh)) / (2.0 * rh), 0.0, 1.0)
        qx = X + dpy * amp * (0.45 + height)
        qy = Y - dpx * amp * 0.9
        # форма: вытянутая «капля» острием вверх (выше уже), края рвёт шум; вдали от тела шум слабеет (нет «пыли» по кадру)
        taper = 1.0 + 0.9 * np.clip((qy - cy) / rh, 0.0, 1.2) ** 1.6
        d = np.sqrt((qx * taper / rw) ** 2 + (z * taper / rw) ** 2 + ((qy - cy) / rh) ** 2)
        env = np.clip(1.0 - d, 0.0, 1.0)
        near = smoothstep(1.55, 0.75, d)
        n1 = fbm3(qx * 2.3, qy * 0.70 - scroll * 1.1, z * 2.3 + 3.7, 4, seed + 2)   # длинные волокна вдоль потока
        n2 = fbm3(qx * 6.0, qy * 1.8 - scroll * 2.1, z * 6.0 + 9.1, 3, seed + 3)    # мелкая рябь
        n3 = fbm3(qx * 3.1, qy * 0.65 - scroll * 1.4, z * 3.1 + 1.3, 3, seed + 4)
        ridge = (1.0 - np.abs(n3) * 2.2).clip(0.0, 1.0) ** 2                          # тонкие светящиеся жилы
        field = env * 1.55 + near * (0.72 * n1 + 0.30 * n2 + 0.30 * ridge - 0.10) - dissolve
        rho = smoothstep(0.0, 0.60, field) * life
        core = np.clip(1.0 - d * 1.05, 0.0, 1.0)
        temp = cool * (0.28 + 1.00 * core ** 0.80) * (0.82 + 0.70 * n1 + 0.25 * ridge) + 0.12 * (1.0 - height) * cool
        emit = rho * np.clip(temp, 0.0, 1.5) ** 3.0 * 3.0
        energy += (trans * emit * dz)[..., None] * flame_color(temp) * 6.5
        trans = trans * np.exp(-1.9 * rho * dz)

    rgb = srgb(film(energy * 1.0))
    alpha = 1.0 - trans
    lum = rgb[..., 0] * 0.3 + rgb[..., 1] * 0.55 + rgb[..., 2] * 0.15
    alpha = np.clip(alpha * 0.85 + 0.35 * lum, 0.0, 1.0)
    window = smoothstep(1.0, 0.86, np.abs(X)) * smoothstep(1.5, 1.28, np.abs(Y))
    rgb = rgb * window[..., None]
    alpha = alpha * window
    return np.concatenate([rgb, alpha[..., None]], axis=-1)


def spark_image(size=SPARK):
    xs = (np.arange(size) + 0.5 - size / 2.0) / (size / 2.0)
    X, Y = np.meshgrid(xs, xs)
    r = np.sqrt(X * X + Y * Y)
    k = np.clip(1.0 - r, 0.0, 1.0)
    prof = (k * k * (3.0 - 2.0 * k)) ** 1.4   # мягкий спад без «шапки»: у большого сияния нет видимых колец
    core = np.clip(1.0 - r * 2.2, 0.0, 1.0) ** 2
    rgb = np.stack([prof * 0.95 + core * 0.05, prof * 0.62 + core * 0.30, prof * 0.22 + core * 0.35], axis=-1)
    alpha = prof * 0.55
    return np.concatenate([rgb * 0.9, alpha[..., None]], axis=-1)


# ---------- сборка и предпросмотр

def to_image(arr):
    return Image.fromarray((np.clip(arr, 0.0, 1.0) * 255.0 + 0.5).astype(np.uint8), 'RGBA')


def build_atlas(frames):
    atlas = Image.new('RGBA', (FW * COLS, FH * ROWS), (0, 0, 0, 0))
    for i in range(frames):
        img = to_image(puff_frame(i / (FRAMES - 1.0)))
        atlas.paste(img, ((i % COLS) * FW, (i // COLS) * FH))
        print('кадр', i + 1, 'из', FRAMES, flush=True)
    return atlas


def over(back, front):
    """Предумноженная картинка поверх фона (оба RGBA 0..1 массивы; фон непрозрачный)."""
    a = front[..., 3:4]
    rgb = front[..., :3] + back[..., :3] * (1.0 - a)
    return np.concatenate([rgb, np.ones_like(a)], axis=-1)


def preview(atlas, path):
    """Кадры на небе и на тёмном фоне, а ещё столб из кадров вразнобой (как в игре, только сбоку и без света)."""
    arr = np.asarray(atlas).astype(np.float64) / 255.0
    bgs = [np.array([0.47, 0.63, 0.92]), np.array([0.04, 0.04, 0.06])]
    sheets = []
    for bg in bgs:
        back = np.ones(arr.shape[:2] + (4,))
        back[..., :3] = bg
        sheets.append(over(back, arr))
    # столб: 48 кадров, возраст и положение случайные, снизу вверх
    rng = np.random.RandomState(5)
    colw, colh = 360, 760
    col_arrs = []
    for bg in bgs:
        canvas = np.ones((colh, colw, 4))
        canvas[..., :3] = bg
        col_arrs.append(canvas)
    puffs = []
    for i in range(54):
        age = rng.rand()
        u = rng.rand()
        puffs.append((age, (rng.rand() - 0.5) * 0.35, rng.rand() * 0.15))
    puffs.sort(key=lambda p: p[0])
    for canvas in col_arrs:
        for age, ox, oy in puffs:
            idx = int(round(age * (FRAMES - 1)))
            fr = arr[(idx // COLS) * FH:(idx // COLS + 1) * FH, (idx % COLS) * FW:(idx % COLS + 1) * FW]
            scale = 1.35
            ph, pw = int(FH * scale), int(FW * scale)
            frs = np.asarray(Image.fromarray((fr * 255).astype(np.uint8), 'RGBA').resize((pw, ph), Image.BILINEAR)).astype(np.float64) / 255.0
            hgt = age ** 0.75
            cx = int(colw / 2 + ox * colw * 0.5 * (1.0 - 0.4 * age))
            cy = int(colh - 90 - hgt * (colh - 260))
            x0, y0 = cx - pw // 2, cy - ph // 2
            xa, ya = max(0, x0), max(0, y0)
            xb, yb = min(colw, x0 + pw), min(colh, y0 + ph)
            if xb <= xa or yb <= ya:
                continue
            sub = frs[ya - y0:yb - y0, xa - x0:xb - x0]
            alpha = 1.0
            sub = sub * alpha
            region = canvas[ya:yb, xa:xb]
            canvas[ya:yb, xa:xb] = over(region, sub)
    parts = [Image.fromarray((np.clip(s[..., :3], 0, 1) * 255).astype(np.uint8), 'RGB') for s in sheets]
    cols = [Image.fromarray((np.clip(s[..., :3], 0, 1) * 255).astype(np.uint8), 'RGB') for s in col_arrs]
    width = parts[0].width + parts[1].width + cols[0].width + cols[1].width
    out = Image.new('RGB', (width, max(parts[0].height, cols[0].height)))
    x = 0
    for img in parts + cols:
        out.paste(img, (x, 0))
        x += img.width
    out.save(path)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--preview')
    ap.add_argument('--out', default=OUT)
    ap.add_argument('--frames', type=int, default=FRAMES)
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    atlas = build_atlas(args.frames)
    atlas.save(os.path.join(args.out, 'fry_flame.png'))
    to_image(spark_image()).save(os.path.join(args.out, 'fry_spark.png'))
    print('готово:', os.path.abspath(args.out))
    if args.preview:
        preview(atlas, args.preview)
        print('предпросмотр:', args.preview)


if __name__ == '__main__':
    main()
