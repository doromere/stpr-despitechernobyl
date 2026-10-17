#!/usr/bin/env python3
"""
Подготовка анимации ПДА из .glb (glTF 2.0 из Blender) для мода.

Запуск из корня проекта:
    python tools/prepare_glb.py art/pda/PDA_dostaem.glb

Что делает:
  1. Читает .glb (сетки, материалы, текстуры, анимацию узлов).
  2. Записывает assets/despitechernobyl/pda/pda.json: три объекта (левая рука, правая рука, ПДА):
     вершины, нормали, UV, индексы и покадровую анимацию (положение, поворот, масштаб).
  3. Сохраняет текстуры в assets/despitechernobyl/textures/pda/: руки как есть, ПДА уменьшена до 2048x2048 (8 бит).
Нужен Pillow (pip install pillow). Повторный запуск перезапишет файлы.

Важно: в файле руки (skin) привязаны к двум костям, и кости не двигаются: движение рук записано на самих объектах.
По стандарту glTF оно игнорируется, поэтому по умолчанию руки остаются в позе покоя (--arms none).
Режим --arms model применяет это смещение в системе координат модели (для проверки по эталонным кадрам).
"""
import argparse
import io
import json
import math
import os
import struct
import sys

MOD = "despitechernobyl"
ASSETS = os.path.join("src", "main", "resources", "assets", MOD)
CT = {5120: ("b", 1), 5121: ("B", 1), 5122: ("h", 2), 5123: ("H", 2), 5125: ("I", 4), 5126: ("f", 4)}
NC = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}


def load_glb(path):
    d = open(path, "rb").read()
    magic, ver, length = struct.unpack("<4sII", d[:12])
    if magic != b"glTF" or ver != 2:
        sys.exit("ОШИБКА: это не glTF 2.0 (.glb)")
    off, js, binchunk = 12, None, b""
    while off < len(d):
        l, t = struct.unpack("<I4s", d[off:off + 8])
        body = d[off + 8:off + 8 + l]
        if t == b"JSON":
            js = json.loads(body)
        elif t.startswith(b"BIN"):
            binchunk = body
        off += 8 + l
    return js, binchunk


class Gltf:
    def __init__(self, js, blob):
        self.js, self.blob = js, blob

    def read(self, i):
        a = self.js["accessors"][i]
        v = self.js["bufferViews"][a["bufferView"]]
        fmt, size = CT[a["componentType"]]
        n = NC[a["type"]]
        start = v.get("byteOffset", 0) + a.get("byteOffset", 0)
        stride = v.get("byteStride") or size * n
        return [struct.unpack("<" + fmt * n, self.blob[start + k * stride:start + k * stride + size * n]) for k in range(a["count"])]

    def image_bytes(self, idx):
        v = self.js["bufferViews"][self.js["images"][idx]["bufferView"]]
        o = v.get("byteOffset", 0)
        return self.blob[o:o + v["byteLength"]]


def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]


def trs_matrix(t, q, s):
    x, y, z, w = q
    r = [[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
         [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
         [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]]
    return [[r[0][0] * s[0], r[0][1] * s[1], r[0][2] * s[2], t[0]],
            [r[1][0] * s[0], r[1][1] * s[1], r[1][2] * s[2], t[1]],
            [r[2][0] * s[0], r[2][1] * s[1], r[2][2] * s[2], t[2]],
            [0, 0, 0, 1]]


def apply(m, v):
    return (m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2] + m[0][3],
            m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2] + m[1][3],
            m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2] + m[2][3])


def apply_normal(m, n):
    x = m[0][0] * n[0] + m[0][1] * n[1] + m[0][2] * n[2]
    y = m[1][0] * n[0] + m[1][1] * n[1] + m[1][2] * n[2]
    z = m[2][0] * n[0] + m[2][1] * n[1] + m[2][2] * n[2]
    l = math.sqrt(x * x + y * y + z * z) or 1.0
    return (x / l, y / l, z / l)


def slerp_sample(path, ts, vs, interp, t):
    if t <= ts[0]:
        return vs[0]
    if t >= ts[-1]:
        return vs[-1]
    for k in range(len(ts) - 1):
        if ts[k] <= t < ts[k + 1]:
            if interp == "STEP":
                return vs[k]
            f = (t - ts[k]) / (ts[k + 1] - ts[k])
            a, b = vs[k], vs[k + 1]
            if path == "rotation":
                if sum(x * y for x, y in zip(a, b)) < 0:
                    b = tuple(-x for x in b)
                r = [x + (y - x) * f for x, y in zip(a, b)]
                l = math.sqrt(sum(x * x for x in r))
                return tuple(x / l for x in r)
            return tuple(x + (y - x) * f for x, y in zip(a, b))
    return vs[-1]


def main():
    ap = argparse.ArgumentParser(description="Подготовка анимации ПДА из .glb")
    ap.add_argument("glb")
    ap.add_argument("--tex-size", type=int, default=2048, help="размер текстуры ПДА (по умолчанию 2048)")
    ap.add_argument("--arms", choices=["none", "model"], default="none", help="движение рук (по умолчанию руки неподвижны)")
    ap.add_argument("--hold-frame", type=int, default=43, help="кадр, в котором ПДА «достан» (удерживается)")
    ap.add_argument("--fps", type=float, default=60.0)
    args = ap.parse_args()

    try:
        from PIL import Image
    except ImportError:
        sys.exit("ОШИБКА: нужен Pillow: pip install pillow")
    Image.MAX_IMAGE_PIXELS = None
    if not os.path.isdir(ASSETS):
        sys.exit("ОШИБКА: запускайте из корня проекта (там, где build.gradle)")

    js, blob = load_glb(args.glb)
    g = Gltf(js, blob)
    nodes = js["nodes"]
    parent = {}
    for i, n in enumerate(nodes):
        for c in n.get("children", []):
            parent[c] = i

    anim = {}
    for a in js.get("animations", []):
        for ch in a["channels"]:
            s = a["samplers"][ch["sampler"]]
            anim[(ch["target"]["node"], ch["target"]["path"])] = (
                [t[0] for t in g.read(s["input"])], g.read(s["output"]), s.get("interpolation", "LINEAR"))

    def sample(node, path, t, default):
        if (node, path) not in anim:
            return default
        ts, vs, interp = anim[(node, path)]
        return slerp_sample(path, ts, vs, interp, t)

    def local(i, t):
        n = nodes[i]
        return trs_matrix(sample(i, "translation", t, tuple(n.get("translation", (0, 0, 0)))),
                          sample(i, "rotation", t, tuple(n.get("rotation", (0, 0, 0, 1)))),
                          sample(i, "scale", t, tuple(n.get("scale", (1, 1, 1)))))

    def world(i, t):
        m = local(i, t)
        while i in parent:
            i = parent[i]
            m = mat_mul(local(i, t), m)
        return m

    last_key = max(ts[-1] for ts, _, _ in anim.values())
    frames = int(round(last_key * args.fps)) + 1
    print("кадров: %d (%.3f с при %g к/с)" % (frames, last_key, args.fps))

    mesh_nodes = [(i, n) for i, n in enumerate(nodes) if "mesh" in n]
    names = {}
    objects = []
    for i, n in mesh_nodes:
        mesh = js["meshes"][n["mesh"]]
        prim = mesh["primitives"][0]
        attrs = prim["attributes"]
        pos = g.read(attrs["POSITION"])
        nor = g.read(attrs["NORMAL"]) if "NORMAL" in attrs else [(0, 1, 0)] * len(pos)
        uv = g.read(attrs["TEXCOORD_0"]) if "TEXCOORD_0" in attrs else [(0, 0)] * len(pos)
        idx = [v[0] for v in g.read(prim["indices"])]
        material = js["materials"][prim["material"]]
        tex_index = material["pbrMetallicRoughness"]["baseColorTexture"]["index"]
        image_index = js["textures"][tex_index]["source"]
        skinned = "skin" in n
        if skinned:
            # Руки: вершины скиннинга. Кости не двигаются, поэтому один раз считаем матрицы суставов по спецификации.
            skin = js["skins"][n["skin"]]
            ibm = g.read(skin["inverseBindMatrices"])
            jw = []
            for ji, joint in enumerate(skin["joints"]):
                m = world(joint, 0.0)
                m2 = [[sum(m[r][k] * ibm[ji][c * 4 + k] for k in range(4)) for c in range(4)] for r in range(4)]  # IBM column-major
                jw.append(m2)
            joints = g.read(attrs["JOINTS_0"])
            weights = g.read(attrs["WEIGHTS_0"])
            new_pos, new_nor = [], []
            for p, nn, jj, ww in zip(pos, nor, joints, weights):
                acc, accn = [0.0, 0.0, 0.0], [0.0, 0.0, 0.0]
                for k in range(4):
                    if ww[k] > 1e-6:
                        q = apply(jw[jj[k]], p)
                        qn = apply_normal(jw[jj[k]], nn)
                        for c in range(3):
                            acc[c] += ww[k] * q[c]
                            accn[c] += ww[k] * qn[c]
                new_pos.append(tuple(acc))
                new_nor.append(apply_normal([[1, 0, 0, 0], [0, 1, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]], accn))
            pos, nor = new_pos, new_nor
            if args.arms == "model" and (i, "translation") in anim:
                ts, vs, interp = anim[(i, "translation")]
                base = vs[0]
                track_t = []
                for f in range(frames):
                    v = slerp_sample("translation", ts, vs, interp, f / args.fps)
                    track_t.append([v[c] - base[c] for c in range(3)])
            else:
                track_t = [[0.0, 0.0, 0.0]]
            track_r = [[0.0, 0.0, 0.0, 1.0]] * len(track_t)
            track_s = [[1.0, 1.0, 1.0]] * len(track_t)
        else:
            track_t, track_r, track_s = [], [], []
            for f in range(frames):
                t = f / args.fps
                nd = nodes[i]
                track_t.append(list(sample(i, "translation", t, tuple(nd.get("translation", (0, 0, 0))))))
                track_r.append(list(sample(i, "rotation", t, tuple(nd.get("rotation", (0, 0, 0, 1))))))
                track_s.append(list(sample(i, "scale", t, tuple(nd.get("scale", (1, 1, 1))))))
        # Имена костей в файле путаются (L/R), поэтому руку определяем по положению: меньший x это левая (смотрим вдоль -Z).
        role = "pda" if not skinned else "arm"
        objects.append({
            "name": role, "image": image_index, "skinned": skinned,
            "positions": [round(c, 5) for p in pos for c in p],
            "normals": [round(c, 4) for q in nor for c in q],
            "uvs": [round(c, 5) for u in uv for c in u],
            "indices": idx,
            "track": {"t": [[round(c, 6) for c in v] for v in track_t],
                      "r": [[round(c, 6) for c in v] for v in track_r],
                      "s": [[round(c, 6) for c in v] for v in track_s]},
        })

    # --- текстуры ---
    tex_dir = os.path.join(ASSETS, "textures", "pda")
    os.makedirs(tex_dir, exist_ok=True)
    tex_names = {}
    for o in objects:
        ii = o["image"]
        if ii in tex_names:
            o["texture"] = tex_names[ii]
            continue
        name = "pda_body" if not o["skinned"] else "pda_arms"
        im = Image.open(io.BytesIO(g.image_bytes(ii)))
        im.load()
        if im.mode not in ("RGB", "RGBA"):
            im = im.convert("RGB")
        if not o["skinned"] and max(im.size) > args.tex_size:
            im = im.resize((args.tex_size, args.tex_size), Image.LANCZOS)
        out = os.path.join(tex_dir, name + ".png")
        im.save(out, optimize=True)
        print("текстура %s: %dx%d, %.2f МБ" % (name, im.size[0], im.size[1], os.path.getsize(out) / 1e6))
        tex_names[ii] = name
        o["texture"] = name
    arms = sorted([o for o in objects if o["name"] == "arm"], key=lambda o: sum(o["positions"][0::3]) / (len(o["positions"]) // 3))
    for k, o in enumerate(arms):
        o["name"] = "arm_left" if k == 0 else "arm_right"
    for o in objects:
        xs, ys, zs = o["positions"][0::3], o["positions"][1::3], o["positions"][2::3]
        print("  %-10s x %.2f..%.2f  y %.2f..%.2f  z %.2f..%.2f" % (o["name"], min(xs), max(xs), min(ys), max(ys), min(zs), max(zs)))
        del o["image"], o["skinned"]

    out = {"fps": args.fps, "frames": frames, "holdFrame": args.hold_frame, "objects": objects}
    pda_dir = os.path.join(ASSETS, "pda")
    os.makedirs(pda_dir, exist_ok=True)
    path = os.path.join(pda_dir, "pda.json")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, separators=(",", ":"))
    print("записано %s (%.2f МБ)" % (path, os.path.getsize(path) / 1e6))
    for o in objects:
        print("  объект %-10s вершин %5d, треугольников %5d, кадров анимации %d" %
              (o["name"], len(o["positions"]) // 3, len(o["indices"]) // 3, len(o["track"]["t"])))


if __name__ == "__main__":
    main()
