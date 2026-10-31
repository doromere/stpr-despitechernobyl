#!/usr/bin/env python3
"""Проверка файла .glb перед тем, как ставить его в игру: что внутри и что может пойти не так.

Запуск из корня проекта (больше ничего ставить не нужно, только Python):
    python tools/check_glb.py art/props/box_1.glb
    python tools/check_glb.py art/props/*.glb          (несколько файлов)

Что показывает:
  - размер модели в метрах (в игре 1 метр это 1 блок) и где у неё «пол»;
  - сколько вершин и треугольников, сколько материалов и текстур (и какого размера);
  - есть ли развёртка (UV) и нормали, выходит ли развёртка за квадрат 0..1;
  - есть ли скелет, анимации (имена, длительность, сколько каналов) и камеры;
  - недопримененные масштаб и поворот на объектах (частая причина «модель вышла не того размера»).
Строки: «ок» всё хорошо, «внимание» стоит посмотреть, «инфо» просто сведения. Ничего не меняет в файлах.
"""
import json
import math
import struct
import sys

COMPONENTS = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}


def load_glb(path):
    data = open(path, "rb").read()
    if data[:4] != b"glTF":
        raise SystemExit("это не .glb (нет заголовка glTF): " + path)
    version, length = struct.unpack("<II", data[4:12])
    pos = 12
    js = None
    blob = b""
    while pos + 8 <= len(data):
        size, kind = struct.unpack("<II", data[pos:pos + 8])
        chunk = data[pos + 8:pos + 8 + size]
        if kind == 0x4E4F534A:
            js = json.loads(chunk.decode("utf-8"))
        elif kind == 0x004E4942:
            blob = chunk
        pos += 8 + size
    if js is None:
        raise SystemExit("в файле нет JSON-части: " + path)
    return js, blob, version, len(data)


def mat_mul(a, b):
    # матрицы 4x4 в порядке столбцов (как в glTF)
    return [sum(a[k * 4 + r] * b[c * 4 + k] for k in range(4)) for c in range(4) for r in range(4)]


def node_matrix(node):
    if "matrix" in node:
        return list(node["matrix"])
    t = node.get("translation", [0, 0, 0])
    q = node.get("rotation", [0, 0, 0, 1])
    s = node.get("scale", [1, 1, 1])
    x, y, z, w = q
    r = [
        1 - 2 * (y * y + z * z), 2 * (x * y + z * w), 2 * (x * z - y * w), 0,
        2 * (x * y - z * w), 1 - 2 * (x * x + z * z), 2 * (y * z + x * w), 0,
        2 * (x * z + y * w), 2 * (y * z - x * w), 1 - 2 * (x * x + y * y), 0,
        0, 0, 0, 1,
    ]
    for i in range(3):
        r[i] *= s[0]
        r[4 + i] *= s[1]
        r[8 + i] *= s[2]
    r[12], r[13], r[14] = t
    return r


def transform(m, p):
    return [m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12], m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13], m[2] * p[0] + m[6] * p[1] + m[10] * p[2] + m[14]]


def image_size(data):
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        return struct.unpack(">II", data[16:24]), "PNG"
    if data[:2] == b"\xff\xd8":
        i = 2
        while i + 9 < len(data):
            if data[i] != 0xFF:
                i += 1
                continue
            marker = data[i + 1]
            if marker in (0xC0, 0xC1, 0xC2):
                h, w = struct.unpack(">HH", data[i + 5:i + 9])
                return (w, h), "JPEG"
            i += 2 + struct.unpack(">H", data[i + 2:i + 4])[0]
    return None, "?"


class Report:
    def __init__(self):
        self.warnings = 0

    def ok(self, text):
        print("  ок        " + text)

    def warn(self, text):
        self.warnings += 1
        print("  внимание  " + text)

    def info(self, text):
        print("  инфо      " + text)


def check(path):
    js, blob, version, size = load_glb(path)
    rep = Report()
    nodes = js.get("nodes", [])
    meshes = js.get("meshes", [])
    accessors = js.get("accessors", [])
    print("\n=== %s (%.1f МБ, glTF %s, %s) ===" % (path, size / 1048576.0, js.get("asset", {}).get("version", "?"), js.get("asset", {}).get("generator", "программа неизвестна")))

    # --- геометрия: обход узлов с матрицами
    parents = {}
    for i, n in enumerate(nodes):
        for c in n.get("children", []):
            parents[c] = i

    def world(i):
        m = node_matrix(nodes[i])
        while i in parents:
            i = parents[i]
            m = mat_mul(node_matrix(nodes[i]), m)
        return m

    lo = [1e30] * 3
    hi = [-1e30] * 3
    verts = tris = prims = 0
    no_uv = no_normal = 0
    uv_out = False
    for i, n in enumerate(nodes):
        if "mesh" not in n:
            continue
        m = world(i)
        for p in meshes[n["mesh"]].get("primitives", []):
            prims += 1
            attrs = p.get("attributes", {})
            if "POSITION" not in attrs:
                continue
            acc = accessors[attrs["POSITION"]]
            verts += acc["count"]
            idx = p.get("indices")
            tris += (accessors[idx]["count"] if idx is not None else acc["count"]) // 3
            if "min" in acc and "max" in acc:
                for cx in (acc["min"][0], acc["max"][0]):
                    for cy in (acc["min"][1], acc["max"][1]):
                        for cz in (acc["min"][2], acc["max"][2]):
                            w = transform(m, [cx, cy, cz])
                            for k in range(3):
                                lo[k] = min(lo[k], w[k])
                                hi[k] = max(hi[k], w[k])
            if "TEXCOORD_0" not in attrs:
                no_uv += 1
            else:
                uv = accessors[attrs["TEXCOORD_0"]]
                if "min" in uv and "max" in uv and (min(uv["min"]) < -0.01 or max(uv["max"]) > 1.01):
                    uv_out = True
            if "NORMAL" not in attrs:
                no_normal += 1
    if verts == 0:
        rep.warn("в файле нет геометрии (сеток)")
    else:
        dx, dy, dz = (hi[k] - lo[k] for k in range(3))
        rep.info("форм (примитивов): %d, вершин: %d, треугольников: %d" % (prims, verts, tris))
        rep.info("размер: %.3f x %.3f x %.3f м (ширина x высота x глубина); в игре 1 метр это 1 блок" % (dx, dy, dz))
        biggest = max(dx, dy, dz)
        if biggest < 0.05:
            rep.warn("модель крошечная (меньше 5 см): вероятно, не применён масштаб или единицы не метры")
        elif biggest > 10:
            rep.warn("модель огромная (больше 10 м): вероятно, единицы не метры или лишний масштаб")
        else:
            rep.ok("размер разумный")
        if abs(lo[1]) > 0.02 and dy > 0:
            rep.info("низ модели на высоте %.3f м; для декора и ящиков импорт сам ставит низ на пол, для оружия и рук это нормально" % lo[1])
        else:
            rep.ok("низ модели на нуле (стоит на полу)")
        if tris > 60000:
            rep.warn("очень много треугольников (%d): для декора в мире лучше до 10 000-20 000, иначе упадёт скорость кадров" % tris)
        elif tris > 20000:
            rep.info("много треугольников (%d): для одного предмета в руках нормально, для декора, которого много, тяжеловато" % tris)
        else:
            rep.ok("треугольников немного (%d)" % tris)
        if no_uv:
            rep.warn("у %d форм нет развёртки (UV): текстура не наложится" % no_uv)
        if uv_out:
            rep.info("развёртка выходит за квадрат 0..1 (текстура повторяется, как у моделей X-Ray): импорт режет такие треугольники сам")
        if no_normal:
            rep.info("у %d форм нет нормалей: освещение будет плоским" % no_normal)

    # --- узлы с непримененным масштабом или поворотом
    scaled = [n.get("name", "?") for n in nodes if "scale" in n and any(abs(v - 1.0) > 1e-4 for v in n["scale"]) and "mesh" in n]
    if scaled:
        rep.warn("на объектах не применён масштаб (%s%s): в Blender выделите объект, Ctrl+A, Scale; иначе размер в игре может отличаться" % (", ".join(scaled[:3]), "..." if len(scaled) > 3 else ""))
    else:
        rep.ok("масштаб на объектах применён")

    # --- материалы и текстуры
    mats = js.get("materials", [])
    textures = js.get("textures", [])
    images = js.get("images", [])
    rep.info("материалов: %d, текстур: %d" % (len(mats), len(images)))
    views = js.get("bufferViews", [])
    for k, im in enumerate(images):
        if "bufferView" in im:
            v = views[im["bufferView"]]
            raw = blob[v.get("byteOffset", 0):v.get("byteOffset", 0) + v["byteLength"]]
            wh, kind = image_size(raw)
        else:
            wh, kind = None, "внешний файл " + str(im.get("uri", "?"))[:40]
        name = im.get("name", "текстура %d" % k)
        if wh:
            w, h = wh
            note = ""
            if (w & (w - 1)) or (h & (h - 1)):
                note += " не степень двойки (лучше 512, 1024, 2048)"
            if max(w, h) > 2048:
                note += " очень большая (игра уменьшает, но файл тяжёлый)"
            line = "%s: %dx%d, %s%s" % (name, w, h, kind, note)
            (rep.warn if note else rep.info)(line)
        else:
            rep.info("%s: %s" % (name, kind))
    plain = [m.get("name", "?") for m in mats if "baseColorTexture" not in m.get("pbrMetallicRoughness", {})]
    if plain and mats:
        rep.info("материалы без текстуры (просто цвет, импорт закрасит их цветом): %s" % ", ".join(plain[:5]))
    blend = [m.get("name", "?") for m in mats if m.get("alphaMode") in ("BLEND", "MASK")]
    if blend:
        rep.info("есть прозрачность (BLEND или MASK) у: %s" % ", ".join(blend[:5]))

    # --- скелет, анимации, камеры
    skins = js.get("skins", [])
    if skins:
        rep.info("скелетов: %d (костей: %s): импорт статичных моделей применяет позу покоя" % (len(skins), ", ".join(str(len(s.get("joints", []))) for s in skins)))
    anims = js.get("animations", [])
    if anims:
        for a in anims:
            tmax = 0.0
            for s in a.get("samplers", []):
                acc = accessors[s["input"]]
                if "max" in acc:
                    tmax = max(tmax, acc["max"][0])
            frames = max((accessors[s["input"]]["count"] for s in a.get("samplers", [])), default=0)
            rep.info("анимация «%s»: %.2f с, %d каналов, до %d ключей" % (a.get("name", "без имени"), tmax, len(a.get("channels", [])), frames))
        object_anim = 0
        for a in anims:
            for ch in a.get("channels", []):
                target = ch.get("target", {})
                if "node" in target and "mesh" in nodes[target["node"]] and "skin" not in nodes[target["node"]]:
                    object_anim += 1
        if object_anim:
            rep.info("%d каналов двигают сами объекты (не кости): это нормально для ПДА и оружия, но проверьте экспорт «Always Sample Animations»" % object_anim)
    else:
        rep.info("анимаций нет (для декора это нормально)")
    cams = js.get("cameras", [])
    if cams:
        rep.info("камер в файле: %d (из Blender камера нужна для ПДА и оружия: кадр совпадает с видом камеры)" % len(cams))
    if rep.warnings == 0:
        print("  итог: замечаний нет")
    else:
        print("  итог: замечаний: %d" % rep.warnings)


def main():
    paths = sys.argv[1:]
    if not paths:
        raise SystemExit(__doc__)
    for p in paths:
        try:
            check(p)
        except SystemExit as e:
            print("\n!!! %s" % e)


if __name__ == "__main__":
    main()
