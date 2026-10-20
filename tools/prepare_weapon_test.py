#!/usr/bin/env python3
"""
ВРЕМЕННЫЙ тест: показать оружие с руками из .glb в игре (команда /dcgun). Потом удаляется целиком.

Запуск из корня проекта:
    python tools/prepare_weapon_test.py путь/к/оружию.glb

Что делает (для файла вида «оружие на костях-узлах + два скелета рук + камера», как hk417_bezd.glb):
  1. Читает сетки оружия (каждая часть привязана к узлу-«кости», поэтому часть становится жёстким объектом),
     руки (две скинированные «коробки»), камеру и общую анимацию (покадрово, 60 к/с).
  2. Руки получают текстуру ванильного Стива (minecraft:textures/entity/steve): развёртка делается заново по коробке.
  3. Записывает assets/despitechernobyl/weapon_test/weapon.json и textures/weapon_test/*.png (текстуры уменьшены).
Скрытые части (глушитель, прицелы, патрон в патроннике) задаются --hide. Нужен Pillow (pip install pillow).
Файлы появляются только у вас на компьютере: эти папки в .gitignore и в репозиторий не попадают.
"""
import argparse
import io
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import prepare_glb as pg  # noqa: E402

MOD = "despitechernobyl"
ASSETS = os.path.join("src", "main", "resources", "assets", MOD)
STEVE = "minecraft:textures/entity/steve"


def mat_from_flat(v):
    """16 чисел glTF (по столбцам) в матрицу 4x4 по строкам."""
    return [[v[c * 4 + r] for c in range(4)] for r in range(4)]


def decompose(m):
    """Матрица 4x4 в (положение, кватернион x y z w, масштаб). Предполагается поворот и масштаб без перекоса."""
    sx = math.sqrt(m[0][0] ** 2 + m[1][0] ** 2 + m[2][0] ** 2)
    sy = math.sqrt(m[0][1] ** 2 + m[1][1] ** 2 + m[2][1] ** 2)
    sz = math.sqrt(m[0][2] ** 2 + m[1][2] ** 2 + m[2][2] ** 2)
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
    """Обратная к матрице «поворот, масштаб (однородный), сдвиг»."""
    sc = math.sqrt(m[0][0] ** 2 + m[1][0] ** 2 + m[2][0] ** 2) or 1.0
    rt = [[m[j][i] / sc for j in range(3)] for i in range(3)]
    t3 = [m[i][3] for i in range(3)]
    return [[rt[i][0] / sc, rt[i][1] / sc, rt[i][2] / sc, -(rt[i][0] * t3[0] + rt[i][1] * t3[1] + rt[i][2] * t3[2]) / sc] for i in range(3)] + [[0, 0, 0, 1]]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def norm(v):
    l = math.sqrt(sum(c * c for c in v)) or 1.0
    return [c / l for c in v]


def main():
    ap = argparse.ArgumentParser(description="ВРЕМЕННЫЙ тест оружия с руками из .glb")
    ap.add_argument("glb")
    ap.add_argument("--tex-size", type=int, default=1024, help="наибольший размер текстуры (по умолчанию 1024)")
    ap.add_argument("--fps", type=float, default=60.0)
    ap.add_argument("--scale", type=float, default=0.1, help="масштаб сцены (единицы файла сантиметры, игре удобнее меньше)")
    ap.add_argument("--hide", default="wpn_silencer,s_1,shell,ammo1,ammo2,wpn_launcher,laser,light,line",
                    help="имена узлов-«костей» оружия, части которых не показывать (через запятую)")
    ap.add_argument("--plain-color", default="0.18,0.19,0.2", help="цвет частей без текстуры r,g,b")
    args = ap.parse_args()
    try:
        from PIL import Image
    except ImportError:
        sys.exit("ОШИБКА: нужен Pillow: pip install pillow")
    Image.MAX_IMAGE_PIXELS = None
    if not os.path.isdir(ASSETS):
        sys.exit("ОШИБКА: запускайте из корня проекта (там, где build.gradle)")
    hidden = set(x.strip() for x in args.hide.split(",") if x.strip())
    plain = [float(x) for x in args.plain_color.split(",")]
    S = args.scale

    js, blob = pg.load_glb(args.glb)
    g = pg.Gltf(js, blob)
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
        return pg.sample_channel(path, ts, vs, interp, t)

    def local(i, t):
        n = nodes[i]
        return pg.trs_matrix(sample(i, "translation", t, tuple(n.get("translation", (0, 0, 0)))),
                             sample(i, "rotation", t, tuple(n.get("rotation", (0, 0, 0, 1)))),
                             sample(i, "scale", t, tuple(n.get("scale", (1, 1, 1)))))

    cache = {}

    def world(i, t):
        key = (i, round(t * 1000))
        if key not in cache:
            m = local(i, t)
            if i in parent:
                m = pg.mat_mul(world(parent[i], t), m)
            cache[key] = m
        return cache[key]

    last_key = max(ts[-1] for ts, _, _ in anim.values())
    frames = int(round(last_key * args.fps)) + 1
    print("кадров: %d (%.2f с при %g к/с)" % (frames, last_key, args.fps))

    def scaled_track(matrices):
        """Список матриц по кадрам в дорожку t, r, s с общим масштабом сцены S."""
        tt, rr, ss = [], [], []
        for m in matrices:
            t, q, s = decompose(m)
            tt.append([round(c * S, 6) for c in t])
            rr.append([round(c, 6) for c in q])
            ss.append([round(c * S, 6) for c in s])
        return {"t": tt, "r": rr, "s": ss}

    objects = []
    images_used = {}

    def image_for_material(mi):
        base = js["materials"][mi]["pbrMetallicRoughness"].get("baseColorTexture") if mi is not None else None
        return js["textures"][base["index"]]["source"] if base else None

    # --- оружие: части привязаны к узлам-«костям», значит каждая часть жёсткая ---
    skin_w = None
    for ni, n in enumerate(nodes):
        if "mesh" in n and "skin" in n and js["skins"][n["skin"]]["joints"] and nodes[js["skins"][n["skin"]]["joints"][0]].get("name") == "wpn_body":
            skin_w = n["skin"]
            break
    if skin_w is None:
        sys.exit("ОШИБКА: не нашёл скелет оружия (узел wpn_body)")
    skin = js["skins"][skin_w]
    joints = skin["joints"]
    ibm = [mat_from_flat(v) for v in g.read(skin["inverseBindMatrices"])]
    joint_tracks = {}
    for ni, n in enumerate(nodes):
        if "mesh" not in n or n.get("skin") != skin_w:
            continue
        for prim in js["meshes"][n["mesh"]]["primitives"]:
            attrs = prim["attributes"]
            pos = g.read(attrs["POSITION"])
            nor = g.read(attrs["NORMAL"])
            uv = g.read(attrs["TEXCOORD_0"])
            jn = g.read(attrs["JOINTS_0"])
            wt = g.read(attrs["WEIGHTS_0"])
            idx = [v[0] for v in g.read(prim["indices"])]
            main_joint = [max(range(4), key=lambda k: wt[v][k]) for v in range(len(pos))]
            main_joint = [jn[v][main_joint[v]] for v in range(len(pos))]
            groups = {}
            for k in range(0, len(idx), 3):
                groups.setdefault(main_joint[idx[k]], []).append(idx[k:k + 3])
            material = js["materials"][prim["material"]] if "material" in prim else None
            image = image_for_material(prim.get("material"))
            for j, tris in groups.items():
                jname = nodes[joints[j]]["name"]
                if jname in hidden:
                    continue
                remap, p2, n2, u2, i2 = {}, [], [], [], []
                for tri in tris:
                    for v in tri:
                        if v not in remap:
                            remap[v] = len(p2)
                            p2.append(pos[v])
                            n2.append(nor[v])
                            u2.append(uv[v])
                        i2.append(remap[v])
                if j not in joint_tracks:
                    joint_tracks[j] = scaled_track([pg.mat_mul(world(joints[j], f / args.fps), ibm[j]) for f in range(frames)])
                objects.append({
                    "name": "%s_%s" % (n["name"].split()[-1], jname), "material": material["name"] if material else "-",
                    "image": image,
                    "positions": [round(c, 5) for q in p2 for c in q], "normals": [round(c, 4) for q in n2 for c in q],
                    "uvs": [round(c, 5) for q in u2 for c in q], "indices": i2, "track": joint_tracks[j]})

    # --- руки: скинированные «коробки»; поза костей неподвижна, двигается весь скелет (узел Armature) ---
    arm_skins = [(ni, n) for ni, n in enumerate(nodes) if "mesh" in n and "skin" in n and n["skin"] != skin_w]
    rigs = {}
    for ni, n in arm_skins:
        sk = js["skins"][n["skin"]]
        root_bone = sk["joints"][0]
        top = root_bone
        while top in parent:
            top = parent[top]  # узел Armature
        rigs[ni] = (n, sk, top)
    arm_index = 0
    for ni, (n, sk, armature) in rigs.items():
        arm_index += 1
        t0 = 1.0 / args.fps
        jm = [pg.mat_mul(world(j, t0), mat_from_flat(v)) for j, v in zip(sk["joints"], g.read(sk["inverseBindMatrices"]))]
        inv_arm = inv_affine(world(armature, t0))
        for prim in js["meshes"][n["mesh"]]["primitives"]:
            attrs = prim["attributes"]
            pos = g.read(attrs["POSITION"])
            nor = g.read(attrs["NORMAL"])
            jn = g.read(attrs["JOINTS_0"])
            wt = g.read(attrs["WEIGHTS_0"])
            idx = [v[0] for v in g.read(prim["indices"])]
            # положение после «скина» (в мире кадра 0), затем в систему узла Armature
            sp = []
            for v in range(len(pos)):
                acc = [0.0, 0.0, 0.0]
                for k in range(4):
                    if wt[v][k] > 1e-6:
                        q = pg.apply(jm[jn[v][k]], pos[v])
                        for c in range(3):
                            acc[c] += wt[v][k] * q[c]
                sp.append(pg.apply(inv_arm, acc))
            # оси коробки по исходным (bind) координатам: длинная ось L, две поперечные A и B
            lo = [min(p[c] for p in pos) for c in range(3)]
            hi = [max(p[c] for p in pos) for c in range(3)]
            ext = [hi[c] - lo[c] for c in range(3)]
            L = max(range(3), key=lambda c: ext[c])
            A, B = [c for c in range(3) if c != L]
            last_joint = len(sk["joints"]) - 1
            tip = [pos[v][L] for v in range(len(pos)) if jn[v][max(range(4), key=lambda k: wt[v][k])] == last_joint]
            first = [pos[v][L] for v in range(len(pos)) if jn[v][max(range(4), key=lambda k: wt[v][k])] == 0]
            hand_sign = 1.0 if (sum(tip) / max(1, len(tip))) >= (sum(first) / max(1, len(first))) else -1.0
            e = 0.12 / 64.0

            def rect(px0, py0, px1, py1):
                return (px0 / 64.0 + e, py0 / 64.0 + e, px1 / 64.0 - e, py1 / 64.0 - e)

            RIGHT, FRONT, LEFT, BACK = rect(40, 20, 44, 32), rect(44, 20, 48, 32), rect(48, 20, 52, 32), rect(52, 20, 56, 32)
            TOP, BOTTOM = rect(44, 16, 48, 20), rect(48, 16, 52, 20)
            P, N, U, I = [], [], [], []
            for k in range(0, len(idx), 3):
                tri = idx[k:k + 3]
                a, b, c = pos[tri[0]], pos[tri[1]], pos[tri[2]]
                fn = cross([b[i] - a[i] for i in range(3)], [c[i] - a[i] for i in range(3)])
                axis = max(range(3), key=lambda i2: abs(fn[i2]))
                sign = 1.0 if fn[axis] > 0 else -1.0
                for v in tri:
                    tl = (pos[v][L] - lo[L]) / (ext[L] or 1.0)
                    if hand_sign < 0:
                        tl = 1.0 - tl  # tl: 0 у плеча, 1 у кисти
                    ta = (pos[v][A] - lo[A]) / (ext[A] or 1.0)
                    tb = (pos[v][B] - lo[B]) / (ext[B] or 1.0)
                    if axis == L:
                        r = TOP if (sign * hand_sign) < 0 else BOTTOM
                        u, w = ta, tb
                    else:
                        if axis == A:
                            r = FRONT if sign > 0 else BACK
                            u = tb
                        else:
                            r = RIGHT if sign > 0 else LEFT
                            u = ta
                        w = tl
                    P.append(sp[v])
                    N.append(nor[v])
                    U.append((r[0] + (r[2] - r[0]) * u, r[1] + (r[3] - r[1]) * w))
                    I.append(len(P) - 1)
            tracks = scaled_track([world(armature, f / args.fps) for f in range(frames)])
            # геометрия лежит в системе узла Armature; дорожка узла двигает руку целиком
            objects.append({
                "name": "arm_%d" % arm_index, "material": "steve", "image": None, "texture": STEVE,
                "positions": [round(c, 5) for q in P for c in q], "normals": [round(c, 4) for q in N for c in q],
                "uvs": [round(c, 5) for q in U for c in q], "indices": I, "track": tracks})

    # --- камера из файла ---
    cam_nodes = [i for i, n in enumerate(nodes) if "camera" in n]
    cams = []
    if cam_nodes:
        ci = cam_nodes[0]
        cam = js["cameras"][nodes[ci]["camera"]]["perspective"]
        ct, cr = [], []
        for f in range(frames):
            t, q, _s = decompose(world(ci, f / args.fps))
            ct.append([round(c * S, 6) for c in t])
            cr.append([round(c, 6) for c in q])
        cams.append({"name": "camera from file", "fovY": round(math.degrees(cam["yfov"]), 3), "t": ct, "r": cr})
        print("камера: вертикальное поле зрения %.2f градуса" % cams[0]["fovY"])
    else:
        sys.exit("ОШИБКА: в файле нет камеры (экспортируйте с Include > Cameras)")

    # --- текстуры ---
    tex_dir = os.path.join(ASSETS, "textures", "weapon_test")
    os.makedirs(tex_dir, exist_ok=True)
    saved = {}
    for o in objects:
        img = o.pop("image", None)
        if o.get("texture"):
            continue
        if img is None:
            o["color"] = plain
            o["texture"] = ""
            continue
        name = "t%02d" % img
        if name not in saved:
            im = Image.open(io.BytesIO(g.image_bytes(img)))
            im.load()
            if max(im.size) <= 4:
                # в файле вместо текстуры белая точка 1x1: такую часть красим однотонным цветом
                o["color"] = plain
                o["texture"] = ""
                continue
            if im.mode not in ("RGB", "RGBA"):
                im = im.convert("RGBA")
            if max(im.size) > args.tex_size:
                k = args.tex_size / float(max(im.size))
                im = im.resize((max(1, int(im.size[0] * k)), max(1, int(im.size[1] * k))), Image.LANCZOS)
            out = os.path.join(tex_dir, name + ".png")
            im.save(out, optimize=True)
            saved[name] = os.path.getsize(out)
        o["texture"] = name
    print("текстур: %d, %.1f МБ" % (len(saved), sum(saved.values()) / 1e6))

    out = {"fps": args.fps, "frames": frames, "cameras": cams, "objects": objects}
    d = os.path.join(ASSETS, "weapon_test")
    os.makedirs(d, exist_ok=True)
    path = os.path.join(d, "weapon.json")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, separators=(",", ":"))
    print("записано %s (%.1f МБ), частей: %d" % (path, os.path.getsize(path) / 1e6, len(objects)))
    for o in objects:
        print("  %-34s %-34s вершин %6d  %s" % (o["name"], o["material"], len(o["positions"]) // 9 * 3 if False else len(o["positions"]) // 3,
                                               o["texture"] or "без текстуры"))


if __name__ == "__main__":
    main()
