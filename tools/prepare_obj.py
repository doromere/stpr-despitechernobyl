#!/usr/bin/env python3
"""
Подготовка 3D-модели (OBJ из Blender) для мода: проверка, подгонка под блок и создание всех файлов.

Запуск из корня проекта:
    python tools/prepare_obj.py путь/к/модели.obj имя_блока [--texture текстура.png] [--title "Название"]

Что делает:
  1. Проверяет OBJ: грани (допустимы треугольники и четырёхугольники), UV, нормали, материалы.
  2. Сдвигает модель в границы блока: по x и z в центр блока, низ модели на y = 0 (отключается --no-fit).
  3. Пишет assets/despitechernobyl/models/block/<имя>.obj и <имя>.mtl (материал переписан, путь к текстуре правильный).
  4. Копирует текстуру в assets/despitechernobyl/textures/blocks/<имя>.png.
  5. Создаёт blockstates/<имя>.json (поворот лицом к игроку, перевёрнутая вертикаль UV для Blender).
  6. Добавляет блок в assets/despitechernobyl/props.json и названия в lang-файлы.
Дальше: gradlew build, запуск игры, блок появится во вкладке творческого режима.

Не нужен Pillow. Повторный запуск с тем же именем перезапишет файлы этого блока.
"""
import argparse
import json
import os
import re
import shutil
import struct
import sys

MOD = "despitechernobyl"
ASSETS = os.path.join("src", "main", "resources", "assets", MOD)
NAME_RE = re.compile(r"^[a-z0-9_]{1,40}$")


def die(msg):
    print("ОШИБКА:", msg)
    sys.exit(1)


def read_lines(path):
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        return f.read().splitlines()


def png_size(path):
    with open(path, "rb") as f:
        head = f.read(24)
    if head[:8] != b"\x89PNG\r\n\x1a\n" or head[12:16] != b"IHDR":
        return None
    return struct.unpack(">II", head[16:24])


def parse_obj(path):
    verts, uvs, faces, mtllib, materials = [], [], [], None, []
    for ln, line in enumerate(read_lines(path), 1):
        parts = line.strip().split()
        if not parts:
            continue
        key = parts[0]
        if key == "v":
            verts.append([float(x) for x in parts[1:4]])
        elif key == "vt":
            uvs.append([float(x) for x in parts[1:3]])
        elif key == "f":
            faces.append((ln, parts[1:]))
        elif key == "mtllib":
            mtllib = " ".join(parts[1:])
        elif key == "usemtl":
            m = " ".join(parts[1:])
            if m not in materials:
                materials.append(m)
    return verts, uvs, faces, mtllib, materials


def parse_mtl(path):
    """Возвращает {материал: путь к текстуре (как в файле) или None}."""
    result, current = {}, None
    if not path or not os.path.exists(path):
        return result
    for line in read_lines(path):
        parts = line.strip().split(None, 1)
        if len(parts) < 2:
            continue
        if parts[0] == "newmtl":
            current = parts[1].strip()
            result[current] = None
        elif parts[0].lower() == "map_kd" and current is not None:
            result[current] = parts[1].split()[-1]
    return result


def main():
    ap = argparse.ArgumentParser(description="Подготовка OBJ-модели для мода")
    ap.add_argument("obj")
    ap.add_argument("name", help="имя блока: a-z, 0-9, _ (например, ammo_crate)")
    ap.add_argument("--texture", help="PNG текстуры (по умолчанию ищется рядом с моделью по .mtl)")
    ap.add_argument("--title", help="название блока для игры по-русски (по умолчанию из имени)")
    ap.add_argument("--title-en", help="название блока по-английски (по умолчанию из имени)")
    ap.add_argument("--no-fit", action="store_true", help="не двигать модель в центр блока")
    ap.add_argument("--no-bounds", action="store_true", help="целый куб для столкновений")
    ap.add_argument("--scale", type=float, default=1.0, help="масштаб модели (1 блок = 1.0)")
    ap.add_argument("--no-flip-v", action="store_true", help="не переворачивать вертикаль UV (редко нужно)")
    ap.add_argument("--dry-run", action="store_true", help="только проверить и показать отчёт, ничего не писать")
    args = ap.parse_args()

    if not NAME_RE.match(args.name):
        die("имя блока: только a-z, 0-9 и _, до 40 символов")
    if not os.path.exists(args.obj):
        die("файл не найден: " + args.obj)
    if not os.path.isdir(ASSETS) and not args.dry_run:
        die("запускайте из корня проекта (там, где build.gradle)")

    verts, uvs, faces, mtllib, materials = parse_obj(args.obj)
    problems, warnings = [], []
    if not verts:
        die("в файле нет вершин (v)")
    if not faces:
        die("в файле нет граней (f)")

    tri = sum(1 for _, f in faces if len(f) == 3)
    quad = sum(1 for _, f in faces if len(f) == 4)
    ngon = sum(1 for _, f in faces if len(f) > 4)
    if ngon:
        problems.append("граней с 5+ вершинами: %d. Игра рисует только 4 вершины, остальное пропадёт. "
                        "В Blender при экспорте включите «Triangulate Faces» (или в режиме правки Ctrl+T)." % ngon)
    neg = sum(1 for _, f in faces for v in f if v.split("/")[0].startswith("-"))
    if neg:
        problems.append("в файле отрицательные индексы вершин (%d). Экспортируйте из Blender обычным способом." % neg)
    no_uv = sum(1 for _, f in faces if any(("/" not in v) or v.split("/")[1] == "" for v in f))
    if no_uv:
        problems.append("граней без UV-развёртки: %d. Включите «UV Coordinates» при экспорте." % no_uv)

    mins = [min(v[i] for v in verts) for i in range(3)]
    maxs = [max(v[i] for v in verts) for i in range(3)]
    s = args.scale
    ext = [(maxs[i] - mins[i]) * s for i in range(3)]
    if max(ext) > 1.0001:
        warnings.append("модель больше одного блока (размер %.2f x %.2f x %.2f). Один блок = 1.0. "
                        "Уменьшите модель в Blender или используйте --scale (например, --scale 0.5)." % tuple(ext))
    if uvs:
        umin, umax = min(u[0] for u in uvs), max(u[0] for u in uvs)
        vmin, vmax = min(u[1] for u in uvs), max(u[1] for u in uvs)
        if umin < -1e-4 or umax > 1 + 1e-4 or vmin < -1e-4 or vmax > 1 + 1e-4:
            warnings.append("UV выходят за 0..1 (u %.2f..%.2f, v %.2f..%.2f): текстура будет «растянута» краем. "
                            "Держите развёртку внутри квадрата." % (umin, umax, vmin, vmax))
    if len(materials) > 1:
        warnings.append("материалов несколько (%s). Модель использует ОДНУ текстуру: все материалы будут показаны "
                        "с одной картинкой. Запеките всё в один атлас." % ", ".join(materials))

    # --- подгонка в блок ---
    shift = [0.0, 0.0, 0.0]
    if not args.no_fit:
        shift = [0.5 - (mins[0] + maxs[0]) / 2 * s, -mins[1] * s, 0.5 - (mins[2] + maxs[2]) / 2 * s]
    final_min = [mins[i] * s + shift[i] for i in range(3)]
    final_max = [maxs[i] * s + shift[i] for i in range(3)]

    # --- текстура ---
    obj_dir = os.path.dirname(os.path.abspath(args.obj))
    mtl_path = os.path.join(obj_dir, os.path.basename(mtllib.replace("\\", "/"))) if mtllib else None
    mtl = parse_mtl(mtl_path)
    tex_src = args.texture
    if not tex_src:
        for ref in mtl.values():
            if ref:
                cand = os.path.join(obj_dir, os.path.basename(ref.replace("\\", "/")))
                if os.path.exists(cand):
                    tex_src = cand
                    break
    if not tex_src:
        problems.append("не найдена текстура. Положите PNG рядом с моделью или укажите --texture файл.png")
    elif not os.path.exists(tex_src):
        problems.append("текстура не найдена: " + tex_src)
    else:
        size = png_size(tex_src)
        if not size:
            problems.append("текстура не похожа на PNG: " + tex_src)
        else:
            w, h = size
            if w != h or (w & (w - 1)):
                warnings.append("текстура %dx%d: лучше квадрат со стороной степени двойки (32, 64, 128...)." % (w, h))

    mat_names = materials or (list(mtl.keys()) or ["material"])

    print("== Отчёт по модели:", args.obj)
    print("   вершин %d, граней %d (треугольников %d, четырёхугольников %d, больше: %d), UV: %d" %
          (len(verts), len(faces), tri, quad, ngon, len(uvs)))
    print("   материалы:", ", ".join(mat_names))
    print("   размер модели: %.3f x %.3f x %.3f блока" % tuple(ext))
    print("   после подгонки: x %.2f..%.2f, y %.2f..%.2f, z %.2f..%.2f" %
          (final_min[0], final_max[0], final_min[1], final_max[1], final_min[2], final_max[2]))
    for w in warnings:
        print("   ВНИМАНИЕ:", w)
    for p in problems:
        print("   ОШИБКА:", p)
    if problems:
        sys.exit(2)
    if args.dry_run:
        print("Проверка пройдена (dry-run: файлы не записаны).")
        return

    # --- запись модели ---
    models_dir = os.path.join(ASSETS, "models", "block")
    tex_dir = os.path.join(ASSETS, "textures", "blocks")
    states_dir = os.path.join(ASSETS, "blockstates")
    for d in (models_dir, tex_dir, states_dir):
        os.makedirs(d, exist_ok=True)

    out_lines = []
    for line in read_lines(args.obj):
        parts = line.split()
        if parts and parts[0] == "s":
            continue  # сглаживание группами игра не поддерживает, строка только засоряет лог
        if parts and parts[0] == "v":
            x, y, z = (float(parts[1]) * s + shift[0], float(parts[2]) * s + shift[1], float(parts[3]) * s + shift[2])
            out_lines.append("v %.6f %.6f %.6f" % (x, y, z))
        elif parts and parts[0] == "mtllib":
            out_lines.append("mtllib %s.mtl" % args.name)
        elif parts and parts[0] == "vn" and args.scale != 1.0:
            out_lines.append(line)
        else:
            out_lines.append(line)
    with open(os.path.join(models_dir, args.name + ".obj"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(out_lines) + "\n")
    tex_ref = "%s:blocks/%s" % (MOD, args.name)
    with open(os.path.join(models_dir, args.name + ".mtl"), "w", encoding="utf-8", newline="\n") as f:
        for m in mat_names:
            f.write("newmtl %s\nKd 1.000 1.000 1.000\nmap_Kd %s\n\n" % (m, tex_ref))
    shutil.copyfile(tex_src, os.path.join(tex_dir, args.name + ".png"))

    # --- blockstate ---
    textures = {"#" + m: tex_ref for m in mat_names}
    textures["particle"] = tex_ref
    state = {
        "forge_marker": 1,
        "defaults": {
            "model": "%s:%s.obj" % (MOD, args.name),
            "textures": textures,
            "custom": {"flip-v": not args.no_flip_v},
            "transform": "forge:default-block",
        },
        "variants": {
            "facing": {"south": {}, "west": {"y": 90}, "north": {"y": 180}, "east": {"y": 270}},
            "inventory": [{}],
        },
    }
    with open(os.path.join(states_dir, args.name + ".json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(state, f, indent=2, ensure_ascii=False)
        f.write("\n")

    # --- props.json ---
    props_path = os.path.join(ASSETS, "props.json")
    data = {"props": []}
    if os.path.exists(props_path):
        with open(props_path, "r", encoding="utf-8") as f:
            data = json.load(f)
    entry = {"name": args.name}
    if not args.no_bounds:
        half = max(final_max[0] - final_min[0], final_max[2] - final_min[2]) / 2
        half = min(half, 0.5)
        cx = 0.5
        top = min(max(final_max[1], 0.0625), 1.0)
        entry["bounds"] = [round(cx - half, 4), 0.0, round(cx - half, 4), round(cx + half, 4), round(top, 4), round(cx + half, 4)]
    data["props"] = [p for p in data.get("props", []) if p.get("name") != args.name] + [entry]
    with open(props_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")

    # --- lang ---
    title_en = args.title_en or args.name.replace("_", " ").title()
    for fname, title in (("en_us.lang", title_en), ("ru_ru.lang", args.title or title_en)):
        path = os.path.join(ASSETS, "lang", fname)
        key = "tile.%s.%s.name" % (MOD, args.name)
        existing = open(path, encoding="utf-8").read() if os.path.exists(path) else ""
        lines = [l for l in existing.splitlines() if not l.startswith(key + "=")]
        lines.append("%s=%s" % (key, title))
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines) + "\n")

    print("ГОТОВО. Записано: models/block/%s.obj и .mtl, textures/blocks/%s.png, blockstates/%s.json, props.json, lang." %
          (args.name, args.name, args.name))
    print("Дальше: .\\gradlew build, затем .\\gradlew runClient, вкладка «Несмотря на Чернобыль».")
    print("Название в игре: «%s». Поменять можно в lang-файлах (ключ tile.%s.%s.name)." % (args.title or title_en, MOD, args.name))


if __name__ == "__main__":
    main()
