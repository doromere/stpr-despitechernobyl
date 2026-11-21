#!/usr/bin/env python3
"""
Экспорт .blend в .glb без программы Blender (через модуль bpy), с камерой и анимациями.
Нужен, когда автор прислал .blend, а в его .glb чего-то не хватает (например, забыта галочка Include > Cameras).
У автора есть Blender, ему этот скрипт не нужен: он просто экспортирует .glb с нужными галочками.

Установка bpy один раз: см. начало tools/blender_preview.py (версия bpy как у Blender автора, 5.x).

Запуск (из корня проекта):
    bpyenv/bin/python -I tools/blend_to_glb.py сцена.blend выход.glb [--textures-from файл_автора.glb]

--textures-from: текстуры в .blend часто внешние (.dds лежат на компьютере автора) и в облаке не находятся.
Тогда картинки берутся из .glb автора по имени (имя картинки в .glb = имя картинки в .blend, у .dds без «.png»).

Модификатор Build (сетка появляется по граням, например бинт наматывается на руку): в .glb он не попадает, сетка
выгружается целиком. Поэтому скрипт проходит все кадры сцены, смотрит, какие грани уже видны, и записывает в .glb
у этого объекта extras.dcReveal: для каждого треугольника кадр Blender, с которого он виден (-1: не появляется).
tools/prepare_item_anim.py превращает это в «сколько треугольников видно на кадре», игра рисует только их.
--base-color-only: оставить в .glb только цветную текстуру (Base Color и прозрачность). Карты нормалей, металличности,
шероховатости и затенения игре не нужны, а весят много (у антидота 12 из 15 МБ). В самом .blend ничего не меняется.
Подробно: docs/41-item-animations.md.
"""
import argparse
import json
import os
import struct
import sys
import tempfile

try:
    import bpy
except ImportError:
    sys.exit("ОШИБКА: нет модуля bpy (см. начало tools/blender_preview.py)")


def glb_images(path, out_dir):
    """Достаёт картинки из .glb: {имя картинки: путь к сохранённому файлу}."""
    with open(path, "rb") as f:
        data = f.read()
    if data[:4] != b"glTF":
        sys.exit("ОШИБКА: %s не .glb" % path)
    off, js, blob = 12, None, b""
    while off < len(data):
        length, kind = struct.unpack_from("<II", data, off)
        chunk = data[off + 8: off + 8 + length]
        if kind == 0x4E4F534A:
            js = json.loads(chunk.decode("utf-8"))
        elif kind == 0x004E4942:
            blob = chunk
        off += 8 + length
    found = {}
    for i, im in enumerate(js.get("images", [])):
        if "bufferView" not in im:
            continue
        bv = js["bufferViews"][im["bufferView"]]
        raw = blob[bv.get("byteOffset", 0): bv.get("byteOffset", 0) + bv["byteLength"]]
        ext = ".jpg" if im.get("mimeType") == "image/jpeg" else ".png"
        name = im.get("name") or "image%d" % i
        p = os.path.join(out_dir, "img%02d%s" % (i, ext))
        with open(p, "wb") as f:
            f.write(raw)
        found[name] = p
    return found


def build_reveal(obj):
    """Кадр появления каждой грани объекта с модификатором Build (по кадрам сцены). Грань ищется по центру."""
    import mathutils
    sc = bpy.context.scene
    me = obj.data
    kd = mathutils.kdtree.KDTree(len(me.polygons))
    for p in me.polygons:
        kd.insert(p.center, p.index)
    kd.balance()
    appear = [None] * len(me.polygons)
    dg = bpy.context.evaluated_depsgraph_get()
    shrinks = False
    worst = 0.0
    for f in range(sc.frame_start, sc.frame_end + 1):
        sc.frame_set(f)
        ev = obj.evaluated_get(dg)
        m2 = ev.to_mesh()
        visible = set()
        for p in m2.polygons:
            _co, idx, dist = kd.find(p.center)
            worst = max(worst, dist)
            visible.add(idx)
        ev.to_mesh_clear()
        for i in visible:
            if appear[i] is None:
                appear[i] = 0 if f == sc.frame_start else f   # видна с начала сцены: видна всегда
        if any(appear[i] is not None and i not in visible for i in range(len(appear))):
            shrinks = True
    if worst > 1e-4:
        print("ВНИМАНИЕ: %s: грани после модификаторов сдвинуты (до %.4f), сопоставление может ошибаться" % (obj.name, worst))
    if shrinks:
        print("ВНИМАНИЕ: %s: грани не только появляются, но и пропадают; в игре они останутся видны" % obj.name)
    me.calc_loop_triangles()
    tris = []
    for lt in me.loop_triangles:
        c = sum((me.vertices[v].co for v in lt.vertices), mathutils.Vector()) / 3.0
        a = appear[lt.polygon_index]
        tris.append((c, -1 if a is None else a))
    shown = sorted(set(a for a in appear if a is not None))
    print("Build у %s: %d граней, появляются с кадра %s по %s" % (obj.name, len(appear), shown[0] if shown else "-",
                                                                 shown[-1] if shown else "-"))
    return tris


def write_reveal(path, reveal):
    """Дописывает extras.dcReveal в узлы .glb (по имени объекта): кадр появления каждого треугольника, по порядку в .glb."""
    import mathutils
    with open(path, "rb") as f:
        data = f.read()
    off, js, blob = 12, None, b""
    while off < len(data):
        length, kind = struct.unpack_from("<II", data, off)
        chunk = data[off + 8: off + 8 + length]
        if kind == 0x4E4F534A:
            js = json.loads(chunk.decode("utf-8"))
        elif kind == 0x004E4942:
            blob = chunk
        off += 8 + length

    def read(acc_index):
        acc = js["accessors"][acc_index]
        bv = js["bufferViews"][acc["bufferView"]]
        comps = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[acc["type"]]
        fmt = {5126: "f", 5125: "I", 5123: "H", 5121: "B"}[acc["componentType"]]
        size = struct.calcsize(fmt)
        stride = bv.get("byteStride", size * comps)
        base = bv.get("byteOffset", 0) + acc.get("byteOffset", 0)
        return [struct.unpack_from("<" + fmt * comps, blob, base + i * stride) for i in range(acc["count"])]

    for node in js["nodes"]:
        tris = reveal.get(node.get("name"))
        if tris is None or "mesh" not in node:
            continue
        kd = mathutils.kdtree.KDTree(len(tris))
        for i, (c, _a) in enumerate(tris):
            kd.insert((c.x, c.z, -c.y), i)       # Blender (Z вверх) -> glTF (Y вверх), как при экспорте
        kd.balance()
        per_prim, worst = [], 0.0
        for prim in js["meshes"][node["mesh"]]["primitives"]:
            pos = read(prim["attributes"]["POSITION"])
            idx = [v[0] for v in read(prim["indices"])]
            out = []
            for k in range(0, len(idx), 3):
                c = [sum(pos[idx[k + j]][a] for j in range(3)) / 3.0 for a in range(3)]
                _co, i, dist = kd.find(c)
                worst = max(worst, dist)
                out.append(tris[i][1])
            per_prim.append(out)
        node.setdefault("extras", {})["dcReveal"] = per_prim
        print("записано появление граней у %s: %d треугольников (точность сопоставления %.6f)" % (
            node["name"], sum(len(x) for x in per_prim), worst))
    jb = json.dumps(js, separators=(",", ":")).encode("utf-8")
    jb += b" " * ((4 - len(jb) % 4) % 4)
    bb = blob + b"\0" * ((4 - len(blob) % 4) % 4)
    total = 12 + 8 + len(jb) + 8 + len(bb)
    with open(path, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total))
        f.write(struct.pack("<II", len(jb), 0x4E4F534A) + jb)
        f.write(struct.pack("<II", len(bb), 0x004E4942) + bb)


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    ap = argparse.ArgumentParser(description="Экспорт .blend в .glb с камерой")
    ap.add_argument("source")
    ap.add_argument("out")
    ap.add_argument("--textures-from", default="")
    ap.add_argument("--base-color-only", action="store_true")
    args = ap.parse_args(argv)
    bpy.ops.wm.open_mainfile(filepath=os.path.abspath(args.source))
    if args.textures_from:
        tmp = tempfile.mkdtemp(prefix="blend_to_glb_")
        found = glb_images(args.textures_from, tmp)
        for im in bpy.data.images:
            if im.source != "FILE":
                continue
            key = im.name if im.name in found else os.path.splitext(im.name)[0] if os.path.splitext(im.name)[0] in found else None
            if key is None:
                if im.users and im.size[0] == 0:
                    print("нет картинки для %s (в .glb автора её тоже нет, в экспорт не попадёт)" % im.name)
                continue
            im.filepath = found[key]
            im.reload()
            print("текстура %-32s <- %s из .glb автора, %dx%d" % (im.name, key, im.size[0], im.size[1]))
    if args.base_color_only:
        cut = 0
        for mat in bpy.data.materials:
            nt = mat.node_tree
            if nt is None:
                continue
            for link in list(nt.links):
                to = link.to_node
                if to.bl_idname == "ShaderNodeBsdfPrincipled" and link.to_socket.name not in ("Base Color", "Alpha"):
                    nt.links.remove(link)
                    cut += 1
                elif to.bl_idname == "ShaderNodeGroup" and to.node_tree and "gltf" in to.node_tree.name.lower():
                    nt.links.remove(link)   # «glTF Material Output»: затенение (occlusion)
                    cut += 1
        print("только цветные текстуры: отключено связей %d (нормали, металличность, шероховатость, затенение)" % cut)
    sc = bpy.context.scene
    print("сцена %s, кадры %d..%d, %g к/с, камера %s" % (sc.name, sc.frame_start, sc.frame_end, sc.render.fps / sc.render.fps_base,
                                                     sc.camera.name if sc.camera else "нет"))
    reveal = {}
    for o in bpy.data.objects:
        if o.type == "MESH" and any(m.type == "BUILD" and m.show_render for m in o.modifiers):
            reveal[o.name] = build_reveal(o)
    sc.frame_set(sc.frame_start)
    bpy.ops.export_scene.gltf(filepath=os.path.abspath(args.out), export_format="GLB", export_cameras=True,
                              export_lights=False, export_animations=True)
    if reveal:
        write_reveal(os.path.abspath(args.out), reveal)
    print("записано %s (%.2f МБ)" % (args.out, os.path.getsize(args.out) / 1e6))


if __name__ == "__main__":
    main()
