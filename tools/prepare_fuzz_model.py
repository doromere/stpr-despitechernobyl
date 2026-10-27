#!/usr/bin/env python3
"""
Подготовка модели «Жгучего пуха» из .glb (модель автора, экспорт из X-Ray: topolinypuh.ogf) для мода.

Запуск из корня проекта:
    python tools/prepare_fuzz_model.py путь/к/Untitled.glb

Что делает:
  1. Читает сетку: вершины, развёртку (UV) и треугольники (скелет из пяти костей и веса не нужны: колыхание считает игра по высоте).
  2. Записывает assets/despitechernobyl/fuzz_model/fuzz.json (сетка и размеры).
  3. Делает из текстуры файла тёмно-серую прозрачную и сохраняет в assets/despitechernobyl/textures/fuzz_model/fuzz.png:
     цвет переводится в серый и затемняется (остаётся рисунок волокон), прозрачность берётся из файла и чуть усиливается.
Нужен Pillow (pip install pillow). Повторный запуск перезапишет файлы.

Модель и её текстура из X-Ray (S.T.A.L.K.E.R.), поэтому файлы остаются только у вас на компьютере: обе папки в .gitignore и в репозиторий не
попадают (так же, как у теста оружия). Пока этих файлов нет, игра рисует запасной «Жгучий пух» из прядей (как было до модели).

Параметры:
  --tex-width 512     ширина итоговой текстуры (исходная 1024; высота по пропорции)
  --gray-min 26       самый тёмный серый, 0..255 (фон между волокнами)
  --gray-gain 0.30    насколько светлее фона волокна (0 это ровный серый)
  --alpha-boost 1.7   во сколько раз усилить прозрачность из файла (в файле она очень слабая: до 36%); итог не больше 0.85
"""
import argparse
import io
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import prepare_glb as pg  # noqa: E402

MOD = "despitechernobyl"
ASSETS = os.path.join("src", "main", "resources", "assets", MOD)


def main():
    ap = argparse.ArgumentParser(description="Модель «Жгучего пуха» из .glb для мода")
    ap.add_argument("glb")
    ap.add_argument("--tex-width", type=int, default=512)
    ap.add_argument("--gray-min", type=float, default=26.0)
    ap.add_argument("--gray-gain", type=float, default=0.30)
    ap.add_argument("--alpha-boost", type=float, default=1.7)
    args = ap.parse_args()
    try:
        from PIL import Image
        import numpy as np
    except ImportError:
        sys.exit("ОШИБКА: нужен Pillow и numpy: pip install pillow numpy")

    js, blob = pg.load_glb(args.glb)
    g = pg.Gltf(js, blob)
    prim = None
    for mesh in js.get("meshes", []):
        for p in mesh["primitives"]:
            if "TEXCOORD_0" in p["attributes"] and "indices" in p:
                prim = p
                break
        if prim:
            break
    if prim is None:
        sys.exit("ОШИБКА: в файле нет сетки с развёрткой и индексами")
    pos = g.read(prim["attributes"]["POSITION"])
    uv = g.read(prim["attributes"]["TEXCOORD_0"])
    idx = [t[0] for t in g.read(prim["indices"])]
    if len(idx) % 3:
        sys.exit("ОШИБКА: число индексов не делится на 3 (нужны треугольники)")
    xs = [p[0] for p in pos]
    ys = [p[1] for p in pos]
    zs = [p[2] for p in pos]
    top, bottom = max(ys), min(ys)
    radius = ((max(xs) - min(xs)) + (max(zs) - min(zs))) / 4.0
    data = {
        "source": os.path.basename(args.glb),
        "vertices": len(pos),
        "triangles": len(idx) // 3,
        "top": round(top, 5),
        "bottom": round(bottom, 5),
        "radius": round(radius, 5),
        "positions": [round(c, 5) for p in pos for c in p],
        "uvs": [round(c, 5) for t in uv for c in t],
        "indices": idx,
    }
    out_dir = os.path.join(ASSETS, "fuzz_model")
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, "fuzz.json"), "w", encoding="utf-8") as f:
        json.dump(data, f, separators=(",", ":"))

    # текстура: серый и тёмный, прозрачность из файла
    tex_dir = os.path.join(ASSETS, "textures", "fuzz_model")
    os.makedirs(tex_dir, exist_ok=True)
    mat = js["materials"][prim.get("material", 0)]
    ti = mat.get("pbrMetallicRoughness", {}).get("baseColorTexture", {}).get("index")
    if ti is None:
        sys.exit("ОШИБКА: у материала нет основной текстуры")
    img = Image.open(io.BytesIO(g.image_bytes(js["textures"][ti]["source"]))).convert("RGBA")
    if img.width > args.tex_width:
        img = img.resize((args.tex_width, max(1, round(img.height * args.tex_width / img.width))), Image.LANCZOS)
    a = np.asarray(img).astype(float)
    lum = a[..., :3] @ np.array([0.299, 0.587, 0.114])
    gray = np.clip(args.gray_min + args.gray_gain * lum, 0, 255)
    alpha = np.clip(a[..., 3] * args.alpha_boost, 0, 255 * 0.85)
    out = np.zeros(a.shape, dtype=np.uint8)
    out[..., 0] = out[..., 1] = out[..., 2] = gray.astype(np.uint8)
    out[..., 3] = alpha.astype(np.uint8)
    Image.fromarray(out, "RGBA").save(os.path.join(tex_dir, "fuzz.png"))

    print("Готово: %d вершин, %d треугольников, высота %.2f (от %.2f до %.2f), радиус %.2f" % (len(pos), len(idx) // 3, top - bottom, bottom, top, radius))
    print("Сетка:    " + os.path.join(out_dir, "fuzz.json"))
    print("Текстура: " + os.path.join(tex_dir, "fuzz.png") + " (%dx%d)" % (img.width, img.height))
    print("Дальше: gradlew build и runClient. Эти файлы в .gitignore и в репозиторий не попадают.")


if __name__ == "__main__":
    main()
