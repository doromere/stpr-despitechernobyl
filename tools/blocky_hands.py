#!/usr/bin/env python3
"""Блочные руки: заменяет реалистичные руки в .glb на прямоугольные блоки, привязанные к тем же костям.

Скелет, камера, анимации, материалы и текстуры остаются в файле как были (байт в байт): меняется только сетка рук.
Блок на каждую кость строится по размеру той части руки, которая к этой кости привязана, поэтому вся анимация
(пальцы, кисть, предплечье) двигает блоки так же, как двигала реалистичные руки. Ничего ставить не нужно, только Python 3.

Как пользоваться (из любой папки; путь с пробелами берите в кавычки):

  1. Посмотреть, что внутри файла (ничего не меняет, это можно прислать мне, если что-то непонятно):
       python tools/blocky_hands.py руки.glb --list

  2. Сделать блочные руки (исходный файл не трогается, результат рядом: руки_blocky.glb):
       python tools/blocky_hands.py руки.glb

  3. Если нужно, можно настроить (всё необязательно):
       --nodes Hand,Arm      только узлы с такими частями имени (по умолчанию все сетки со скелетом)
       --merge "Finger|Thumb"  кости с такими именами сливаются с родительской: пальцы входят в блок кисти
                             (руки «как у Стива»: кисть одним блоком, без пальцев)
       --min-verts 6         кость, к которой привязано меньше вершин, отдаёт их родительской кости
       --pad 0.002           запас вокруг каждого блока (в единицах модели, обычно метры)
       --scale "Finger=0.8"  уменьшить (или увеличить) блоки костей с таким именем, можно повторять ключ
       --keep "Sleeve|Glove" части сетки с такими именами материалов остаются без замены (рукава, перчатки)
       --color C99A74        цвет блоков (красный-зелёный-синий, шесть символов)
       --texture кожа.png    своя маленькая текстура на блоки (пиксельная, ставится без сглаживания)
       -o файл.glb           куда сохранить результат

Развёртка (UV): у каждого блока одинаковая «крестовина» на всю текстуру (верх, низ и четыре боковых стороны), так что
одну маленькую картинку 16 на 12 клеток, нарисованную как развёртка кубика, можно использовать на всех блоках сразу.

Что скрипт проверяет после записи: скелет, камеры, анимации, узлы и остальные материалы не изменились, прежние данные файла
лежат на прежних местах, все ссылки внутри файла правильные. Если что-то не так, он напишет об этом.
Если в сетке рук есть формы-ключи (shape keys), они пропадут (блоки ими не двигаются): скрипт скажет об этом.
"""
import argparse
import json
import math
import os
import re
import struct
import sys

COMPONENT = {5120: ("b", 127.0), 5121: ("B", 255.0), 5122: ("h", 32767.0), 5123: ("H", 65535.0), 5125: ("I", None), 5126: ("f", None)}
TYPE_N = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT2": 4, "MAT3": 9, "MAT4": 16}
JSON_CHUNK = 0x4E4F534A
BIN_CHUNK = 0x004E4942

# грани блока: четыре угла (индекс угла = x + 2 * y + 4 * z, где 0 это минимум, 1 максимум), порядок против часовой стрелки снаружи
FACES = [
    ("+X", (1, 3, 7, 5)),
    ("-X", (0, 4, 6, 2)),
    ("+Y", (2, 6, 7, 3)),
    ("-Y", (0, 1, 5, 4)),
    ("+Z", (4, 5, 7, 6)),
    ("-Z", (0, 2, 3, 1)),
]
# куда на развёртке-крестовине (4 клетки в ширину, 3 в высоту) ложится каждая грань: (столбец, строка)
UV_CELL = {"+Y": (1, 0), "-X": (0, 1), "+Z": (1, 1), "+X": (2, 1), "-Z": (3, 1), "-Y": (1, 2)}


class GlbError(Exception):
    pass


# ---------------------------------------------------------------------------------------------------- файл .glb

def load_glb(path):
    """Возвращает (json, двоичная часть, версия). Двоичная часть берётся целиком, вместе с выравниванием."""
    with open(path, "rb") as f:
        data = f.read()
    if data[:4] != b"glTF":
        raise GlbError("это не .glb (нет заголовка glTF): " + path)
    version = struct.unpack("<I", data[4:8])[0]
    pos = 12
    js = None
    blob = None
    while pos + 8 <= len(data):
        size, kind = struct.unpack("<II", data[pos:pos + 8])
        chunk = data[pos + 8:pos + 8 + size]
        if kind == JSON_CHUNK:
            js = json.loads(chunk.decode("utf-8"))
        elif kind == BIN_CHUNK and blob is None:
            blob = chunk
        pos += 8 + size
    if js is None:
        raise GlbError("в файле нет JSON-части")
    if blob is None:
        raise GlbError("в файле нет двоичной части (данные лежат отдельными файлами, нужен .glb со всем внутри)")
    buffers = js.get("buffers", [])
    if len(buffers) != 1 or "uri" in buffers[0]:
        raise GlbError("поддерживается только .glb с одним буфером внутри файла (экспорт glTF Binary из Blender)")
    return js, blob, version


def save_glb(path, js, blob):
    body = json.dumps(js, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    body += b" " * (-len(body) % 4)
    blob = blob + b"\0" * (-len(blob) % 4)
    total = 12 + 8 + len(body) + 8 + len(blob)
    with open(path, "wb") as f:
        f.write(b"glTF" + struct.pack("<II", 2, total))
        f.write(struct.pack("<II", len(body), JSON_CHUNK) + body)
        f.write(struct.pack("<II", len(blob), BIN_CHUNK) + blob)


def read_accessor(js, blob, idx):
    """Значения акцессора списком кортежей (целые «нормализованные» числа приводятся к 0..1)."""
    a = js["accessors"][idx]
    if "sparse" in a:
        raise GlbError("в файле есть «разреженные» данные (sparse): при экспорте из Blender отключите «Sparse Accessors»")
    fmt, norm = COMPONENT[a["componentType"]]
    n = TYPE_N[a["type"]]
    count = a["count"]
    if "bufferView" not in a:
        return [tuple([0.0] * n) for _ in range(count)]
    bv = js["bufferViews"][a["bufferView"]]
    start = bv.get("byteOffset", 0) + a.get("byteOffset", 0)
    size = struct.calcsize("<" + fmt)
    stride = bv.get("byteStride") or size * n
    st = struct.Struct("<" + fmt * n)
    out = []
    for i in range(count):
        t = st.unpack_from(blob, start + i * stride)
        if a.get("normalized") and norm:
            t = tuple(max(-1.0, v / norm) for v in t)
        out.append(t)
    return out


# ---------------------------------------------------------------------------------------------------- матрицы 4x4 (по столбцам, как в glTF)

def mat_inv(m):
    a = [[float(m[c * 4 + r]) for c in range(4)] + [1.0 if r == k else 0.0 for k in range(4)] for r in range(4)]
    for col in range(4):
        piv = max(range(col, 4), key=lambda r: abs(a[r][col]))
        if abs(a[piv][col]) < 1e-12:
            raise GlbError("матрица кости не обратима (нулевой масштаб?)")
        a[col], a[piv] = a[piv], a[col]
        d = a[col][col]
        a[col] = [v / d for v in a[col]]
        for r in range(4):
            if r != col and a[r][col]:
                f = a[r][col]
                a[r] = [a[r][k] - f * a[col][k] for k in range(8)]
    return [a[r][4 + c] for c in range(4) for r in range(4)]


def apply(m, p):
    return (m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12],
            m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13],
            m[2] * p[0] + m[6] * p[1] + m[10] * p[2] + m[14])


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def normalize(v):
    n = math.sqrt(dot(v, v)) or 1.0
    return (v[0] / n, v[1] / n, v[2] / n)


# ---------------------------------------------------------------------------------------------------- устройство модели

class Rig:
    """Узлы, родители и скелеты файла."""

    def __init__(self, js):
        self.js = js
        self.nodes = js.get("nodes", [])
        self.parent = {}
        for i, n in enumerate(self.nodes):
            for c in n.get("children", []):
                self.parent[c] = i

    def node_name(self, i):
        return self.nodes[i].get("name") or ("узел %d" % i)

    def skinned_nodes(self):
        return [i for i, n in enumerate(self.nodes) if "mesh" in n and "skin" in n]

    def joint_info(self, skin_index):
        """Для скелета: имена костей, номер родительской кости (или None) и глубина."""
        skin = self.js["skins"][skin_index]
        joints = skin["joints"]
        at = {node: k for k, node in enumerate(joints)}
        names, parents, depths = [], [], []
        for k, node in enumerate(joints):
            names.append(self.node_name(node))
            p = self.parent.get(node)
            while p is not None and p not in at:
                p = self.parent.get(p)
            parents.append(at[p] if p is not None else None)
        for k in range(len(joints)):
            d, cur = 0, parents[k]
            while cur is not None:
                d += 1
                cur = parents[cur]
            depths.append(d)
        return names, parents, depths


def inverse_bind(js, blob, skin_index):
    skin = js["skins"][skin_index]
    n = len(skin["joints"])
    if "inverseBindMatrices" not in skin:
        return [[1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 1.0] for _ in range(n)]
    return [list(m) for m in read_accessor(js, blob, skin["inverseBindMatrices"])]


def primitive_vertices(js, blob, prim):
    """Положения вершин и влияния костей: список (положение, [(кость, вес), ...])."""
    attrs = prim["attributes"]
    if "POSITION" not in attrs:
        return []
    pos = read_accessor(js, blob, attrs["POSITION"])
    sets = []
    for s in range(4):
        if "JOINTS_%d" % s in attrs and "WEIGHTS_%d" % s in attrs:
            sets.append((read_accessor(js, blob, attrs["JOINTS_%d" % s]), read_accessor(js, blob, attrs["WEIGHTS_%d" % s])))
    out = []
    for v in range(len(pos)):
        infl = []
        for joints, weights in sets:
            for k in range(4):
                if weights[v][k] > 0:
                    infl.append((int(joints[v][k]), weights[v][k]))
        out.append((pos[v], infl))
    return out


# ---------------------------------------------------------------------------------------------------- отчёт --list

def describe(path, js, blob, rig, version):
    print("Файл: %s (%.1f МБ), glTF %s" % (path, os.path.getsize(path) / 1048576.0, version))
    images = js.get("images", [])
    img_bytes = sum(js["bufferViews"][i["bufferView"]]["byteLength"] for i in images if "bufferView" in i)
    print("Данные: %.1f МБ, из них картинки (текстуры) %.1f МБ, картинок %d" % (len(blob) / 1048576.0, img_bytes / 1048576.0, len(images)))
    print("Материалов %d, сеток %d, скелетов %d, анимаций %d, камер %d" % (len(js.get("materials", [])), len(js.get("meshes", [])),
                                                                         len(js.get("skins", [])), len(js.get("animations", [])), len(js.get("cameras", []))))
    print("\nУзлы (дерево сцены; [сетка], [скелет], [камера]):")
    roots = [s for sc in js.get("scenes", []) for s in sc.get("nodes", [])] or [i for i in range(len(rig.nodes)) if i not in rig.parent]

    def walk(i, depth):
        n = rig.nodes[i]
        tags = "".join(t for t, k in (("[сетка]", "mesh"), ("[скелет]", "skin"), ("[камера]", "camera")) if k in n)
        if depth < 6 or tags:
            print("  " * depth + "- " + rig.node_name(i) + (" " + tags if tags else ""))
        for c in n.get("children", []):
            walk(c, depth + 1)

    seen = set()
    for r in roots:
        if r not in seen:
            seen.add(r)
            walk(r, 0)
    for si, skin in enumerate(js.get("skins", [])):
        names, parents, depths = rig.joint_info(si)
        print("\nСкелет %d «%s»: костей %d" % (si, skin.get("name", ""), len(names)))
        order = sorted(range(len(names)), key=lambda k: (depths[k], k))
        print("  кости: " + ", ".join(names[k] for k in order[:80]) + (" ..." if len(names) > 80 else ""))
    print("\nСетки со скелетом (их скрипт заменит блоками):")
    found = False
    for i in rig.skinned_nodes():
        mesh = js["meshes"][rig.nodes[i]["mesh"]]
        verts = tris = 0
        mats = []
        for prim in mesh["primitives"]:
            verts += js["accessors"][prim["attributes"]["POSITION"]]["count"]
            tris += (js["accessors"][prim["indices"]]["count"] if "indices" in prim else js["accessors"][prim["attributes"]["POSITION"]]["count"]) // 3
            mats.append(js["materials"][prim["material"]].get("name", "материал %d" % prim["material"]) if "material" in prim else "без материала")
        morph = " (есть формы-ключи!)" if any("targets" in p for p in mesh["primitives"]) else ""
        print("  - узел «%s», сетка «%s»: вершин %d, треугольников %d, материалы: %s%s" % (rig.node_name(i), mesh.get("name", ""), verts, tris, ", ".join(mats), morph))
        found = True
    if not found:
        print("  нет ни одной (руки не привязаны к костям: движение, вероятно, записано на самих объектах; покажите мне этот вывод)")
    for a in js.get("animations", []):
        paths = {}
        end = 0.0
        for ch in a["channels"]:
            paths[ch["target"]["path"]] = paths.get(ch["target"]["path"], 0) + 1
            smp = a["samplers"][ch["sampler"]]
            acc = js["accessors"][smp["input"]]
            if "max" in acc:
                end = max(end, acc["max"][0])
        print("\nАнимация «%s»: %.2f с, каналов %d (%s)" % (a.get("name", ""), end, len(a["channels"]), ", ".join("%s %d" % kv for kv in sorted(paths.items()))))
    for i, c in enumerate(js.get("cameras", [])):
        print("Камера %d «%s»: %s" % (i, c.get("name", ""), c.get("type", "")))


# ---------------------------------------------------------------------------------------------------- построение блоков

class Box:
    def __init__(self, joint, name, lo, hi, count):
        self.joint = joint
        self.name = name
        self.lo = lo
        self.hi = hi
        self.count = count

    def size(self):
        return tuple(self.hi[k] - self.lo[k] for k in range(3))


def plan_boxes(vertices, names, parents, depths, ibm, opts):
    """Какие блоки нужны: по доминирующей кости каждой вершины, с объединением мелких и «пальцевых» костей."""
    merge = re.compile(opts.merge) if opts.merge else None

    def target(k):
        while merge and merge.search(names[k]) and parents[k] is not None:
            k = parents[k]
        return k

    groups = {}
    for pos, infl in vertices:
        if not infl:
            continue
        joint = max(infl, key=lambda t: t[1])[0]
        if joint >= len(names):
            raise GlbError("вершина привязана к кости %d, а в скелете их %d" % (joint, len(names)))
        groups.setdefault(target(joint), []).append(pos)
    # кости, к которым привязано слишком мало вершин, отдают их родителю (сначала самые глубокие)
    for k in sorted(list(groups), key=lambda j: -depths[j]):
        if len(groups.get(k, [])) < opts.min_verts and parents[k] is not None:
            groups.setdefault(parents[k], []).extend(groups.pop(k))
    scales = []
    for item in opts.scale:
        if "=" not in item:
            raise GlbError("ключ --scale нужен в виде ИМЯ=число, например --scale \"Finger=0.8\"")
        pattern, factor = item.rsplit("=", 1)
        scales.append((re.compile(pattern), float(factor)))
    boxes = []
    for k in sorted(groups):
        local = [apply(ibm[k], p) for p in groups[k]]
        lo = [min(p[a] for p in local) for a in range(3)]
        hi = [max(p[a] for p in local) for a in range(3)]
        factor = 1.0
        for rx, f in scales:
            if rx.search(names[k]):
                factor *= f
        for a in range(3):
            half = (hi[a] - lo[a]) / 2.0 * factor + opts.pad
            half = max(half, opts.min_size / 2.0)
            mid = (hi[a] + lo[a]) / 2.0
            lo[a], hi[a] = mid - half, mid + half
        boxes.append(Box(k, names[k], tuple(lo), tuple(hi), len(local)))
    return boxes


def box_geometry(box, inv_ibm):
    """Вершины, нормали, развёртка и индексы блока в пространстве сетки (24 вершины, 12 треугольников)."""
    xs, ys, zs = (box.lo[0], box.hi[0]), (box.lo[1], box.hi[1]), (box.lo[2], box.hi[2])
    corners = [apply(inv_ibm, (xs[i & 1], ys[(i >> 1) & 1], zs[(i >> 2) & 1])) for i in range(8)]
    centre = tuple(sum(c[a] for c in corners) / 8.0 for a in range(3))
    pos, nrm, uv, idx = [], [], [], []
    for name, quad in FACES:
        pts = [corners[i] for i in quad]
        fc = tuple(sum(p[a] for p in pts) / 4.0 for a in range(3))
        n = cross(sub(pts[1], pts[0]), sub(pts[2], pts[0]))
        if dot(n, sub(fc, centre)) < 0:  # матрица кости с зеркальным отражением: порядок обхода переворачиваем, чтобы грань смотрела наружу
            pts = [pts[0], pts[3], pts[2], pts[1]]
            n = cross(sub(pts[1], pts[0]), sub(pts[2], pts[0]))
        n = normalize(n)
        col, row = UV_CELL[name]
        u0, u1, v0, v1 = col / 4.0, (col + 1) / 4.0, row / 3.0, (row + 1) / 3.0
        base = len(pos)
        for p, t in zip(pts, ((u0, v1), (u1, v1), (u1, v0), (u0, v0))):
            pos.append(p)
            nrm.append(n)
            uv.append(t)
        idx += [base, base + 1, base + 2, base, base + 2, base + 3]
    return pos, nrm, uv, idx


class Appender:
    """Дописывает данные в конец двоичной части и ведёт список bufferViews и accessors."""

    def __init__(self, js, blob):
        self.js = js
        self.blob = bytearray(blob)
        js.setdefault("bufferViews", [])
        js.setdefault("accessors", [])

    def view(self, data, target=None):
        self.blob += b"\0" * (-len(self.blob) % 4)
        bv = {"buffer": 0, "byteOffset": len(self.blob), "byteLength": len(data)}
        if target:
            bv["target"] = target
        self.blob += data
        self.js["bufferViews"].append(bv)
        return len(self.js["bufferViews"]) - 1

    def accessor(self, data, component, kind, count, target=None, normalized=False, minmax=None):
        acc = {"bufferView": self.view(data, target), "componentType": component, "count": count, "type": kind}
        if normalized:
            acc["normalized"] = True
        if minmax:
            acc["min"], acc["max"] = minmax
        self.js["accessors"].append(acc)
        return len(self.js["accessors"]) - 1


def build_primitive(app, boxes, inv_ibms, joint_count, material):
    pos, nrm, uv, idx, jts = [], [], [], [], []
    for box in boxes:
        p, n, t, i = box_geometry(box, inv_ibms[box.joint])
        base = len(pos)
        pos += p
        nrm += n
        uv += t
        idx += [base + v for v in i]
        jts += [box.joint] * len(p)
    count = len(pos)
    lo = [min(p[a] for p in pos) for a in range(3)]
    hi = [max(p[a] for p in pos) for a in range(3)]
    a_pos = app.accessor(struct.pack("<%df" % (count * 3), *[c for p in pos for c in p]), 5126, "VEC3", count, 34962, minmax=(lo, hi))
    a_nrm = app.accessor(struct.pack("<%df" % (count * 3), *[c for p in nrm for c in p]), 5126, "VEC3", count, 34962)
    a_uv = app.accessor(struct.pack("<%df" % (count * 2), *[c for p in uv for c in p]), 5126, "VEC2", count, 34962)
    if joint_count < 256:
        a_j = app.accessor(b"".join(struct.pack("<4B", j, 0, 0, 0) for j in jts), 5121, "VEC4", count, 34962)
    else:
        a_j = app.accessor(b"".join(struct.pack("<4H", j, 0, 0, 0) for j in jts), 5123, "VEC4", count, 34962)
    a_w = app.accessor(struct.pack("<%df" % (count * 4), *([1.0, 0.0, 0.0, 0.0] * count)), 5126, "VEC4", count, 34962)
    if count < 65536:
        a_i = app.accessor(struct.pack("<%dH" % len(idx), *idx), 5123, "SCALAR", len(idx), 34963)
    else:
        a_i = app.accessor(struct.pack("<%dI" % len(idx), *idx), 5125, "SCALAR", len(idx), 34963)
    return {"attributes": {"POSITION": a_pos, "NORMAL": a_nrm, "TEXCOORD_0": a_uv, "JOINTS_0": a_j, "WEIGHTS_0": a_w}, "indices": a_i, "material": material, "mode": 4}


def add_material(js, app, color_hex, texture_path):
    js.setdefault("materials", [])
    rgb = [int(color_hex[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]
    pbr = {"baseColorFactor": rgb + [1.0], "metallicFactor": 0.0, "roughnessFactor": 0.9}
    if texture_path:
        with open(texture_path, "rb") as f:
            png = f.read()
        if png[:8] != b"\x89PNG\r\n\x1a\n":
            raise GlbError("для --texture нужен файл PNG")
        js.setdefault("images", []).append({"name": "blocky_hands", "bufferView": app.view(png), "mimeType": "image/png"})
        js.setdefault("samplers", []).append({"magFilter": 9728, "minFilter": 9728, "wrapS": 33071, "wrapT": 33071})  # без сглаживания: пиксели чёткие
        js.setdefault("textures", []).append({"sampler": len(js["samplers"]) - 1, "source": len(js["images"]) - 1})
        pbr["baseColorTexture"] = {"index": len(js["textures"]) - 1}
        pbr["baseColorFactor"] = [1.0, 1.0, 1.0, 1.0]
    js["materials"].append({"name": "blocky_hands", "pbrMetallicRoughness": pbr})
    return len(js["materials"]) - 1


# ---------------------------------------------------------------------------------------------------- замена и проверка

def convert(js, blob, opts):
    """Возвращает (новый json, новая двоичная часть, отчёт по блокам)."""
    rig = Rig(js)
    wanted = [w.strip().lower() for w in opts.nodes.split(",")] if opts.nodes else None
    chosen = [i for i in rig.skinned_nodes() if not wanted or any(w in rig.node_name(i).lower() for w in wanted)]
    if not chosen:
        raise GlbError("не нашёл сеток со скелетом" + (" с такими именами" if wanted else "") + ": запустите с ключом --list и посмотрите")
    new = json.loads(json.dumps(js))
    app = Appender(new, blob)
    material = add_material(new, app, opts.color, opts.texture)
    keep = re.compile(opts.keep) if opts.keep else None
    done_meshes = {}
    report = []
    lost_morph = False
    for i in chosen:
        mesh_index = rig.nodes[i]["mesh"]
        skin_index = rig.nodes[i]["skin"]
        if mesh_index in done_meshes:
            if done_meshes[mesh_index] != skin_index:
                report.append("ПРОПУЩЕН узел «%s»: его сетка используется с другим скелетом" % rig.node_name(i))
            continue
        done_meshes[mesh_index] = skin_index
        names, parents, depths = rig.joint_info(skin_index)
        ibm = inverse_bind(js, blob, skin_index)
        inv = [mat_inv(m) for m in ibm]
        mesh = new["meshes"][mesh_index]
        vertices, kept = [], []
        for prim in mesh["primitives"]:
            mat_name = js["materials"][prim["material"]].get("name", "") if "material" in prim else ""
            if keep and keep.search(mat_name):
                kept.append(prim)
            elif prim.get("mode", 4) == 4 and "JOINTS_0" in prim["attributes"]:
                vertices += primitive_vertices(js, blob, prim)
        if not vertices:
            report.append("ПРОПУЩЕНА сетка «%s»: в ней нет вершин, привязанных к костям" % mesh.get("name", ""))
            continue
        boxes = plan_boxes(vertices, names, parents, depths, ibm, opts)
        prim = build_primitive(app, boxes, inv, len(names), material)
        if any("targets" in p for p in mesh["primitives"]):
            lost_morph = True
        mesh["primitives"] = kept + [prim]
        mesh.pop("weights", None)
        report.append("Сетка «%s» (узел «%s»): было вершин %d, стало блоков %d. Размеры блоков по осям кости (сантиметры, если модель в метрах):" %
                      (mesh.get("name", ""), rig.node_name(i), len(vertices), len(boxes)))
        for b in boxes:
            s = b.size()
            report.append("    %-28s %5d вершин  %6.1f x %5.1f x %5.1f" % (b.name, b.count, s[0] * 100, s[1] * 100, s[2] * 100))
    if lost_morph:
        removed = 0
        replaced_nodes = {i for i in chosen if rig.nodes[i]["mesh"] in done_meshes}
        for anim in new.get("animations", []):
            before = len(anim["channels"])
            anim["channels"] = [c for c in anim["channels"] if not (c["target"]["path"] == "weights" and c["target"].get("node") in replaced_nodes)]
            removed += before - len(anim["channels"])
        report.append("ВНИМАНИЕ: у рук были формы-ключи (shape keys): они пропали вместе с прежней сеткой, убрано каналов анимации форм: %d" % removed)
    new["buffers"][0]["byteLength"] = len(app.blob)
    return new, bytes(app.blob), report


def verify(old_js, old_blob, new_js, new_blob):
    """Что не изменилось: возвращает список строк «ок» и «внимание»."""
    out = []
    ok = True
    if new_blob[:len(old_blob)] == old_blob:
        out.append("ок: все прежние данные файла (анимации, кости, текстуры) лежат на прежних местах без изменений")
    else:
        ok = False
        out.append("ВНИМАНИЕ: прежние данные файла изменились")
    changed = {"meshes", "accessors", "bufferViews", "buffers", "materials", "images", "textures", "samplers", "animations"}
    for key in old_js:
        if key not in changed and old_js[key] != new_js.get(key):
            ok = False
            out.append("ВНИМАНИЕ: изменился раздел «%s»" % key)
    for key in ("accessors", "bufferViews", "materials", "images", "textures", "samplers"):
        o = old_js.get(key, [])
        if new_js.get(key, [])[:len(o)] != o:
            ok = False
            out.append("ВНИМАНИЕ: изменились прежние записи в «%s»" % key)
    differing = [i for i, m in enumerate(old_js.get("meshes", [])) if new_js["meshes"][i] != m]
    for i in differing:
        o, n = old_js["meshes"][i], new_js["meshes"][i]
        rest = {k for k in set(o) | set(n) if k not in ("primitives", "weights") and o.get(k) != n.get(k)}
        if rest:
            ok = False
            out.append("ВНИМАНИЕ: у сетки %d изменилось не только содержимое: %s" % (i, ", ".join(sorted(rest))))
    if old_js.get("animations", []) != new_js.get("animations", []):
        out.append("инфо: список каналов анимации изменился (убраны каналы форм-ключей)")
    else:
        out.append("ок: анимации (%d), узлы (%d), скелеты (%d), камеры (%d) не изменились" % (len(old_js.get("animations", [])), len(old_js.get("nodes", [])),
                                                                                           len(old_js.get("skins", [])), len(old_js.get("cameras", []))))
    out.append("ок: изменены только сетки: %s" % (", ".join(str(i) for i in differing) or "нет"))
    # ссылки внутри файла
    n_acc, n_bv, n_mat = len(new_js["accessors"]), len(new_js["bufferViews"]), len(new_js.get("materials", []))
    for acc in new_js["accessors"]:
        if "bufferView" in acc and acc["bufferView"] >= n_bv:
            ok = False
            out.append("ВНИМАНИЕ: акцессор ссылается на несуществующий bufferView")
    for bv in new_js["bufferViews"]:
        if bv["byteOffset"] + bv["byteLength"] > len(new_blob):
            ok = False
            out.append("ВНИМАНИЕ: bufferView выходит за границы данных")
    for mesh in new_js["meshes"]:
        for prim in mesh["primitives"]:
            refs = list(prim["attributes"].values()) + ([prim["indices"]] if "indices" in prim else [])
            if any(r >= n_acc for r in refs) or ("material" in prim and prim["material"] >= n_mat):
                ok = False
                out.append("ВНИМАНИЕ: сетка ссылается на несуществующие данные")
    out.append("ок: все ссылки внутри файла в порядке" if ok else "ВНИМАНИЕ: есть проблемы, не используйте этот файл и пришлите мне вывод")
    return out


def main(argv=None):
    ap = argparse.ArgumentParser(description="Заменить реалистичные руки в .glb на блоки, привязанные к тем же костям (остальное не меняется)")
    ap.add_argument("input", help="исходный .glb (он не изменяется)")
    ap.add_argument("-o", "--output", help="куда сохранить результат (по умолчанию рядом: имя_blocky.glb)")
    ap.add_argument("--list", action="store_true", help="только показать, что внутри файла")
    ap.add_argument("--nodes", help="части имён узлов с руками через запятую (по умолчанию все сетки со скелетом)")
    ap.add_argument("--merge", help="регулярное выражение: кости с такими именами сливаются с родительской (например \"Finger|Thumb\")")
    ap.add_argument("--min-verts", type=int, default=6, help="кость с меньшим числом вершин отдаёт их родителю (по умолчанию 6)")
    ap.add_argument("--pad", type=float, default=0.0, help="запас вокруг блока в единицах модели (обычно метры)")
    ap.add_argument("--min-size", type=float, default=0.004, help="наименьший размер блока по любой оси (по умолчанию 0.004)")
    ap.add_argument("--scale", action="append", default=[], help="ИМЯ=число: изменить размер блоков костей с таким именем (можно повторять)")
    ap.add_argument("--keep", help="регулярное выражение по именам материалов: такие части сетки остаются без замены")
    ap.add_argument("--color", default="C99A74", help="цвет блоков, шесть символов (по умолчанию тон кожи)")
    ap.add_argument("--texture", help="PNG-текстура на блоки (развёртка-крестовина)")
    opts = ap.parse_args(argv)
    if not re.fullmatch(r"[0-9A-Fa-f]{6}", opts.color):
        sys.exit("--color: нужны шесть символов 0-9 и A-F, например C99A74")
    try:
        js, blob, version = load_glb(opts.input)
        rig = Rig(js)
        if opts.list:
            describe(opts.input, js, blob, rig, version)
            return 0
        output = opts.output or os.path.splitext(opts.input)[0] + "_blocky.glb"
        if os.path.abspath(output) == os.path.abspath(opts.input):
            sys.exit("результат нельзя сохранять поверх исходного файла")
        new_js, new_blob, report = convert(js, blob, opts)
        save_glb(output, new_js, new_blob)
        check_js, check_blob, _ = load_glb(output)
        lines = verify(js, blob, check_js, check_blob)
    except GlbError as e:
        sys.exit("Ошибка: " + str(e))
    print("\n".join(report))
    print("\nПроверка результата:")
    print("\n".join("  " + s for s in lines))
    print("\nГотово: %s (%.1f МБ). Исходный файл не изменён." % (output, os.path.getsize(output) / 1048576.0))
    return 0


if __name__ == "__main__":
    sys.exit(main())
