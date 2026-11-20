#!/usr/bin/env python3
"""
Подготовка анимации применения предмета (антирад, аптечка и другие) от первого лица из .glb автора.

Запуск из корня проекта (нужен Pillow: pip install pillow):
    python tools/prepare_item_anim.py art/items/anti_rad.anim.json

Что делает (подробно: docs/41-item-animations.md):
  1. Читает настройки: какой .glb, какие объекты сцены лишние (кубы, пол, старые руки), какая камера, какие кадры ролика,
     какая анимация двигает камеру.
  2. Части предмета, привязанные к костям без смешивания весов, становятся жёсткими частями (дорожка на кадр).
     Сетка, где вершины смешаны между костями (руки: локоть сгибается плавно), остаётся настоящим скином: в файл пишутся
     кости и веса, игра сама сгибает её каждый кадр. Так анимация не рвётся на сгибах.
  3. Камера: положение и поле зрения берутся из файла. Анимация камеры отдельно: руки и предмет в файле дочерние к камере,
     поэтому её поворот в игре не двигает руки, а качает вид игрока на мир (как в Blender, где крутится мир за руками).
  4. Модификатор Build (сетка появляется по граням, бинт наматывается): если .glb сделан tools/blend_to_glb.py, у объекта
     есть кадр появления каждого треугольника; треугольники сортируются по нему, на кадр пишется число видимых.
  5. Пишет assets/despitechernobyl/item_anims/<имя>/anim.json и textures/item_anims/<имя>/*.png.
Единицы сцены метры (1 метр это 1 блок).
"""
import argparse
import fnmatch
import io
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import prepare_glb as pg  # noqa: E402
import prepare_weapon as pw  # noqa: E402

MOD = "despitechernobyl"
ASSETS = os.path.join("src", "main", "resources", "assets", MOD)
PLAIN = [0.6, 0.6, 0.6]


def qmul(a, b):
    ax, ay, az, aw = a
    bx, by, bz, bw = b
    return [aw * bx + ax * bw + ay * bz - az * by, aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw, aw * bw - ax * bx - ay * by - az * bz]


def qinv(a):
    return [-a[0], -a[1], -a[2], a[3]]


def qrot(q, v):
    """Поворот вектора кватернионом."""
    p = qmul(qmul(q, [v[0], v[1], v[2], 0.0]), qinv(q))
    return p[:3]


def main():
    ap = argparse.ArgumentParser(description="Подготовка анимации применения предмета из .glb")
    ap.add_argument("config", help="файл настроек, например art/items/anti_rad.anim.json")
    args = ap.parse_args()
    try:
        from PIL import Image
    except ImportError:
        sys.exit("ОШИБКА: нужен Pillow: pip install pillow")
    Image.MAX_IMAGE_PIXELS = None
    if not os.path.isdir(ASSETS):
        sys.exit("ОШИБКА: запускайте из корня проекта (там, где build.gradle)")
    cfg = json.load(open(args.config, encoding="utf-8"))
    iid = cfg["id"]
    S = float(cfg.get("scale", 1.0))
    fps = float(cfg.get("fps", 60))
    tex_size = int(cfg.get("textureSize", 1024))
    skip = cfg.get("skip", [])
    cam_anims = set(cfg.get("cameraAnimations", []))

    def skipped(name):
        return any(fnmatch.fnmatchcase(name or "", pat) for pat in skip)

    js, blob = pg.load_glb(cfg["glb"])
    g = pg.Gltf(js, blob)
    nodes = js["nodes"]
    parent = {}
    for i, n in enumerate(nodes):
        for c in n.get("children", []):
            parent[c] = i

    anim, cam = {}, {}
    for a in js.get("animations", []):
        for ch in a["channels"]:
            s = a["samplers"][ch["sampler"]]
            c = pw.Channel([t[0] for t in g.read(s["input"])], g.read(s["output"]), s.get("interpolation", "LINEAR"))
            (cam if a.get("name") in cam_anims else anim)[(ch["target"]["node"], ch["target"]["path"])] = c
    last_key = max(c.times[-1] for c in list(anim.values()) + list(cam.values()))
    frames = int(round(last_key * fps)) + 1
    first, last = int(cfg["clip"][0]), int(cfg["clip"][1])
    if not (0 <= first < last <= frames - 1):
        sys.exit("ОШИБКА: кадры ролика %s вне записи (0..%d)" % (cfg["clip"], frames - 1))
    print("кадров в записи: %d (%.2f с при %g к/с), ролик %d..%d" % (frames, last_key, fps, first, last))

    def local(i, f, table):
        n = nodes[i]
        t = f / fps
        parts = []
        for path, default in (("translation", (0, 0, 0)), ("rotation", (0, 0, 0, 1)), ("scale", (1, 1, 1))):
            c = table.get((i, path))
            parts.append(c.at(path, t) if c else tuple(n.get(path, default)))
        return pg.trs_matrix(*parts)

    wcache = {}

    def world(i, f):
        """Положение узла без анимации камеры (камера стоит в покое)."""
        key = (i, f)
        if key not in wcache:
            m = local(i, f, anim)
            if i in parent:
                m = pg.mat_mul(world(parent[i], f), m)
            wcache[key] = m
        return wcache[key]

    def image_of(mi):
        base = js["materials"][mi]["pbrMetallicRoughness"].get("baseColorTexture") if mi is not None else None
        return js["textures"][base["index"]]["source"] if base else None

    images = {}

    def pil(img):
        if img not in images:
            im = Image.open(io.BytesIO(g.image_bytes(img)))
            im.load()
            images[img] = im.convert("RGBA")
        return images[img]

    def translucent(mi, uv, idx):
        """Нужна ли прозрачность: материал прозрачный (BLEND) и там, где сетка берёт текстуру, альфа заметно меньше 1."""
        if mi is None or js["materials"][mi].get("alphaMode") != "BLEND":
            return False
        img = image_of(mi)
        if img is None:
            return False
        im = pil(img)
        w, h = im.size
        low = 0
        count = 0
        for k in range(0, len(idx), 3):
            u = sum(uv[idx[k + j]][0] for j in range(3)) / 3.0
            v = sum(uv[idx[k + j]][1] for j in range(3)) / 3.0
            a = im.getpixel((int((u % 1.0) * (w - 1)), int((v % 1.0) * (h - 1))))[3]
            count += 1
            low += 1 if a < 200 else 0
        return count > 0 and low / float(count) > 0.1

    objects = []
    skipped_names = []
    track_cache = {}

    def joint_track(skin, j):
        key = (id(skin), j)
        if key not in track_cache:
            ibm = pw.mat_from_flat(g.read(skin["inverseBindMatrices"])[j])
            track_cache[key] = pw.track_json([pg.mat_mul(world(skin["joints"][j], f), ibm) for f in range(frames)], S)
        return track_cache[key]

    def mesh_part(name, prim, extra):
        mi = prim.get("material")
        part = {"name": name, "material": js["materials"][mi]["name"] if mi is not None else "-", "image": image_of(mi)}
        if mi is not None:
            # цвет материала без текстуры (например, стальная игла): берём базовый цвет из Blender
            part["plain"] = js["materials"][mi].get("pbrMetallicRoughness", {}).get("baseColorFactor", PLAIN + [1.0])[:3]
        part.update(extra)
        return part

    for ni, n in enumerate(nodes):
        if "mesh" not in n:
            continue
        chain, k = [], ni
        while k is not None:
            chain.append(nodes[k].get("name"))
            k = parent.get(k)
        if any(skipped(c) for c in chain):
            skipped_names.append(n.get("name"))
            continue
        for pi, prim in enumerate(js["meshes"][n["mesh"]]["primitives"]):
            attrs = prim["attributes"]
            pos = g.read(attrs["POSITION"])
            nor = g.read(attrs["NORMAL"])
            uv = g.read(attrs["TEXCOORD_0"]) if "TEXCOORD_0" in attrs else [(0.0, 0.0)] * len(pos)
            idx = [v[0] for v in g.read(prim["indices"])]
            blend = translucent(prim.get("material"), uv, idx)
            base_name = n["name"] if pi == 0 else "%s_%d" % (n["name"], pi)
            reveal = (n.get("extras") or {}).get("dcReveal")
            if "skin" not in n:
                extra = {}
                if reveal and pi < len(reveal) and len(reveal[pi]) == len(idx) // 3:
                    # модификатор Build (см. tools/blend_to_glb.py): треугольники по порядку появления,
                    # на каждый кадр число уже видимых; -1 значит «не появляется»
                    appear = reveal[pi]
                    order = sorted(range(len(appear)), key=lambda t: (appear[t] < 0, appear[t]))
                    idx = [idx[t * 3 + j] for t in order for j in range(3)]
                    shown = [appear[t] for t in order if appear[t] >= 0]
                    extra["reveal"] = [sum(1 for a in shown if a <= f) for f in range(frames)]
                    print("  %s появляется по граням (Build): кадры %d..%d, %d треугольников" % (
                        base_name, min(shown) if shown else -1, max(shown) if shown else -1, len(shown)))
                elif reveal:
                    print("ВНИМАНИЕ: %s: данные Build не совпадают с сеткой, часть видна целиком" % base_name)
                extra.update({
                    "kind": "rigid", "blend": blend,
                    "positions": [round(c, 5) for q in pos for c in q], "normals": [round(c, 3) for q in nor for c in q],
                    "uvs": [round(c, 5) for q in uv for c in q], "indices": idx,
                    "track": pw.track_json([world(ni, f) for f in range(frames)], S)})
                objects.append(mesh_part(base_name, prim, extra))
                continue
            if reveal:
                print("ВНИМАНИЕ: %s: модификатор Build у сетки со скелетом пока не поддержан, часть видна целиком" % base_name)
            skin = js["skins"][n["skin"]]
            jn = g.read(attrs["JOINTS_0"])
            wt = g.read(attrs["WEIGHTS_0"])
            blended = any(max(w) < 0.999 for w in wt)
            if blended:
                # настоящий скин: кости и веса на вершину, игра сгибает сетку сама
                used = sorted(set(jn[v][k] for v in range(len(pos)) for k in range(4) if wt[v][k] > 1e-4))
                remap = {j: i for i, j in enumerate(used)}
                vj, vw = [], []
                for v in range(len(pos)):
                    pairs = sorted([(wt[v][k], jn[v][k]) for k in range(4) if wt[v][k] > 1e-4], reverse=True)[:4]
                    total = sum(w for w, _ in pairs) or 1.0
                    pairs += [(0.0, pairs[0][1])] * (4 - len(pairs))
                    vj.extend(remap[j] for _, j in pairs)
                    vw.extend(round(w / total, 4) for w, _ in pairs)
                objects.append(mesh_part(base_name, prim, {
                    "kind": "skinned", "blend": blend,
                    "positions": [round(c, 5) for q in pos for c in q], "normals": [round(c, 3) for q in nor for c in q],
                    "uvs": [round(c, 5) for q in uv for c in q], "indices": idx,
                    "joints": vj, "weights": vw,
                    "jointNames": [nodes[skin["joints"][j]]["name"] for j in used],
                    "jointTracks": [joint_track(skin, j) for j in used]}))
                continue
            # жёсткие части по кости (у каждой вершины одна кость)
            main = [jn[v][max(range(4), key=lambda k: wt[v][k])] for v in range(len(pos))]
            by_joint = {}
            for k in range(0, len(idx), 3):
                by_joint.setdefault(main[idx[k]], []).append(idx[k:k + 3])
            for j, tris in by_joint.items():
                rm, p2, n2, u2, i2 = {}, [], [], [], []
                for tri in tris:
                    for v in tri:
                        if v not in rm:
                            rm[v] = len(p2)
                            p2.append(pos[v])
                            n2.append(nor[v])
                            u2.append(uv[v])
                        i2.append(rm[v])
                objects.append(mesh_part("%s_%s" % (base_name, nodes[skin["joints"][j]]["name"]), prim, {
                    "kind": "rigid", "blend": blend,
                    "positions": [round(c, 5) for q in p2 for c in q], "normals": [round(c, 3) for q in n2 for c in q],
                    "uvs": [round(c, 5) for q in u2 for c in q], "indices": i2,
                    "track": joint_track(skin, j)}))

    # --- камера: положение и поле зрения в покое, поворот отдельной дорожкой ---
    cam_nodes = [i for i, n in enumerate(nodes) if n.get("name") == cfg.get("cameraNode") and "camera" in n]
    if not cam_nodes:
        sys.exit("ОШИБКА: в файле нет камеры %s (экспортируйте с Include > Cameras)" % cfg.get("cameraNode"))
    ci = cam_nodes[0]
    persp = js["cameras"][nodes[ci]["camera"]]["perspective"]
    t0, q0, _s = pw.decompose(world(ci, first))
    camera = {"fovY": round(math.degrees(persp["yfov"]), 3), "t": [[round(c * S, 6) for c in t0]], "r": [[round(c, 6) for c in q0]]}

    motion = None
    if cam:
        def cam_local(f):
            n = nodes[ci]
            out = []
            for path, default in (("translation", (0, 0, 0)), ("rotation", (0, 0, 0, 1))):
                c = cam.get((ci, path))
                out.append(c.at(path, f / fps) if c else tuple(n.get(path, default)))
            return out
        ct0, cq0 = cam_local(first)
        rr, tt = [], []
        prev = None
        for f in range(frames):
            ct, cq = cam_local(f)
            d = qmul(qinv(list(cq0)), list(cq))          # поворот камеры в её собственных осях от первого кадра ролика
            if prev is not None and sum(a * b for a, b in zip(d, prev)) < 0:
                d = [-c for c in d]
            prev = d
            rr.append([round(c, 6) for c in d])
            dt = qrot(qinv(list(cq0)), [ct[k] - ct0[k] for k in range(3)])  # сдвиг камеры в её осях
            tt.append([round(c * S, 6) for c in dt])
        motion = pw.collapse({"t": tt, "r": rr, "s": [[1, 1, 1]] * frames})
        motion.pop("s", None)
        biggest = 0.0
        for d in rr:
            biggest = max(biggest, 2 * math.degrees(math.acos(min(1.0, abs(d[3])))))
        print("движение камеры: поворот до %.2f градуса от первого кадра ролика" % biggest)

    # --- текстуры ---
    tex_dir = os.path.join(ASSETS, "textures", "item_anims", iid)
    os.makedirs(tex_dir, exist_ok=True)
    saved = {}
    for o in objects:
        img = o.pop("image", None)
        plain = o.pop("plain", None)
        if img is None:
            o["color"] = [round(c, 4) for c in (plain or PLAIN)]
            o["texture"] = ""
            o["pixel"] = False
            continue
        name = "t%02d" % img
        im = pil(img)
        pixel = max(im.size) <= 128   # маленькая пиксельная текстура (кожа Стива): без сглаживания
        if name not in saved:
            out_im = im
            if max(out_im.size) > tex_size:
                k = tex_size / float(max(out_im.size))
                out_im = out_im.resize((max(1, int(out_im.size[0] * k)), max(1, int(out_im.size[1] * k))), Image.LANCZOS)
            path = os.path.join(tex_dir, name + ".png")
            out_im.save(path, optimize=True)
            saved[name] = os.path.getsize(path)
        o["texture"] = name
        o["pixel"] = pixel
    for fn in os.listdir(tex_dir):
        if fn.endswith(".png") and fn[:-4] not in saved:
            os.remove(os.path.join(tex_dir, fn))

    out = {"id": iid, "fps": fps, "frames": frames, "clip": [first, last], "camera": camera, "cameraMotion": motion,
           "objects": objects}
    d = os.path.join(ASSETS, "item_anims", iid)
    os.makedirs(d, exist_ok=True)
    path = os.path.join(d, "anim.json")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, separators=(",", ":"), ensure_ascii=False)
    print("записано %s (%.2f МБ), частей: %d, текстур: %d (%.2f МБ)" % (path, os.path.getsize(path) / 1e6, len(objects),
                                                                    len(saved), sum(saved.values()) / 1e6))
    for o in objects:
        print("  %-8s %-46s треугольников %5d%s%s%s%s" % (o["kind"], o["name"][:46], len(o["indices"]) // 3,
                                                       "  прозрачная" if o["blend"] else "",
                                                       "  пиксельная текстура" if o["pixel"] else "",
                                                       "  появляется по граням" if "reveal" in o else "",
                                                       "  кости: " + ", ".join(o["jointNames"]) if o["kind"] == "skinned" else ""))
    if skipped_names:
        print("убрано из сцены (по настройкам skip): %s" % ", ".join(skipped_names))


if __name__ == "__main__":
    main()
