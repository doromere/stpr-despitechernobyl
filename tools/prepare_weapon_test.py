#!/usr/bin/env python3
"""
ВРЕМЕННЫЙ тест: показать оружие из .glb в игре (команда /dcgun). Потом удаляется целиком (см. docs/18-weapon-test.md).

Запуск из корня проекта:
    python tools/prepare_weapon_test.py путь/к/оружию.glb

Что делает:
  1. Читает .glb: сетки частей оружия (корпус, затвор, магазин, мушка и т.д.) и общую анимацию (покадрово, 60 к/с).
  2. Записывает assets/despitechernobyl/weapon_test/weapon.json (сетки, покадровые положения частей, три камеры для просмотра).
  3. Сохраняет текстуру в assets/despitechernobyl/textures/weapon_test/ (уменьшена до 2048x2048).
Части без текстуры (в файле у них только серый цвет 0.8, из-за него они «белые») красятся тёмным «металлом» (--plain-color).
Нужен Pillow (pip install pillow).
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


def quat_from_basis(right, up, back):
    """Кватернион (x, y, z, w) из столбцов матрицы поворота: right, up, back (back = -направление взгляда камеры)."""
    m00, m10, m20 = right
    m01, m11, m21 = up
    m02, m12, m22 = back
    tr = m00 + m11 + m22
    if tr > 0:
        s = math.sqrt(tr + 1.0) * 2
        return [(m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, 0.25 * s]
    if m00 > m11 and m00 > m22:
        s = math.sqrt(1.0 + m00 - m11 - m22) * 2
        return [0.25 * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s]
    if m11 > m22:
        s = math.sqrt(1.0 + m11 - m00 - m22) * 2
        return [(m01 + m10) / s, 0.25 * s, (m12 + m21) / s, (m02 - m20) / s]
    s = math.sqrt(1.0 + m22 - m00 - m11) * 2
    return [(m02 + m20) / s, (m12 + m21) / s, 0.25 * s, (m10 - m01) / s]


def norm(v):
    l = math.sqrt(sum(c * c for c in v)) or 1.0
    return [c / l for c in v]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def look_camera(pos, target, up_hint):
    """Камера в точке pos, смотрящая на target (в glTF камера смотрит вдоль -Z своей системы)."""
    fwd = norm([target[i] - pos[i] for i in range(3)])
    right = norm(cross(fwd, up_hint))
    up = cross(right, fwd)
    back = [-c for c in fwd]
    return list(pos), quat_from_basis(right, up, back)


def main():
    ap = argparse.ArgumentParser(description="ВРЕМЕННЫЙ тест оружия из .glb")
    ap.add_argument("glb")
    ap.add_argument("--tex-size", type=int, default=2048)
    ap.add_argument("--fps", type=float, default=60.0)
    ap.add_argument("--plain-color", default="0.2,0.21,0.22", help="цвет частей без текстуры: r,g,b от 0 до 1 (по умолчанию тёмный металл)")
    args = ap.parse_args()
    try:
        from PIL import Image
    except ImportError:
        sys.exit("ОШИБКА: нужен Pillow: pip install pillow")
    Image.MAX_IMAGE_PIXELS = None
    if not os.path.isdir(ASSETS):
        sys.exit("ОШИБКА: запускайте из корня проекта (там, где build.gradle)")
    plain = [float(x) for x in args.plain_color.split(",")]

    js, blob = pg.load_glb(args.glb)
    g = pg.Gltf(js, blob)
    nodes = js["nodes"]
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

    last_key = max(ts[-1] for ts, _, _ in anim.values())
    frames = int(round(last_key * args.fps)) + 1
    print("кадров: %d (%.2f с при %g к/с)" % (frames, last_key, args.fps))

    objects = []
    stats = {}
    for i, n in enumerate(nodes):
        if "mesh" not in n:
            continue
        track_t, track_r, track_s = [], [], []
        for f in range(frames):
            t = f / args.fps
            track_t.append(list(sample(i, "translation", t, tuple(n.get("translation", (0, 0, 0))))))
            track_r.append(list(sample(i, "rotation", t, tuple(n.get("rotation", (0, 0, 0, 1))))))
            track_s.append(list(sample(i, "scale", t, tuple(n.get("scale", (1, 1, 1))))))
        # насколько часть двигается относительно первого кадра (для рассказа, что делает анимация)
        moved = [math.dist(track_t[f], track_t[0]) for f in range(frames)]
        stats[n["name"]] = (max(moved), next((f for f in range(frames) if moved[f] > 1e-3), None))
        mesh = js["meshes"][n["mesh"]]
        for pi, prim in enumerate(mesh["primitives"]):
            attrs = prim["attributes"]
            pos = g.read(attrs["POSITION"])
            nor = g.read(attrs["NORMAL"])
            uv = g.read(attrs["TEXCOORD_0"])
            idx = [v[0] for v in g.read(prim["indices"])]
            material = js["materials"][prim["material"]]
            base = material["pbrMetallicRoughness"].get("baseColorTexture")
            obj = {
                "name": n["name"] + ("" if len(mesh["primitives"]) == 1 else "_" + material["name"]),
                "material": material["name"],
                "image": js["textures"][base["index"]]["source"] if base else None,
                "positions": [round(c, 5) for p in pos for c in p],
                "normals": [round(c, 4) for q in nor for c in q],
                "uvs": [round(c, 5) for u in uv for c in u],
                "indices": idx,
                "track": {"t": [[round(c, 6) for c in v] for v in track_t],
                          "r": [[round(c, 6) for c in v] for v in track_r],
                          "s": [[round(c, 6) for c in v] for v in track_s]},
                "_world": (track_t, track_r, track_s, pos),
            }
            objects.append(obj)

    # --- общие размеры оружия на первом кадре, чтобы поставить камеры ---
    lo, hi = [1e9] * 3, [-1e9] * 3
    for o in objects:
        tt, rr, ss, pos = o["_world"]
        m = pg.trs_matrix(tt[0], rr[0], ss[0])
        for p in pos[::7]:
            w = pg.apply(m, p)
            for c in range(3):
                lo[c], hi[c] = min(lo[c], w[c]), max(hi[c], w[c])
    center = [(lo[c] + hi[c]) / 2 for c in range(3)]
    size = max(hi[c] - lo[c] for c in range(3))
    # оси оружия в мире: вперёд (ствол) = локальный +X, вверх = локальный -Z, вправо = локальный +Y
    ref = next(o for o in objects if o["name"] == "VSSK_M_Barrel" or o["name"].startswith("VSSK"))
    rm = pg.trs_matrix(ref["_world"][0][0], ref["_world"][1][0], ref["_world"][2][0])
    origin = pg.apply(rm, (0, 0, 0))
    fwd = norm([a - b for a, b in zip(pg.apply(rm, (1, 0, 0)), origin)])
    up = norm([a - b for a, b in zip(pg.apply(rm, (0, 0, -1)), origin)])
    right = norm(cross(fwd, up))
    print("габариты оружия (длина по стволу ~ %.2f), центр %s" % (size, [round(c, 2) for c in center]))

    def at(f_back, f_right, f_up):
        return [center[i] - fwd[i] * f_back * size + right[i] * f_right * size + up[i] * f_up * size for i in range(3)]

    cams = []
    # 0: три четверти сзади справа; 1: сбоку справа; 2: «от первого лица» (смотрим вдоль ствола, оружие внизу справа)
    for name, (b, r, u), fov in (("3/4 rear right", (0.85, 0.65, 0.35), 38.0),
                                 ("side right", (0.0, 1.35, 0.0), 30.0)):
        pos, q = look_camera(at(b, r, u), center, up)
        cams.append({"name": name, "fovY": fov, "t": [[round(c, 5) for c in pos]], "r": [[round(c, 6) for c in q]]})
    fp_pos = at(1.0, -0.20, 0.19)
    fp_target = [fp_pos[i] + fwd[i] * size for i in range(3)]
    pos, q = look_camera(fp_pos, fp_target, up)
    cams.append({"name": "first person", "fovY": 52.0, "t": [[round(c, 5) for c in pos]], "r": [[round(c, 6) for c in q]]})

    # --- текстуры ---
    tex_dir = os.path.join(ASSETS, "textures", "weapon_test")
    os.makedirs(tex_dir, exist_ok=True)
    saved = {}
    for o in objects:
        if o["image"] is None:
            o["color"] = plain
            o["texture"] = ""
        else:
            name = "weapon_main_%d" % o["image"]
            if name not in saved:
                im = Image.open(io.BytesIO(g.image_bytes(o["image"])))
                im.load()
                if im.mode not in ("RGB", "RGBA"):
                    im = im.convert("RGB")
                if max(im.size) > args.tex_size:
                    im = im.resize((args.tex_size, args.tex_size), Image.LANCZOS)
                out = os.path.join(tex_dir, name + ".png")
                im.save(out, optimize=True)
                print("текстура %s: %dx%d, %.2f МБ" % (name, im.size[0], im.size[1], os.path.getsize(out) / 1e6))
                saved[name] = True
            o["texture"] = name
        del o["image"], o["_world"]

    out = {"fps": args.fps, "frames": frames, "cameras": cams, "objects": objects}
    d = os.path.join(ASSETS, "weapon_test")
    os.makedirs(d, exist_ok=True)
    path = os.path.join(d, "weapon.json")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, separators=(",", ":"))
    print("записано %s (%.2f МБ)" % (path, os.path.getsize(path) / 1e6))
    for o in objects:
        print("  часть %-22s материал %-10s вершин %5d %s" % (o["name"], o["material"], len(o["positions"]) // 3,
                                                          "текстура " + o["texture"] if o["texture"] else "без текстуры (цвет %s)" % o["color"]))
    print("что двигается (части, насколько, с какого кадра):")
    for k, (dist, first) in stats.items():
        print("  %-16s ход %.3f  начало кадр %s" % (k, dist, first))


if __name__ == "__main__":
    main()
