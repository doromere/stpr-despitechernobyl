#!/usr/bin/env python3
"""
Превращает модель из .glb (glTF 2.0: из Blender или из X-Ray) в статичную OBJ-модель блока-контейнера или декорации.

Запуск из корня проекта (нужен Pillow):
    python tools/glb_to_block_model.py art/props/box_1.glb wooden_crate [--scale 1.0] [--max-texture 1024]

Что делает:
  1. Читает сетку и текстуру из .glb. Если у модели есть скелет (X-Ray), применяет позу покоя, чтобы форма была правильной.
  2. Ставит модель по центру блока (x и z) и низом на пол (y = 0). Единица glTF это один блок (метр).
  3. Пишет assets/despitechernobyl/models/block/<имя>.obj, .mtl и текстуру textures/blocks/<имя>.png (без прозрачности, уменьшена до --max-texture).
  4. Печатает границы модели в блоке: их можно записать в игру для столкновений и выделения блока.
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


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("glb")
    ap.add_argument("name")
    ap.add_argument("--scale", type=float, default=1.0)
    ap.add_argument("--max-texture", type=int, default=1024)
    args = ap.parse_args()

    js, blob = load_glb(args.glb)
    world = world_matrices(js)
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

    lines = ["# %s: из .glb (tools/glb_to_block_model.py)" % args.name, "mtllib %s.mtl" % args.name, "o %s" % args.name]
    for p in pos:
        lines.append("v %.5f %.5f %.5f" % tuple(p))
    for t in uv:
        lines.append("vt %.5f %.5f" % (t[0], 1.0 - t[1]))  # в OBJ вертикаль снизу вверх; блокстейт переворачивает обратно (flip-v)
    if nor:
        for n in nor:
            ln = math.sqrt(sum(c * c for c in n)) or 1.0
            lines.append("vn %.5f %.5f %.5f" % (n[0] / ln, n[1] / ln, n[2] / ln))
    lines.append("usemtl Mat")
    for i in range(0, len(idx) - 2, 3):
        face = []
        for k in (idx[i], idx[i + 1], idx[i + 2]):
            face.append("%d/%d/%d" % (k + 1, k + 1, k + 1) if nor else "%d/%d" % (k + 1, k + 1))
        lines.append("f " + " ".join(face))
    open(out_obj, "w", encoding="utf-8").write("\n".join(lines) + "\n")
    open(out_mtl, "w", encoding="utf-8").write("newmtl Mat\nKd 1.000 1.000 1.000\nmap_Kd %s:blocks/%s\n" % (MOD, args.name))

    image = js["images"][js["textures"][js["materials"][prim["material"]]["pbrMetallicRoughness"]["baseColorTexture"]["index"]]["source"]]
    view = js["bufferViews"][image["bufferView"]]
    png = blob[view.get("byteOffset", 0):view.get("byteOffset", 0) + view["byteLength"]]
    tex = Image.open(io.BytesIO(png)).convert("RGB")  # прозрачность не нужна: в .glb она служебная
    if max(tex.size) > args.max_texture:
        k = args.max_texture / max(tex.size)
        tex = tex.resize((max(1, round(tex.width * k)), max(1, round(tex.height * k))), Image.LANCZOS)
    tex.save(out_png, optimize=True)

    print("OK:", out_obj)
    print("    ", out_png, tex.size)
    print("     вершин %d, треугольников %d" % (len(pos), len(idx) // 3))
    print("     границы в блоке: [%s]" % ", ".join("%.3f" % b for b in bounds))


if __name__ == "__main__":
    main()
