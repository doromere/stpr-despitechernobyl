#!/usr/bin/env python3
"""Проверки для tools/blocky_hands.py на искусственной «руке» со скелетом, камерой, анимацией и текстурой.

Запуск из корня проекта:  python -m unittest tools/test_blocky_hands.py   (или python tools/test_blocky_hands.py)
"""
import contextlib
import io
import json
import math
import os
import struct
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import blocky_hands as bh  # noqa: E402

PNG = (b"\x89PNG\r\n\x1a\n" + b"\0" * 64)  # для проверок хватает заголовка: скрипт текстуру не разбирает


def translation(x, y, z):
    return [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1]


class Glb:
    """Собирает маленький .glb: рука из трёх звеньев (кисть, два сустава пальца), скелет, камера, анимация пальца, текстура."""

    def __init__(self, mirrored=False, two_materials=False, morph=False, skinned=True):
        self.js = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": [0, 4, 5]}], "accessors": [], "bufferViews": [], "buffers": [{"byteLength": 0}]}
        self.blob = bytearray()
        js = self.js
        js["nodes"] = [
            {"name": "Armature", "children": [1], "extras": {"keep": "me"}},
            {"name": "Hand", "translation": [0, 0, 0], "children": [2]},
            {"name": "Finger.1", "translation": [0, 0.1, 0], "children": [3]},
            {"name": "Finger.2", "translation": [0, 0.06, 0]},
            {"name": "HandMesh", "mesh": 0},
            {"name": "Camera", "camera": 0, "translation": [0, 0.3, 1.0]},
        ]
        if skinned:
            js["nodes"][4]["skin"] = 0
        js["cameras"] = [{"name": "Cam", "type": "perspective", "perspective": {"yfov": 0.7, "znear": 0.01, "aspectRatio": 1.7}}]
        # положения костей в позе покоя (мировые) и обратные матрицы привязки
        world_y = [0.0, 0.1, 0.16]
        ibm = []
        for i, y in enumerate(world_y):
            m = translation(0, -y, 0)
            if mirrored and i == 0:
                m[0] = -1.0  # зеркальная кость: масштаб -1 по X
            ibm.append(m)
        ibm_acc = self.accessor(struct.pack("<48f", *[v for m in ibm for v in m]), 5126, "MAT4", 3)
        js["skins"] = [{"name": "Skin", "joints": [1, 2, 3], "inverseBindMatrices": ibm_acc, "skeleton": 1}]
        # сетка: кольца вершин по высоте (положение, веса костей): кисть 0..0.1, палец 0.1..0.21
        rings = [(0.0, {0: 1.0}), (0.05, {0: 1.0}), (0.1, {0: 0.5, 1: 0.5}), (0.13, {1: 1.0}), (0.16, {1: 0.5, 2: 0.5}), (0.2, {2: 1.0}), (0.21, {2: 1.0})]
        half = lambda y: 0.04 if y <= 0.1 else (0.015 if y <= 0.16 else 0.012)  # noqa: E731
        pos, jts, wts = [], [], []
        for y, w in rings:
            h = half(y)
            for sx, sz in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                x = sx * h * (-1 if mirrored else 1)
                pos.append((x, y, sz * h))
                items = sorted(w.items())
                jts.append([k for k, _ in items] + [0] * (4 - len(items)))
                wts.append([v for _, v in items] + [0.0] * (4 - len(items)))
        idx = []
        for r in range(len(rings) - 1):
            for k in range(4):
                a, b = r * 4 + k, r * 4 + (k + 1) % 4
                idx += [a, b, b + 4, a, b + 4, a + 4]
        self.pos = pos
        a_pos = self.accessor(struct.pack("<%df" % (len(pos) * 3), *[c for p in pos for c in p]), 5126, "VEC3", len(pos), minmax=True, target=34962)
        a_j = self.accessor(b"".join(struct.pack("<4B", *j) for j in jts), 5121, "VEC4", len(pos), target=34962)
        a_w = self.accessor(struct.pack("<%df" % (len(pos) * 4), *[c for w in wts for c in w]), 5126, "VEC4", len(pos), target=34962)
        a_i = self.accessor(struct.pack("<%dH" % len(idx), *idx), 5123, "SCALAR", len(idx), target=34963)
        png_view = self.view(PNG)
        js["images"] = [{"name": "skin", "bufferView": png_view, "mimeType": "image/png"}]
        js["samplers"] = [{"magFilter": 9729}]
        js["textures"] = [{"sampler": 0, "source": 0}]
        js["materials"] = [{"name": "Skin", "pbrMetallicRoughness": {"baseColorTexture": {"index": 0}}}]
        attrs = {"POSITION": a_pos, "JOINTS_0": a_j, "WEIGHTS_0": a_w}
        prim = {"attributes": attrs, "indices": a_i, "material": 0}
        if morph:
            a_t = self.accessor(struct.pack("<%df" % (len(pos) * 3), *([0.0] * len(pos) * 3)), 5126, "VEC3", len(pos), target=34962)
            prim["targets"] = [{"POSITION": a_t}]
        js["meshes"] = [{"name": "HandMesh", "primitives": [prim]}]
        if morph:
            js["meshes"][0]["weights"] = [0.0]
        if two_materials:
            # второй кусок сетки: «рукав» из одного треугольника
            sl_pos = self.accessor(struct.pack("<9f", 0, 0, 0, 0.1, 0, 0, 0, 0.1, 0), 5126, "VEC3", 3, minmax=True, target=34962)
            sl_j = self.accessor(struct.pack("<12B", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 5121, "VEC4", 3, target=34962)
            sl_w = self.accessor(struct.pack("<12f", 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0), 5126, "VEC4", 3, target=34962)
            js["materials"].append({"name": "Sleeve"})
            js["meshes"][0]["primitives"].append({"attributes": {"POSITION": sl_pos, "JOINTS_0": sl_j, "WEIGHTS_0": sl_w}, "material": 1})
        # анимация: палец сгибается на 90 градусов, второй сустав на 45, камера едет
        t = self.accessor(struct.pack("<2f", 0.0, 1.0), 5126, "SCALAR", 2, minmax=True)
        s45, c45 = math.sin(math.pi / 4), math.cos(math.pi / 4)
        s22, c22 = math.sin(math.pi / 8), math.cos(math.pi / 8)
        r1 = self.accessor(struct.pack("<8f", 0, 0, 0, 1, s45, 0, 0, c45), 5126, "VEC4", 2)
        r2 = self.accessor(struct.pack("<8f", 0, 0, 0, 1, s22, 0, 0, c22), 5126, "VEC4", 2)
        tr = self.accessor(struct.pack("<6f", 0, 0.3, 1.0, 0, 0.3, 0.8), 5126, "VEC3", 2)
        anim = {"name": "bend", "samplers": [{"input": t, "output": r1}, {"input": t, "output": r2}, {"input": t, "output": tr}],
                "channels": [{"sampler": 0, "target": {"node": 2, "path": "rotation"}}, {"sampler": 1, "target": {"node": 3, "path": "rotation"}},
                             {"sampler": 2, "target": {"node": 5, "path": "translation"}}]}
        if morph:
            w = self.accessor(struct.pack("<2f", 0.0, 1.0), 5126, "SCALAR", 2)
            anim["samplers"].append({"input": t, "output": w})
            anim["channels"].append({"sampler": 3, "target": {"node": 4, "path": "weights"}})
        js["animations"] = [anim]
        js["buffers"][0]["byteLength"] = len(self.blob)

    def view(self, data, target=None):
        self.blob += b"\0" * (-len(self.blob) % 4)
        bv = {"buffer": 0, "byteOffset": len(self.blob), "byteLength": len(data)}
        if target:
            bv["target"] = target
        self.blob += data
        self.js["bufferViews"].append(bv)
        return len(self.js["bufferViews"]) - 1

    def accessor(self, data, component, kind, count, minmax=False, target=None):
        acc = {"bufferView": self.view(data, target), "componentType": component, "count": count, "type": kind}
        if minmax:
            n = bh.TYPE_N[kind]
            vals = struct.unpack("<%d%s" % (count * n, bh.COMPONENT[component][0]), data)
            acc["min"] = [min(vals[k::n]) for k in range(n)]
            acc["max"] = [max(vals[k::n]) for k in range(n)]
        self.js["accessors"].append(acc)
        return len(self.js["accessors"]) - 1

    def save(self, path):
        self.blob += b"\0" * (-len(self.blob) % 4)
        self.js["buffers"][0]["byteLength"] = len(self.blob)
        bh.save_glb(path, self.js, bytes(self.blob))


def run(args):
    out = io.StringIO()
    with contextlib.redirect_stdout(out):
        try:
            code = bh.main(args)
        except SystemExit as e:
            code = e.code
    return code, out.getvalue()


def new_boxes(js, blob, mesh=0, primitive=-1):
    """Блоки результата: список (кость, 24 вершины), прочитано независимо от скрипта."""
    prim = js["meshes"][mesh]["primitives"][primitive]
    pos = bh.read_accessor(js, blob, prim["attributes"]["POSITION"])
    jts = bh.read_accessor(js, blob, prim["attributes"]["JOINTS_0"])
    wts = bh.read_accessor(js, blob, prim["attributes"]["WEIGHTS_0"])
    idx = [i[0] for i in bh.read_accessor(js, blob, prim["indices"])]
    nrm = bh.read_accessor(js, blob, prim["attributes"]["NORMAL"])
    boxes = {}
    for v in range(len(pos)):
        assert wts[v][0] == 1.0 and wts[v][1] == 0.0
        boxes.setdefault(int(jts[v][0]), []).append(v)
    return pos, nrm, idx, boxes


class BlockyHandsTest(unittest.TestCase):

    def setUp(self):
        self.dir = tempfile.mkdtemp()

    def make(self, **kw):
        path = os.path.join(self.dir, "hands.glb")
        Glb(**kw).save(path)
        return path

    def test_list_describes_the_file(self):
        code, text = run([self.make(), "--list"])
        self.assertEqual(code, 0)
        for word in ("Hand", "Finger.2", "[скелет]", "[камера]", "bend", "вершин 28"):
            self.assertIn(word, text)

    def test_everything_but_the_hand_mesh_stays_untouched(self):
        src = self.make()
        out = os.path.join(self.dir, "result.glb")
        with open(src, "rb") as f:
            before = f.read()
        code, text = run([src, "-o", out, "--min-verts", "2"])
        self.assertEqual(code, 0, text)
        with open(src, "rb") as f:
            self.assertEqual(f.read(), before, "исходный файл не должен меняться")
        old_js, old_blob, _ = bh.load_glb(src)
        new_js, new_blob, _ = bh.load_glb(out)
        self.assertEqual(new_blob[:len(old_blob)], old_blob)
        for key in ("nodes", "skins", "cameras", "animations", "scenes", "asset", "scene", "images", "textures", "samplers"):
            self.assertEqual(new_js[key], old_js[key], key)
        self.assertEqual(new_js["materials"][0], old_js["materials"][0])
        self.assertEqual(new_js["accessors"][:len(old_js["accessors"])], old_js["accessors"])
        self.assertEqual(len(new_js["meshes"]), 1)
        self.assertEqual(len(new_js["meshes"][0]["primitives"]), 1)
        self.assertNotIn("ВНИМАНИЕ", text)

    def test_every_vertex_of_a_bone_is_inside_that_bones_block(self):
        src = self.make()
        out = os.path.join(self.dir, "result.glb")
        run([src, "-o", out, "--min-verts", "2"])
        old_js, old_blob, _ = bh.load_glb(src)
        new_js, new_blob, _ = bh.load_glb(out)
        ibm = bh.inverse_bind(new_js, new_blob, 0)
        pos, _, _, boxes = new_boxes(new_js, new_blob)
        self.assertEqual(sorted(boxes), [0, 1, 2], "по блоку на каждую из трёх костей")
        old_verts = bh.primitive_vertices(old_js, old_blob, old_js["meshes"][0]["primitives"][0])
        for joint, verts in boxes.items():
            local = [bh.apply(ibm[joint], pos[v]) for v in verts]
            lo = [min(p[a] for p in local) for a in range(3)]
            hi = [max(p[a] for p in local) for a in range(3)]
            for p, infl in old_verts:
                if max(infl, key=lambda t: t[1])[0] == joint:
                    q = bh.apply(ibm[joint], p)
                    for a in range(3):
                        self.assertGreaterEqual(q[a], lo[a] - 1e-5)
                        self.assertLessEqual(q[a], hi[a] + 1e-5)

    def test_blocks_follow_the_bones_when_animated(self):
        """Скелет двигаем сами по формуле glTF (кость в мире умножить на обратную матрицу привязки, затем веса) и смотрим: вершины
        прежней сетки в движении остаются у блока одной из костей, которые на них влияют. Это проверка, что блоки действительно едут за анимацией."""
        src = self.make()
        out = os.path.join(self.dir, "result.glb")
        run([src, "-o", out, "--min-verts", "2"])
        old_js, old_blob, _ = bh.load_glb(src)
        js, blob, _ = bh.load_glb(out)
        ibm = bh.inverse_bind(js, blob, 0)
        pos, _, _, boxes = new_boxes(js, blob)
        local_boxes = {}
        for joint, verts in boxes.items():
            local = [bh.apply(ibm[joint], pos[v]) for v in verts]
            local_boxes[joint] = ([min(p[a] for p in local) for a in range(3)], [max(p[a] for p in local) for a in range(3)])
        rot = lambda a, y: [1, 0, 0, 0, 0, math.cos(a), math.sin(a), 0, 0, -math.sin(a), math.cos(a), 0, 0, y, 0, 1]  # noqa: E731
        old_verts = bh.primitive_vertices(old_js, old_blob, old_js["meshes"][0]["primitives"][0])
        for t in (0.0, 0.35, 0.7, 1.0):
            world = [translation(0, 0, 0)]
            world.append(bh_mul(world[0], rot(math.pi / 2 * t, 0.1)))
            world.append(bh_mul(world[1], rot(math.pi / 4 * t, 0.06)))
            skin = [bh_mul(world[j], ibm[j]) for j in range(3)]
            for p, infl in old_verts:
                moved = [0.0, 0.0, 0.0]
                for j, w in infl:
                    q = bh.apply(skin[j], p)
                    moved = [moved[a] + q[a] * w for a in range(3)]
                best = 1e9
                for j, w in infl:
                    inv_world = bh.mat_inv(world[j])
                    q = bh.apply(inv_world, moved)
                    lo, hi = local_boxes[j]
                    d = math.sqrt(sum(max(lo[a] - q[a], 0.0, q[a] - hi[a]) ** 2 for a in range(3)))
                    best = min(best, d)
                if len(infl) == 1:
                    # вершина привязана к одной кости: она обязана лежать точно внутри блока этой кости (с любым сгибом)
                    self.assertLess(best, 1e-5, "вершина одной кости вышла из своего блока при t=%s" % t)
                else:
                    # вершина на сгибе привязана к двум костям: гладкая кожа проходит между их положениями, блоки жёсткие, поэтому допускаем отступ
                    self.assertLess(best, 0.025, "вершина на сгибе ушла далеко от блоков при t=%s" % t)

    def test_merge_puts_the_fingers_into_the_hand_block(self):
        src = self.make()
        out = os.path.join(self.dir, "result.glb")
        code, text = run([src, "-o", out, "--merge", "Finger", "--min-verts", "2"])
        self.assertEqual(code, 0, text)
        js, blob, _ = bh.load_glb(out)
        _, _, _, boxes = new_boxes(js, blob)
        self.assertEqual(sorted(boxes), [0], "только блок кисти")

    def test_small_bones_give_their_vertices_to_the_parent(self):
        src = self.make()
        out = os.path.join(self.dir, "result.glb")
        run([src, "-o", out, "--min-verts", "100"])
        js, blob, _ = bh.load_glb(out)
        _, _, _, boxes = new_boxes(js, blob)
        self.assertEqual(sorted(boxes), [0])

    def test_mirrored_bone_still_gives_outward_faces(self):
        src = self.make(mirrored=True)
        out = os.path.join(self.dir, "result.glb")
        run([src, "-o", out, "--min-verts", "2"])
        js, blob, _ = bh.load_glb(out)
        pos, nrm, idx, boxes = new_boxes(js, blob)
        for joint, verts in boxes.items():
            centre = tuple(sum(pos[v][a] for v in verts) / len(verts) for a in range(3))
            for t in range(0, len(idx), 3):
                a, b, c = (pos[idx[t + k]] for k in range(3))
                if idx[t] not in verts:
                    continue
                n = bh.cross(bh.sub(b, a), bh.sub(c, a))
                mid = tuple((a[k] + b[k] + c[k]) / 3.0 for k in range(3))
                self.assertGreater(bh.dot(n, bh.sub(mid, centre)), 0, "грань смотрит внутрь блока")
                self.assertGreater(bh.dot(nrm[idx[t]], n), 0, "нормаль не совпадает с порядком обхода")

    def test_keep_leaves_the_sleeve_primitive_alone(self):
        src = self.make(two_materials=True)
        out = os.path.join(self.dir, "result.glb")
        code, text = run([src, "-o", out, "--keep", "Sleeve", "--min-verts", "2"])
        self.assertEqual(code, 0, text)
        old_js, _, _ = bh.load_glb(src)
        js, _, _ = bh.load_glb(out)
        prims = js["meshes"][0]["primitives"]
        self.assertEqual(len(prims), 2)
        self.assertEqual(prims[0], old_js["meshes"][0]["primitives"][1])
        self.assertEqual(js["materials"][prims[0]["material"]]["name"], "Sleeve")
        self.assertEqual(js["materials"][prims[1]["material"]]["name"], "blocky_hands")

    def test_shape_keys_are_dropped_with_a_warning(self):
        src = self.make(morph=True)
        out = os.path.join(self.dir, "result.glb")
        code, text = run([src, "-o", out, "--min-verts", "2"])
        self.assertEqual(code, 0, text)
        self.assertIn("формы-ключи", text)
        js, _, _ = bh.load_glb(out)
        self.assertNotIn("weights", js["meshes"][0])
        self.assertNotIn("targets", js["meshes"][0]["primitives"][0])
        self.assertTrue(all(c["target"]["path"] != "weights" for c in js["animations"][0]["channels"]))

    def test_texture_and_color_options(self):
        src = self.make()
        tex = os.path.join(self.dir, "skin.png")
        with open(tex, "wb") as f:
            f.write(PNG)
        out = os.path.join(self.dir, "result.glb")
        run([src, "-o", out, "--texture", tex, "--color", "FF8800", "--min-verts", "2"])
        js, blob, _ = bh.load_glb(out)
        mat = js["materials"][-1]
        self.assertEqual(mat["name"], "blocky_hands")
        self.assertIn("baseColorTexture", mat["pbrMetallicRoughness"])
        self.assertEqual(js["samplers"][-1]["magFilter"], 9728)  # без сглаживания
        self.assertEqual(js["images"][-1]["mimeType"], "image/png")
        out2 = os.path.join(self.dir, "result2.glb")
        run([src, "-o", out2, "--color", "FF8800", "--min-verts", "2"])
        js2, _, _ = bh.load_glb(out2)
        self.assertEqual(js2["materials"][-1]["pbrMetallicRoughness"]["baseColorFactor"][:2], [1.0, 136 / 255.0])

    def test_refuses_to_overwrite_the_source_and_non_skinned_files(self):
        src = self.make()
        code, _ = run([src, "-o", src])
        self.assertNotEqual(code, 0)
        plain = os.path.join(self.dir, "plain.glb")
        Glb(skinned=False).save(plain)
        code, text = run([plain])
        self.assertNotEqual(code, 0)

    def test_scale_pad_and_min_size(self):
        src = self.make()
        out = os.path.join(self.dir, "result.glb")
        out2 = os.path.join(self.dir, "result2.glb")
        run([src, "-o", out, "--min-verts", "2"])
        run([src, "-o", out2, "--min-verts", "2", "--scale", "Hand=0.5"])
        j1, b1, _ = bh.load_glb(out)
        j2, b2, _ = bh.load_glb(out2)
        p1, _, _, bx1 = new_boxes(j1, b1)
        p2, _, _, bx2 = new_boxes(j2, b2)
        width = lambda p, vs: max(p[v][0] for v in vs) - min(p[v][0] for v in vs)  # noqa: E731
        self.assertAlmostEqual(width(p2, bx2[0]) * 2, width(p1, bx1[0]), places=5)


def bh_mul(a, b):
    return [sum(a[k * 4 + r] * b[c * 4 + k] for k in range(4)) for c in range(4) for r in range(4)]


if __name__ == "__main__":
    unittest.main()
