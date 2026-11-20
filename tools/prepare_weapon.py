#!/usr/bin/env python3
"""
Подготовка оружия от первого лица из .glb: куски по группам (основа и обвесы), покадровые дорожки, руки, камера, дыхание, текстуры.

Запуск из корня проекта (нужен Pillow: pip install pillow):
    python tools/prepare_weapon.py art/weapons/<имя>.weapon.json   (образец настроек: art/weapons/example.weapon.json)

Что делает (подробно: docs/38-weapon-animation-hk416.md):
  1. Читает настройки (какой .glb, какие куски пропустить, какой кусок к какой группе относится, какие кадры какое действие).
  2. Куски оружия привязаны к костям скелета: каждый кусок разбивается на жёсткие части по главной кости. Положение части
     хранится относительно корня оружия (кость «Общая»), поэтому затвор, гильзу и магазин можно двигать по своему времени,
     не отрывая от оружия (флаг rel и канал channel).
  3. Руки (MC_Arm_L, MC_Arm_R) уже квадратные, привязаны к костям жёстко. Текстура рук ванильный Стив (берётся из самой игры).
  4. Камера из файла (без отдачи камеры: в игре вид даёт игрок), дыхание отдельной петлёй, текстуры уменьшены.
  5. Пишет assets/despitechernobyl/weapons/<id>/weapon.json и textures/weapons/<id>/*.png.
Единицы файла сантиметры; сцена уменьшается в `scale` раз (по умолчанию 0.1), как у ПДА.
"""
import argparse
import bisect
import io
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import prepare_glb as pg  # noqa: E402

MOD = "despitechernobyl"
ASSETS = os.path.join("src", "main", "resources", "assets", MOD)
PLAIN = [0.18, 0.19, 0.2]


def mat_from_flat(v):
    """16 чисел glTF (по столбцам) в матрицу 4x4 по строкам."""
    return [[v[c * 4 + r] for c in range(4)] for r in range(4)]


def identity():
    return [[1.0 if i == j else 0.0 for j in range(4)] for i in range(4)]


def decompose(m):
    """Матрица 4x4 в (положение, кватернион x y z w, масштаб). Предполагается поворот и масштаб без перекоса.
    Нулевой масштаб (так в Blender прячут часть, например пустой картридж) даёт масштаб 0 и поворот без изменений, а не мусор."""
    sx = math.sqrt(m[0][0] ** 2 + m[1][0] ** 2 + m[2][0] ** 2)
    sy = math.sqrt(m[0][1] ** 2 + m[1][1] ** 2 + m[2][1] ** 2)
    sz = math.sqrt(m[0][2] ** 2 + m[1][2] ** 2 + m[2][2] ** 2)
    if min(sx, sy, sz) < 1e-8:
        return [m[0][3], m[1][3], m[2][3]], [0.0, 0.0, 0.0, 1.0], [sx if sx >= 1e-8 else 0.0, sy if sy >= 1e-8 else 0.0,
                                                                    sz if sz >= 1e-8 else 0.0]
    r = [[m[i][0] / sx, m[i][1] / sy, m[i][2] / sz] for i in range(3)]
    tr = r[0][0] + r[1][1] + r[2][2]
    if tr > 0:
        s = math.sqrt(tr + 1.0) * 2
        q = [(r[2][1] - r[1][2]) / s, (r[0][2] - r[2][0]) / s, (r[1][0] - r[0][1]) / s, 0.25 * s]
    elif r[0][0] > r[1][1] and r[0][0] > r[2][2]:
        s = math.sqrt(1.0 + r[0][0] - r[1][1] - r[2][2]) * 2
        q = [0.25 * s, (r[0][1] + r[1][0]) / s, (r[0][2] + r[2][0]) / s, (r[2][1] - r[1][2]) / s]
    elif r[1][1] > r[2][2]:
        s = math.sqrt(1.0 + r[1][1] - r[0][0] - r[2][2]) * 2
        q = [(r[0][1] + r[1][0]) / s, 0.25 * s, (r[1][2] + r[2][1]) / s, (r[0][2] - r[2][0]) / s]
    else:
        s = math.sqrt(1.0 + r[2][2] - r[0][0] - r[1][1]) * 2
        q = [(r[0][2] + r[2][0]) / s, (r[1][2] + r[2][1]) / s, 0.25 * s, (r[1][0] - r[0][1]) / s]
    return [m[0][3], m[1][3], m[2][3]], q, [sx, sy, sz]


def inv_affine(m):
    """Обратная к матрице «поворот, однородный масштаб, сдвиг»."""
    sc = math.sqrt(m[0][0] ** 2 + m[1][0] ** 2 + m[2][0] ** 2) or 1.0
    rt = [[m[j][i] / sc for j in range(3)] for i in range(3)]
    t3 = [m[i][3] for i in range(3)]
    return [[rt[i][0] / sc, rt[i][1] / sc, rt[i][2] / sc,
             -(rt[i][0] * t3[0] + rt[i][1] * t3[1] + rt[i][2] * t3[2]) / sc] for i in range(3)] + [[0, 0, 0, 1]]


class Channel:
    """Дорожка одного свойства одного узла: времена, значения, вид интерполяции."""

    def __init__(self, times, values, interp):
        self.times = times
        self.values = values
        self.interp = interp

    def at(self, path, t):
        ts, vs = self.times, self.values
        if t <= ts[0]:
            return vs[0]
        if t >= ts[-1]:
            return vs[-1]
        k = bisect.bisect_right(ts, t) - 1
        if self.interp == "STEP":
            return vs[k]
        f = (t - ts[k]) / (ts[k + 1] - ts[k])
        a, b = vs[k], vs[k + 1]
        if path == "rotation":
            if sum(x * y for x, y in zip(a, b)) < 0:
                b = tuple(-x for x in b)
            r = [x + (y - x) * f for x, y in zip(a, b)]
            ln = math.sqrt(sum(x * x for x in r)) or 1.0
            return tuple(x / ln for x in r)
        return tuple(x + (y - x) * f for x, y in zip(a, b))


def track_json(matrices, scale, round_t=6, scale_linear=True):
    """Список матриц по кадрам в дорожку t, r, s. scale множит положение и (если scale_linear) масштаб: общий масштаб сцены.
    Для поправок вида (дыхание) масштаб самой матрицы не трогаем: scale_linear=False."""
    tt, rr, ss = [], [], []
    prev = None
    for m in matrices:
        t, q, s = decompose(m)
        if prev is not None and sum(a * b for a, b in zip(q, prev)) < 0:
            q = [-c for c in q]
        prev = q
        tt.append([round(c * scale, round_t) for c in t])
        rr.append([round(c, 6) for c in q])
        ss.append([round(c * (scale if scale_linear else 1.0), round_t) for c in s])
    return collapse({"t": tt, "r": rr, "s": ss})


def collapse(track):
    """Если дорожка не меняется, оставляем один кадр (экономит много места)."""
    def flat(a):
        return [c for row in a for c in row]
    for key in ("t", "r", "s"):
        rows = track[key]
        first = rows[0]
        for row in rows:
            if max(abs(a - b) for a, b in zip(row, first)) > 2e-5:
                return track
    return {"t": track["t"][:1], "r": track["r"][:1], "s": track["s"][:1]}


def main():
    ap = argparse.ArgumentParser(description="Подготовка оружия от первого лица из .glb")
    ap.add_argument("config", help="файл настроек, например art/weapons/<имя>.weapon.json, образец art/weapons/example.weapon.json")
    ap.add_argument("--tex-size", type=int, default=0, help="наибольший размер текстуры (по умолчанию из настроек)")
    args = ap.parse_args()
    try:
        from PIL import Image
    except ImportError:
        sys.exit("ОШИБКА: нужен Pillow: pip install pillow")
    Image.MAX_IMAGE_PIXELS = None
    if not os.path.isdir(ASSETS):
        sys.exit("ОШИБКА: запускайте из корня проекта (там, где build.gradle)")
    cfg = json.load(open(args.config, encoding="utf-8"))
    wid = cfg["id"]
    S = float(cfg.get("scale", 0.1))
    fps = float(cfg.get("fps", 60))
    tex_size = args.tex_size or int(cfg.get("textureSize", 1024))
    skip = set(cfg.get("skipMeshes", []))
    groups = cfg.get("groups", {})
    additive = set(cfg.get("additiveGroups", []))
    chan_of_joint = {}
    for channel, joints_ in cfg.get("channels", {}).items():
        for j in joints_:
            chan_of_joint[j] = channel

    js, blob = pg.load_glb(cfg["glb"])
    g = pg.Gltf(js, blob)
    nodes = js["nodes"]
    parent = {}
    for i, n in enumerate(nodes):
        for c in n.get("children", []):
            parent[c] = i

    ignore = set(cfg.get("ignoreAnimations", []))
    breath_name = cfg.get("breathAnimation")
    anim = {}
    breath = {}
    for a in js.get("animations", []):
        if a.get("name") in ignore:
            continue
        for ch in a["channels"]:
            s = a["samplers"][ch["sampler"]]
            c = Channel([t[0] for t in g.read(s["input"])], g.read(s["output"]), s.get("interpolation", "LINEAR"))
            (breath if a.get("name") == breath_name else anim)[(ch["target"]["node"], ch["target"]["path"])] = c

    last_key = max(c.times[-1] for c in anim.values())
    frames = int(round(last_key * fps)) + 1
    print("кадров: %d (%.2f с при %g к/с)" % (frames, last_key, fps))

    def local(i, f):
        n = nodes[i]
        t = f / fps
        parts = []
        for path, default in (("translation", (0, 0, 0)), ("rotation", (0, 0, 0, 1)), ("scale", (1, 1, 1))):
            c = anim.get((i, path))
            parts.append(c.at(path, t) if c else tuple(n.get(path, default)))
        return pg.trs_matrix(*parts)

    wcache = {}

    def world(i, f):
        key = (i, f)
        if key not in wcache:
            m = local(i, f)
            if i in parent:
                m = pg.mat_mul(world(parent[i], f), m)
            wcache[key] = m
        return wcache[key]

    rcache = {}

    def rel(i, f, root):
        """Положение кости относительно корня оружия."""
        if i == root:
            return identity()
        key = (i, f)
        if key not in rcache:
            rcache[key] = pg.mat_mul(rel(parent[i], f, root), local(i, f))
        return rcache[key]

    # --- скелет оружия: скин, у которого первая кость называется weaponRoot ---
    skin_w = None
    for si, sk in enumerate(js["skins"]):
        if nodes[sk["joints"][0]].get("name") == cfg["weaponRoot"] and len(sk["joints"]) > 4:
            skin_w = si
    if skin_w is None:
        sys.exit("ОШИБКА: не нашёл скелет оружия (кость %s)" % cfg["weaponRoot"])
    skin = js["skins"][skin_w]
    joints = skin["joints"]
    root = joints[0]
    ibm = [mat_from_flat(v) for v in g.read(skin["inverseBindMatrices"])]

    objects = []
    rel_tracks = {}

    def image_of(mi):
        base = js["materials"][mi]["pbrMetallicRoughness"].get("baseColorTexture") if mi is not None else None
        return js["textures"][base["index"]]["source"] if base else None

    for ni, n in enumerate(nodes):
        if "mesh" not in n or n.get("skin") != skin_w or n.get("name") in skip:
            continue
        group = groups.get(n["name"], "base")
        for prim in js["meshes"][n["mesh"]]["primitives"]:
            attrs = prim["attributes"]
            pos = g.read(attrs["POSITION"])
            nor = g.read(attrs["NORMAL"])
            uv = g.read(attrs["TEXCOORD_0"]) if "TEXCOORD_0" in attrs else [(0.0, 0.0)] * len(pos)
            jn = g.read(attrs["JOINTS_0"])
            wt = g.read(attrs["WEIGHTS_0"])
            idx = [v[0] for v in g.read(prim["indices"])]
            main_joint = [jn[v][max(range(4), key=lambda k: wt[v][k])] for v in range(len(pos))]
            by_joint = {}
            for k in range(0, len(idx), 3):
                by_joint.setdefault(main_joint[idx[k]], []).append(idx[k:k + 3])
            material = js["materials"][prim["material"]] if "material" in prim else None
            image = image_of(prim.get("material"))
            for j, tris in by_joint.items():
                jname = nodes[joints[j]]["name"]
                remap, p2, n2, u2, i2 = {}, [], [], [], []
                for tri in tris:
                    for v in tri:
                        if v not in remap:
                            remap[v] = len(p2)
                            p2.append(pos[v])
                            n2.append(nor[v])
                            u2.append(uv[v])
                        i2.append(remap[v])
                if j not in rel_tracks:
                    rel_tracks[j] = track_json([pg.mat_mul(rel(joints[j], f, root), ibm[j]) for f in range(frames)], 1.0)
                objects.append({
                    "name": "%s_%s" % (n["name"], jname), "group": group, "channel": chan_of_joint.get(jname, "main"),
                    "rel": True, "additive": group in additive,
                    "material": material["name"] if material else "-", "image": image,
                    "positions": [round(c, 3) for q in p2 for c in q], "normals": [round(c, 3) for q in n2 for c in q],
                    "uvs": [round(c, 4) for q in u2 for c in q], "indices": i2, "track": rel_tracks[j]})

    # --- руки: жёсткие узлы на костях оружия ---
    arms = cfg.get("arms", {})
    for ni, n in enumerate(nodes):
        if "mesh" not in n or n.get("name") not in arms.get("meshes", []):
            continue
        prim = js["meshes"][n["mesh"]]["primitives"][0]
        attrs = prim["attributes"]
        pos = g.read(attrs["POSITION"])
        nor = g.read(attrs["NORMAL"])
        uv = g.read(attrs["TEXCOORD_0"])
        idx = [v[0] for v in g.read(prim["indices"])]
        objects.append({
            "name": n["name"], "group": "arms", "channel": "main", "rel": False, "additive": False,
            "material": "steve", "image": None, "texture": arms.get("texture", "minecraft:textures/entity/steve"),
            "positions": [round(c, 3) for q in pos for c in q], "normals": [round(c, 3) for q in nor for c in q],
            "uvs": [round(c, 4) for q in uv for c in q], "indices": idx,
            "track": track_json([world(ni, f) for f in range(frames)], S)})

    # Предупреждение о кусках, которые в игру не попали (чаще всего часть не «привязана скином» к скелету оружия, а просто прикреплена к кости)
    used = set(o["name"].rsplit("_", 1)[0] for o in objects)
    lost = []
    for ni, n in enumerate(nodes):
        if "mesh" not in n:
            continue
        name = n.get("name")
        if name in skip or name in arms.get("meshes", []):
            continue
        if n.get("skin") != skin_w:
            lost.append(name)
    if lost:
        print("ПРЕДУПРЕЖДЕНИЕ: эти куски в игру НЕ попали (не привязаны скином к скелету оружия %s; если это части оружия, привяжите их "
              "модификатором Armature к костям или скажите мне, я доработаю скрипт): %s" % (cfg["weaponRoot"], ", ".join(map(str, lost))))

    root_track = track_json([world(root, f) for f in range(frames)], S)

    # --- камера (без отдачи камеры: вид в игре даёт игрок) ---
    cam_index = [i for i, n in enumerate(nodes) if n.get("name") == cfg.get("cameraNode") and "camera" in n]
    if not cam_index:
        sys.exit("ОШИБКА: в файле нет камеры %s" % cfg.get("cameraNode"))
    ci = cam_index[0]
    persp = js["cameras"][nodes[ci]["camera"]]["perspective"]
    t, q, _s = decompose(world(ci, 0))
    camera = {"fovY": round(math.degrees(persp["yfov"]), 3), "t": [[round(c * S, 6) for c in t]],
              "r": [[round(c, 6) for c in q]]}
    print("камера: вертикальное поле зрения %.2f градуса" % camera["fovY"])

    # --- дыхание: поправка к виду, петля по времени ---
    # Значения записи дыхания лежат в системе кости с её поворотом покоя (у кости VM_Breath он 90 градусов вокруг X), а не в
    # системе родителя: запись у первого ключа близка к «нулю», а узел в файле повёрнут. Поэтому берём не B(t) * B0^-1, а
    # движение относительно первого ключа, переведённое в систему родителя поворотом покоя: Rest * (B(t) * B(0)^-1) * Rest^-1.
    breath_json = None
    bnode = [i for i, n in enumerate(nodes) if n.get("name") == cfg.get("breathNode")]
    if breath and bnode:
        bi = bnode[0]
        rest = pg.trs_matrix((0, 0, 0), tuple(nodes[bi].get("rotation", (0, 0, 0, 1))), (1, 1, 1))
        rest_inv = [[rest[j][i] for j in range(4)] for i in range(4)]  # для чистого поворота обратная это транспонированная
        count = int(round(max(c.times[-1] for c in breath.values()) * fps)) + 1

        def breath_matrix(f):
            parts = []
            for path, default in (("translation", (0, 0, 0)), ("rotation", (0, 0, 0, 1)), ("scale", (1, 1, 1))):
                c = breath.get((bi, path))
                parts.append(c.at(path, f / fps) if c else tuple(nodes[bi].get(path, default)))
            return pg.trs_matrix(*parts)

        first_inv = inv_affine(breath_matrix(0))
        mats = []
        for f in range(count):
            delta = pg.mat_mul(breath_matrix(f), first_inv)
            mats.append(pg.mat_mul(pg.mat_mul(rest, delta), rest_inv))
        breath_json = track_json(mats, S, scale_linear=False)
        breath_json["frames"] = count
        print("дыхание: %d кадров (%.2f с)" % (count, count / fps))

    # --- текстуры ---
    tex_dir = os.path.join(ASSETS, "textures", "weapons", wid)
    os.makedirs(tex_dir, exist_ok=True)
    saved = {}
    by_name = cfg.get("textureSizeByImage", {})
    for o in objects:
        img = o.pop("image", None)
        if o.get("texture"):
            continue
        if img is None:
            o["color"] = PLAIN
            o["texture"] = ""
            continue
        name = "t%02d" % img
        if name not in saved:
            im = Image.open(io.BytesIO(g.image_bytes(img)))
            im.load()
            if max(im.size) <= 4:
                o["color"] = PLAIN
                o["texture"] = ""
                continue
            if im.mode not in ("RGB", "RGBA"):
                im = im.convert("RGBA")
            limit = tex_size
            iname = js["images"][img].get("name", "")
            for key, size in by_name.items():
                if key in iname:
                    limit = min(limit, int(size))
            if max(im.size) > limit:
                k = limit / float(max(im.size))
                im = im.resize((max(1, int(im.size[0] * k)), max(1, int(im.size[1] * k))), Image.LANCZOS)
            if im.mode == "RGBA" and min(im.getchannel("A").getextrema()) == 255 and not o.get("additive"):
                im = im.convert("RGB")  # альфа не нужна: файл меньше
            out = os.path.join(tex_dir, name + ".png")
            im.save(out, optimize=True)
            saved[name] = os.path.getsize(out)
        o["texture"] = name
    # старые текстуры, которые больше не нужны, убираем
    for fn in os.listdir(tex_dir):
        if fn.endswith(".png") and fn[:-4] not in saved:
            os.remove(os.path.join(tex_dir, fn))
    print("текстур: %d, %.1f МБ" % (len(saved), sum(saved.values()) / 1e6))

    out = {"id": wid, "fps": fps, "frames": frames, "clips": cfg["clips"], "idleFrame": cfg.get("idleFrame", 0),
           "boltBackFrame": cfg.get("boltBackFrame", 0), "camera": camera, "breath": breath_json, "root": root_track,
           "objects": objects}
    d = os.path.join(ASSETS, "weapons", wid)
    os.makedirs(d, exist_ok=True)
    path = os.path.join(d, "weapon.json")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, separators=(",", ":"), ensure_ascii=False)
    print("записано %s (%.1f МБ), частей: %d" % (path, os.path.getsize(path) / 1e6, len(objects)))
    summary = {}
    for o in objects:
        key = (o["group"], o["channel"])
        summary.setdefault(key, [0, 0])
        summary[key][0] += 1
        summary[key][1] += len(o["indices"]) // 3
    for (grp, ch), (n_parts, tris) in sorted(summary.items()):
        print("  группа %-11s канал %-7s частей %2d треугольников %6d" % (grp, ch, n_parts, tris))
    animated = sum(1 for o in objects if len(o["track"]["t"]) > 1)
    print("частей с анимацией: %d из %d" % (animated, len(objects)))


if __name__ == "__main__":
    main()
