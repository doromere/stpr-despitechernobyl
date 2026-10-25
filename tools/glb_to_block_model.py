#!/usr/bin/env python3
"""
Превращает модель из .glb (glTF 2.0: из Blender или из X-Ray) в статичную OBJ-модель блока-контейнера или декорации.

Запуск из корня проекта (нужен Pillow):
    python tools/glb_to_block_model.py art/props/box_1.glb wooden_crate [--scale 1.0] [--max-texture 1024]

Что делает:
  1. Читает сетку и текстуру из .glb. Если у модели есть скелет (X-Ray), применяет позу покоя, чтобы форма была правильной.
  2. Ставит модель по центру блока (x и z) и низом на пол (y = 0). Единица glTF это один блок (метр).
  3. Если развёртка (UV) выходит за квадрат 0..1 (текстура повторяется, как у моделей X-Ray), треугольники режутся по границам
     повторов и каждый кусок переносится внутрь 0..1: загрузчик OBJ в Minecraft 1.12 иначе отказывается читать модель.
  4. Пишет assets/despitechernobyl/models/block/<имя>.obj, .mtl и текстуру textures/blocks/<имя>.png (без прозрачности, уменьшена до --max-texture, квадратная).
  5. Печатает границы модели в блоке: их можно записать в игру для столкновений и выделения блока.
Блокстейт и Java правятся отдельно (см. docs/13-3d-models-guide.md). Анимации не читаются: модель статичная.
"""
import argparse
import io
import json
import math
import os
import struct
import sys

from PIL import Image

MOD = "despitechernobyl"
ASSETS = os.path.join("src", "main", "resources", "assets", MOD)
COMPONENTS = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}
FORMATS = {5120: "b", 5121: "B", 5122: "h", 5123: "H", 5125: "I", 5126: "f"}


def load_glb(path):
    data = open(path, "rb").read()
    if data[:4] != b"glTF":
        sys.exit("ОШИБКА: это не .glb")
    off = 12
    js = None
    blob = b""
    while off < len(data):
        length, kind = struct.unpack("<II", data[off:off + 8])
        chunk = data[off + 8:off + 8 + length]
        off += 8 + length
        if kind == 0x4E4F534A:
            js = json.loads(chunk)
        elif kind == 0x004E4942:
            blob = chunk
    return js, blob


def accessor(js, blob, index):
    acc = js["accessors"][index]
    view = js["bufferViews"][acc["bufferView"]]
    n = COMPONENTS[acc["type"]]
    fmt = FORMATS[acc["componentType"]]
    size = struct.calcsize(fmt)
    stride = view.get("byteStride") or n * size
    start = view.get("byteOffset", 0) + acc.get("byteOffset", 0)
    out = []
    for i in range(acc["count"]):
        out.append(struct.unpack_from("<" + fmt * n, blob, start + i * stride))
    return out


# --- матрицы 4x4 (по столбцам, как в glTF) ---
def identity():
    return [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]


def mul(a, b):
    r = [0] * 16
    for c in range(4):
        for row in range(4):
            r[c * 4 + row] = sum(a[k * 4 + row] * b[c * 4 + k] for k in range(4))
    return r


def trs(node):
    if "matrix" in node:
        return list(node["matrix"])
    t = node.get("translation", [0, 0, 0])
    x, y, z, w = node.get("rotation", [0, 0, 0, 1])
    s = node.get("scale", [1, 1, 1])
    r = [1 - 2 * (y * y + z * z), 2 * (x * y + z * w), 2 * (x * z - y * w), 0,
         2 * (x * y - z * w), 1 - 2 * (x * x + z * z), 2 * (y * z + x * w), 0,
         2 * (x * z + y * w), 2 * (y * z - x * w), 1 - 2 * (x * x + y * y), 0,
         0, 0, 0, 1]
    for c in range(3):
        for row in range(3):
            r[c * 4 + row] *= s[c]
    r[12], r[13], r[14] = t
    return r


def world_matrices(js):
    nodes = js["nodes"]
    parent = {}
    for i, n in enumerate(nodes):
        for c in n.get("children", []):
            parent[c] = i
    cache = {}

    def world(i):
        if i not in cache:
            local = trs(nodes[i])
            cache[i] = mul(world(parent[i]), local) if i in parent else local
        return cache[i]

    return world


def apply(m, p):
    return [m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12],
            m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13],
            m[2] * p[0] + m[6] * p[1] + m[10] * p[2] + m[14]]


def apply_dir(m, p):
    return [m[0] * p[0] + m[4] * p[1] + m[8] * p[2],
            m[1] * p[0] + m[5] * p[1] + m[9] * p[2],
            m[2] * p[0] + m[6] * p[1] + m[10] * p[2]]


def lerp_vertex(a, b, t):
    return [a[i] + (b[i] - a[i]) * t for i in range(len(a))]


def clip_polygon(poly, axis, lo, hi):
    """Обрезает выпуклый многоугольник вершин [x, y, z, nx, ny, nz, u, v] по полосе lo <= координата UV <= hi (axis 6 это u, 7 это v)."""
    for bound, keep_above in ((lo, True), (hi, False)):
        out = []
        for i in range(len(poly)):
            cur = poly[i]
            prev = poly[i - 1]
            cur_in = cur[axis] >= bound - 1e-9 if keep_above else cur[axis] <= bound + 1e-9
            prev_in = prev[axis] >= bound - 1e-9 if keep_above else prev[axis] <= bound + 1e-9
            if cur_in != prev_in:
                denom = cur[axis] - prev[axis]
                t = (bound - prev[axis]) / denom if abs(denom) > 1e-12 else 0.0
                out.append(lerp_vertex(prev, cur, t))
            if cur_in:
                out.append(cur)
        poly = out
        if not poly:
            break
    return poly


def split_by_uv_cells(tri):
    """Режет треугольник по целым границам UV; возвращает список (многоугольник, сдвиг_u, сдвиг_v) с UV внутри клетки."""
    us = [v[6] for v in tri]
    vs = [v[7] for v in tri]
    pieces = []
    for iu in range(math.floor(min(us) + 1e-9), math.ceil(max(us) - 1e-9)):
        for iv in range(math.floor(min(vs) + 1e-9), math.ceil(max(vs) - 1e-9)):
            poly = clip_polygon(tri, 6, iu, iu + 1)
            poly = clip_polygon(poly, 7, iv, iv + 1) if poly else poly
            if len(poly) >= 3:
                pieces.append((poly, iu, iv))
    if not pieces:  # вырожденный случай: вся развёртка на границе клетки
        pieces.append((tri, math.floor(min(us)), math.floor(min(vs))))
    return pieces


BLOCKSTATE = """{
  "forge_marker": 1,
  "defaults": {
    "model": "despitechernobyl:%(n)s.obj",
    "textures": {
      "#Mat": "despitechernobyl:blocks/%(n)s",
      "particle": "despitechernobyl:blocks/%(n)s"
    },
    "custom": {
      "flip-v": true
    },
    "transform": "forge:default-block"
  },
  "variants": {
    "facing": {
      "south": {},
      "west": {
        "y": 90
      },
      "north": {
        "y": 180
      },
      "east": {
        "y": 270
      }
    },
    "edited": {
      "false": {},
      "true": {
        "model": "despitechernobyl:empty"
      }
    },
    "inventory": [
      {}
    ]
  }
}
"""


def write_blockstate(name):
    """blockstate контейнера: поворот лицом к игроку; edited=true это пустая модель (такой ящик рисует редактор объектов)."""
    path = os.path.join(ASSETS, "blockstates", name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "w", encoding="utf-8").write(BLOCKSTATE % {"n": name})
    empty = os.path.join(ASSETS, "models", "block", "empty.json")
    if not os.path.exists(empty):
        open(empty, "w", encoding="utf-8").write('{\n  "textures": {\n    "particle": "despitechernobyl:blocks/%s"\n  },\n  "elements": []\n}\n' % name)
    print("     blockstate:", path)


def write_prop(name, bounds, title, title_en):
    """Блок-декорация (BlockProp): blockstate с поворотом лицом к игроку, запись в props.json (квадратные границы) и названия в lang."""
    import json
    state = json.loads(BLOCKSTATE % {"n": name})
    del state["variants"]["edited"]  # у декора нет «изменённого» вида: редактор для него будет следующим шагом
    path = os.path.join(ASSETS, "blockstates", name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(state, f, indent=2, ensure_ascii=False)
        f.write("\n")
    props_path = os.path.join(ASSETS, "props.json")
    data = {"props": []}
    if os.path.exists(props_path):
        data = json.load(open(props_path, encoding="utf-8"))
    half = min(0.5, max(bounds[3] - bounds[0], bounds[5] - bounds[2]) / 2)  # квадратное основание, чтобы не ломаться при поворотах
    top = min(max(bounds[4], 0.0625), 1.0)
    entry = {"name": name, "bounds": [round(0.5 - half, 4), 0.0, round(0.5 - half, 4), round(0.5 + half, 4), round(top, 4), round(0.5 + half, 4)]}
    data["props"] = [p for p in data.get("props", []) if p.get("name") != name] + [entry]
    with open(props_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")
    en = title_en or name.replace("_", " ").title()
    for fname, text in (("en_us.lang", en), ("ru_ru.lang", title or en)):
        lang = os.path.join(ASSETS, "lang", fname)
        key = "tile.%s.%s.name" % (MOD, name)
        existing = open(lang, encoding="utf-8").read() if os.path.exists(lang) else ""
        lines = [l for l in existing.splitlines() if not l.startswith(key + "=")]
        lines.append("%s=%s" % (key, text))
        with open(lang, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines) + "\n")
    print("     блок-декорация записана: props.json, blockstate, lang. Название в игре: «%s»" % (title or en))


def convert_scene(args, js, blob, world):
    """Сборная модель: все сетки сцены с их положением собираются в один OBJ; у каждого материала своя текстура (m0, m1, ...)."""
    import re
    objects = []
    for ni, node in enumerate(js["nodes"]):
        if "mesh" not in node:
            continue
        m = world(ni)
        for prim in js["meshes"][node["mesh"]]["primitives"]:
            attrs = prim["attributes"]
            pos = [apply(m, p) for p in accessor(js, blob, attrs["POSITION"])]
            nor = [apply_dir(m, n) for n in accessor(js, blob, attrs["NORMAL"])] if "NORMAL" in attrs else None
            uv = accessor(js, blob, attrs["TEXCOORD_0"])
            idx = [i[0] for i in accessor(js, blob, prim["indices"])] if "indices" in prim else list(range(len(pos)))
            objects.append((pos, nor, uv, idx, prim.get("material", 0), node.get("name", "")))
    if not objects:
        sys.exit("ОШИБКА: в файле нет сеток")
    s = args.scale
    mins = [min(p[c] * s for o in objects for p in o[0]) for c in range(3)]
    maxs = [max(p[c] * s for o in objects for p in o[0]) for c in range(3)]
    n = max(1, args.width_blocks)
    dx = n / 2.0 - (mins[0] + maxs[0]) / 2
    dz = 0.5 - (mins[2] + maxs[2]) / 2
    dy = -mins[1]
    bounds = [mins[0] + dx, 0.0, mins[2] + dz, maxs[0] + dx, maxs[1] + dy, maxs[2] + dz]
    if bounds[2] < -1e-6 or bounds[5] > 1 + 1e-6 or bounds[0] < -1e-6 or bounds[3] > n + 1e-6 or bounds[4] > 2.0:
        print("ВНИМАНИЕ: модель выходит за границы полосы %dx1 блоков (уменьшите --scale)" % n)

    out_dir = os.path.join(ASSETS, "models", "block")
    tex_dir = os.path.join(ASSETS, "textures", "blocks")
    os.makedirs(out_dir, exist_ok=True)
    os.makedirs(tex_dir, exist_ok=True)
    used = sorted({o[4] for o in objects})
    mat_names = {mi: "m%d" % k for k, mi in enumerate(used)}
    verts, texs, norms, faces = [], [], [], []
    cur_mat = None
    total_tris = 0
    for pos, nor, uv, idx, mat, name in sorted(objects, key=lambda o: o[4]):
        if cur_mat != mat:
            faces.append("usemtl %s" % mat_names[mat])
            cur_mat = mat
        nor = nor or [[0.0, 1.0, 0.0]] * len(pos)
        for i in range(0, len(idx) - 2, 3):
            tri = []
            for k in (idx[i], idx[i + 1], idx[i + 2]):
                nn = nor[k]
                ln = math.sqrt(sum(c * c for c in nn)) or 1.0
                tri.append([pos[k][0] * s + dx, pos[k][1] * s + dy, pos[k][2] * s + dz, nn[0] / ln, nn[1] / ln, nn[2] / ln, uv[k][0], uv[k][1]])
            for poly, iu, iv in split_by_uv_cells(tri):
                face = []
                for v in poly:
                    u = min(1.0, max(0.0, v[6] - iu))
                    w = min(1.0, max(0.0, v[7] - iv))
                    verts.append("v %.5f %.5f %.5f" % (v[0], v[1], v[2]))
                    texs.append("vt %.5f %.5f" % (u, 1.0 - w))
                    norms.append("vn %.5f %.5f %.5f" % (v[3], v[4], v[5]))
                    face.append(len(verts))
                for t in range(1, len(face) - 1):
                    faces.append("f %d/%d/%d %d/%d/%d %d/%d/%d" % (face[0], face[0], face[0], face[t], face[t], face[t], face[t + 1], face[t + 1], face[t + 1]))
                    total_tris += 1
    lines = ["# %s: сборная модель из .glb (tools/glb_to_block_model.py --scene)" % args.name, "mtllib %s.mtl" % args.name, "o %s" % args.name]
    lines += verts + texs + norms + faces
    open(os.path.join(out_dir, args.name + ".obj"), "w", encoding="utf-8").write("\n".join(lines) + "\n")
    mtl = []
    textures = {}
    for k, mi in enumerate(used):
        mtl.append("newmtl m%d\nKd 1.000 1.000 1.000\nmap_Kd %s:blocks/%s_%d\n" % (k, MOD, args.name, k))
        image = js["images"][js["textures"][js["materials"][mi]["pbrMetallicRoughness"]["baseColorTexture"]["index"]]["source"]]
        view = js["bufferViews"][image["bufferView"]]
        png = blob[view.get("byteOffset", 0):view.get("byteOffset", 0) + view["byteLength"]]
        tex = Image.open(io.BytesIO(png))
        if tex.mode == "RGBA" and tex.getchannel("A").getextrema()[0] < 250:
            tex = tex.convert("RGBA")  # настоящая прозрачность (края бумаги, решётки) оставляем
        else:
            tex = tex.convert("RGB")
        side = min(args.max_texture, max(tex.size))
        tex = tex.resize((side, side), Image.LANCZOS)  # квадрат: Minecraft считает неквадратную текстуру анимацией
        tex.save(os.path.join(tex_dir, "%s_%d.png" % (args.name, k)), optimize=True)
        textures[k] = (js["materials"][mi].get("name", ""), tex.size)
    open(os.path.join(out_dir, args.name + ".mtl"), "w", encoding="utf-8").write("\n".join(mtl))
    print("OK: сборная модель %s: объектов %d, материалов %d, треугольников %d" % (args.name, len(objects), len(used), total_tris))
    for k, (nm, sz) in textures.items():
        print("     текстура m%d: %s (%dx%d)" % (k, nm, sz[0], sz[1]))
    print("     границы в полосе %dx1 блоков: [%s]" % (n, ", ".join("%.3f" % b for b in bounds)))
    if args.blockstate:
        write_scene_blockstate(args.name, len(used))


def write_scene_blockstate(name, materials):
    """blockstate сборной модели: текстура у каждого материала, поворот лицом к игроку."""
    import json
    textures = {"#m%d" % k: "%s:blocks/%s_%d" % (MOD, name, k) for k in range(materials)}
    textures["particle"] = "%s:blocks/%s_0" % (MOD, name)
    state = {"forge_marker": 1,
             "defaults": {"model": "%s:%s.obj" % (MOD, name), "textures": textures, "custom": {"flip-v": True}, "transform": "forge:default-block"},
             "variants": {"facing": {"south": {}, "west": {"y": 90}, "north": {"y": 180}, "east": {"y": 270}}, "inventory": [{}]}}
    path = os.path.join(ASSETS, "blockstates", name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(state, f, indent=2, ensure_ascii=False)
        f.write("\n")
    print("     blockstate:", path)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("glb")
    ap.add_argument("name")
    ap.add_argument("--scale", type=float, default=1.0)
    ap.add_argument("--max-texture", type=int, default=512)
    ap.add_argument("--prop", action="store_true",
                    help="сделать блок-декорацию без лута: blockstate, запись в props.json и названия в lang (одной командой, больше ничего править не надо)")
    ap.add_argument("--title", default="", help="название блока по-русски (для --prop)")
    ap.add_argument("--title-en", default="", help="название блока по-английски (для --prop)")
    ap.add_argument("--scene", action="store_true",
                    help="сборная модель: в файле несколько предметов и материалов (верстак со столом и приборами). Все сетки собираются в одну модель, у каждого материала своя текстура")
    ap.add_argument("--width-blocks", type=int, default=1,
                    help="для --scene: сколько блоков в ширину занимает модель (по оси X, 1 или 2); модель ставится по центру этой полосы")
    ap.add_argument("--blockstate", action="store_true",
                    help="создать и blockstate для контейнера с лутом (поворот лицом к игроку и поддержка редактора объектов)")
    args = ap.parse_args()

    js, blob = load_glb(args.glb)
    world = world_matrices(js)
    if args.scene:
        convert_scene(args, js, blob, world)
        return
    skin_nodes = [i for i, n in enumerate(js["nodes"]) if "mesh" in n]
    if not skin_nodes:
        sys.exit("ОШИБКА: в файле нет сетки")
    node_index = skin_nodes[0]
    node = js["nodes"][node_index]
    prim = js["meshes"][node["mesh"]]["primitives"][0]
    attrs = prim["attributes"]
    pos = accessor(js, blob, attrs["POSITION"])
    nor = accessor(js, blob, attrs["NORMAL"]) if "NORMAL" in attrs else None
    uv = accessor(js, blob, attrs["TEXCOORD_0"])
    idx = [i[0] for i in accessor(js, blob, prim["indices"])] if "indices" in prim else list(range(len(pos)))

    if "skin" in node and "JOINTS_0" in attrs:
        skin = js["skins"][node["skin"]]
        ibm = accessor(js, blob, skin["inverseBindMatrices"])
        joints = accessor(js, blob, attrs["JOINTS_0"])
        weights = accessor(js, blob, attrs["WEIGHTS_0"])
        palette = [mul(world(j), list(ibm[k])) for k, j in enumerate(skin["joints"])]
        new_pos, new_nor = [], []
        for vi, p in enumerate(pos):
            acc_p = [0.0, 0.0, 0.0]
            acc_n = [0.0, 0.0, 0.0]
            for jk in range(4):
                w = weights[vi][jk]
                if w <= 0:
                    continue
                m = palette[joints[vi][jk]]
                q = apply(m, p)
                for c in range(3):
                    acc_p[c] += w * q[c]
                if nor:
                    qn = apply_dir(m, nor[vi])
                    for c in range(3):
                        acc_n[c] += w * qn[c]
            new_pos.append(acc_p)
            new_nor.append(acc_n)
        pos = new_pos
        nor = new_nor if nor else None
    else:
        m = world(node_index)
        pos = [apply(m, p) for p in pos]
        if nor:
            nor = [apply_dir(m, n) for n in nor]

    s = args.scale
    pos = [[c * s for c in p] for p in pos]
    mins = [min(p[c] for p in pos) for c in range(3)]
    maxs = [max(p[c] for p in pos) for c in range(3)]
    dx = 0.5 - (mins[0] + maxs[0]) / 2
    dz = 0.5 - (mins[2] + maxs[2]) / 2
    dy = -mins[1]
    pos = [[p[0] + dx, p[1] + dy, p[2] + dz] for p in pos]
    bounds = [mins[0] + dx, 0.0, mins[2] + dz, maxs[0] + dx, maxs[1] + dy, maxs[2] + dz]
    if any(b < -1e-6 or b > 1 + 1e-6 for b in bounds):
        print("ВНИМАНИЕ: модель выходит за границы блока 1x1x1, игра обрежет по границам соседей (уменьшите --scale)")

    out_obj = os.path.join(ASSETS, "models", "block", args.name + ".obj")
    out_mtl = os.path.join(ASSETS, "models", "block", args.name + ".mtl")
    out_png = os.path.join(ASSETS, "textures", "blocks", args.name + ".png")
    os.makedirs(os.path.dirname(out_obj), exist_ok=True)
    os.makedirs(os.path.dirname(out_png), exist_ok=True)

    # вершины с атрибутами; режем по клеткам UV, чтобы все UV оказались внутри 0..1
    if nor is None:
        nor = [[0.0, 1.0, 0.0]] * len(pos)
    out_tris = 0
    cut_from = len(idx) // 3
    verts, texs, norms, faces = [], [], [], []
    for i in range(0, len(idx) - 2, 3):
        tri = []
        for k in (idx[i], idx[i + 1], idx[i + 2]):
            n = nor[k]
            ln = math.sqrt(sum(c * c for c in n)) or 1.0
            tri.append([pos[k][0], pos[k][1], pos[k][2], n[0] / ln, n[1] / ln, n[2] / ln, uv[k][0], uv[k][1]])
        for poly, iu, iv in split_by_uv_cells(tri):
            face = []
            for v in poly:
                u = min(1.0, max(0.0, v[6] - iu))
                w = min(1.0, max(0.0, v[7] - iv))
                verts.append("v %.5f %.5f %.5f" % (v[0], v[1], v[2]))
                texs.append("vt %.5f %.5f" % (u, 1.0 - w))  # в OBJ вертикаль снизу вверх; блокстейт переворачивает обратно (flip-v)
                norms.append("vn %.5f %.5f %.5f" % (v[3], v[4], v[5]))
                face.append(len(verts))
            for t in range(1, len(face) - 1):  # веер из многоугольника
                faces.append("f %d/%d/%d %d/%d/%d %d/%d/%d" % (face[0], face[0], face[0], face[t], face[t], face[t], face[t + 1], face[t + 1], face[t + 1]))
                out_tris += 1
    lines = ["# %s: из .glb (tools/glb_to_block_model.py)" % args.name, "mtllib %s.mtl" % args.name, "o %s" % args.name]
    lines += verts + texs + norms + ["usemtl Mat"] + faces
    pos = verts  # для печати числа вершин
    idx = list(range(out_tris * 3))
    if out_tris != cut_from:
        print("    развёртка выходила за 0..1: треугольников было %d, стало %d (разрезаны по границам повторов)" % (cut_from, out_tris))
    open(out_obj, "w", encoding="utf-8").write("\n".join(lines) + "\n")
    open(out_mtl, "w", encoding="utf-8").write("newmtl Mat\nKd 1.000 1.000 1.000\nmap_Kd %s:blocks/%s\n" % (MOD, args.name))

    image = js["images"][js["textures"][js["materials"][prim["material"]]["pbrMetallicRoughness"]["baseColorTexture"]["index"]]["source"]]
    view = js["bufferViews"][image["bufferView"]]
    png = blob[view.get("byteOffset", 0):view.get("byteOffset", 0) + view["byteLength"]]
    tex = Image.open(io.BytesIO(png)).convert("RGB")  # прозрачность не нужна: в .glb она служебная
    if max(tex.size) > args.max_texture:
        k = args.max_texture / max(tex.size)
        tex = tex.resize((max(1, round(tex.width * k)), max(1, round(tex.height * k))), Image.LANCZOS)
    if tex.width != tex.height:
        # Minecraft считает неквадратную текстуру блока анимацией из кадров и без описания анимации показывает «фиолетовую клетку».
        # Растягиваем до квадрата: развёртка нормированная (0..1), поэтому картинка на модели не меняется.
        side = max(tex.size)
        tex = tex.resize((side, side), Image.LANCZOS)
    tex.save(out_png, optimize=True)

    if args.blockstate:
        write_blockstate(args.name)
    if args.prop:
        write_prop(args.name, bounds, args.title, args.title_en)
    print("OK:", out_obj)
    print("    ", out_png, tex.size)
    print("     вершин %d, треугольников %d" % (len(pos), len(idx) // 3))
    print("     границы в блоке: [%s]" % ", ".join("%.3f" % b for b in bounds))


if __name__ == "__main__":
    main()
