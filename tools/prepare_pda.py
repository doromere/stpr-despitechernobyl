#!/usr/bin/env python3
"""
Подготовка 3D-ПДА с несколькими 60 FPS анимациями из .glb автора (art/pda/pda_animations_60fps.glb).

Запуск из корня проекта (нужен Pillow: pip install pillow):
    python tools/prepare_pda.py

Что делает:
  1. Читает все 10 клипов (PDA_Draw, PDA_Idle, PDA_Holster, PDA_Tab_Next, PDA_Map_Click,
     PDA_Zoom_In, PDA_Zoom_Idle, PDA_Zoom_Tab_Next, PDA_Zoom_Map_Click, PDA_Zoom_Out) на 60 к/с.
  2. Вычисляет все позы в локальной системе координат камеры Blender.
  3. Сетку корпуса и 6 кнопок ПДА, где у каждой вершины одна доминирующая кость, делит на жёсткие части
     (в игре рисуются быстрыми display list без CPU-скиннинга 9500 треугольников).
     Руки со сгибами в локтях (смешанные веса) оставляет настоящим скином.
  4. Выделяет отдельный 4-вершинный экран (MI_que_pda_old_on), автоматически выравнивает его UV
     в [0..1]x[0..1] (TL=(0,1), TR=(1,1), BR=(1,0), BL=(0,0) для OpenGL FBO) по позе PDA_Zoom_Idle
     и сохраняет локальные координаты 4 углов для точного 3D-рейкаста мыши.
  5. Неподвижные в клипе дорожки сжимает до 1 кадра (RigidTrack в Java сам фиксирует крайний кадр).
  6. Пишет assets/despitechernobyl/pda/pda_v2.json и textures/pda/pda_arms.png, pda_body.png.
"""
import argparse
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
DEFAULT_GLB = os.path.join("art", "pda", "pda_animations_60fps.glb")
OUT_JSON = os.path.join(ASSETS, "pda", "pda_v2.json")
TEX_DIR = os.path.join(ASSETS, "textures", "pda")

CLIP_MAP = {
    "PDA_Draw": "draw",
    "PDA_Idle": "idle",
    "PDA_Holster": "holster",
    "PDA_Tab_Next": "tab_next",
    "PDA_Map_Click": "map_click",
    "PDA_Zoom_In": "zoom_in",
    "PDA_Zoom_Idle": "zoom_idle",
    "PDA_Zoom_Tab_Next": "zoom_tab_next",
    "PDA_Zoom_Map_Click": "zoom_map_click",
    "PDA_Zoom_Out": "zoom_out",
}

# Смещение левой руки в camera-space (метры): сдвиг влево, чуть вниз и вглубь (-Z) к плоскости корпуса,
# чтобы рука плотно держала левую серую рамку без щели/левитации и не перекрывала экран.
LEFT_ARM_OFFSET_CAM = (-0.032, -0.024, -0.028)

# Мягкая отдача корпуса ПДА (jnt_offset) при нажатиях кнопок: физические кнопки и рука работают на 100%,
# а сам корпус даёт деликатный тактильный микро-отклик без резкого подёргивания экрана.
CLICK_RECOIL_SCALE_HAND = 0.42
CLICK_RECOIL_SCALE_ZOOM = 0.28


def damp_click_recoil(clip, jnt_offset_node, factor):
    """Смягчает отдачу корпуса (jnt_offset translation/rotation) в клипе нажатия к базовому кадру 0."""
    if jnt_offset_node is None:
        return
    channels = clip["channels"]
    tr = channels.get((jnt_offset_node, "translation"))
    if tr is not None and len(tr.values) > 1:
        b = tr.values[0]
        vals = [
            (b[0] + (v[0] - b[0]) * factor, b[1] + (v[1] - b[1]) * factor, b[2] + (v[2] - b[2]) * factor)
            for v in tr.values
        ]
        channels[(jnt_offset_node, "translation")] = pw.Channel(list(tr.times), vals, tr.interp)

    ro = channels.get((jnt_offset_node, "rotation"))
    if ro is not None and len(ro.values) > 1:
        b = ro.values[0]
        vals = []
        for v in ro.values:
            dot = sum(b[k] * v[k] for k in range(4))
            vv = tuple(-x for x in v) if dot < 0 else v
            q = [b[k] + (vv[k] - b[k]) * factor for k in range(4)]
            ql = math.sqrt(sum(c * c for c in q)) or 1.0
            vals.append(tuple(c / ql for c in q))
        channels[(jnt_offset_node, "rotation")] = pw.Channel(list(ro.times), vals, ro.interp)


def bake_normal_relief(diffuse_im, normal_im):
    """Запекает тонкий направленный рельеф и фаски из normal-карты в диффуз (для чёткого корпуса в OpenGL 1.12.2)."""
    from PIL import Image, ImageFilter

    if normal_im.size != diffuse_im.size:
        normal_im = normal_im.resize(diffuse_im.size, Image.BICUBIC)
    w, h = diffuse_im.size
    d_px = diffuse_im.load()
    n_px = normal_im.load()
    # Направление ключевого света (сверху-слева-спереди) в tangent-space
    lx, ly, lz = -0.45, 0.55, 0.70
    llen = math.sqrt(lx * lx + ly * ly + lz * lz)
    lx, ly, lz = lx / llen, ly / llen, lz / llen
    base_ndotl = lz  # для плоской нормали (0, 0, 1)

    out = Image.new("RGBA", (w, h))
    o_px = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = d_px[x, y]
            nr, ng, nb = n_px[x, y][:3]
            nx = (nr / 127.5) - 1.0
            ny = (ng / 127.5) - 1.0
            nz = max(0.05, (nb / 127.5) - 1.0)
            nlen = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
            nx, ny, nz = nx / nlen, ny / nlen, nz / nlen
            ndotl = nx * lx + ny * ly + nz * lz
            # Мягкий рельеф + лёгкое затемнение глубоких канавок (когда nz < 1)
            cavity = 1.0 - (1.0 - nz) * 0.45
            shade = (1.0 + (ndotl - base_ndotl) * 0.55) * cavity
            shade = max(0.65, min(1.32, shade))
            o_px[x, y] = (
                max(0, min(255, int(round(r * shade)))),
                max(0, min(255, int(round(g * shade)))),
                max(0, min(255, int(round(b * shade)))),
                a,
            )
    # Лёгкая резкость для чётких надписей и фактуры пластика
    return out.filter(ImageFilter.UnsharpMask(radius=1.0, percent=70, threshold=2))


def synthesize_tab_prev(tab_next_clip, right_arm_node, btn_top_node, btn_bot_node, nodes):
    """
    Синтезирует клип нажатия нижней кнопки (btn_bot_out) из PDA_Tab_Next:
      - переносит ход нажатия с btn_top_out на btn_bot_out;
      - смещает пик подъёма правой руки по Z с +0.19 (верхняя кнопка) на +0.01 (нижняя кнопка,
        зеркально шагу +0.19 -> +0.10 у btn_ok -> +0.01 у btn_bot_out).
    """
    channels = dict(tab_next_clip["channels"])

    # 1. Переносим нажатие кнопки с btn_top_out на btn_bot_out
    top_ch = channels.pop((btn_top_node, "translation"), None)
    if top_ch is not None and btn_bot_node is not None:
        top_base = top_ch.values[0]
        bot_base = tuple(nodes[btn_bot_node].get("translation", (0.0, 0.0, 0.0)))
        bot_vals = [
            (
                bot_base[0] + (v[0] - top_base[0]),
                bot_base[1] + (v[1] - top_base[1]),
                bot_base[2] + (v[2] - top_base[2]),
            )
            for v in top_ch.values
        ]
        channels[(btn_bot_node, "translation")] = pw.Channel(list(top_ch.times), bot_vals, top_ch.interp)

    # 2. Смещаем пик Z правой руки с +0.19 до +0.01 (пропорционально профилю нажатия)
    arm_ch = channels.get((right_arm_node, "translation"))
    if arm_ch is not None:
        base = arm_ch.values[0]
        dz_scale = 0.01 / 0.19
        arm_vals = [
            (v[0], v[1], base[2] + (v[2] - base[2]) * dz_scale)
            for v in arm_ch.values
        ]
        channels[(right_arm_node, "translation")] = pw.Channel(list(arm_ch.times), arm_vals, arm_ch.interp)

    return {
        "source": tab_next_clip["source"] + " (synth bot)",
        "t_min": tab_next_clip["t_min"],
        "t_max": tab_next_clip["t_max"],
        "frames": tab_next_clip["frames"],
        "channels": channels,
    }


def mat_mul_vec(m, v):
    x, y, z = v
    return (
        m[0][0] * x + m[0][1] * y + m[0][2] * z + m[0][3],
        m[1][0] * x + m[1][1] * y + m[1][2] * z + m[1][3],
        m[2][0] * x + m[2][1] * y + m[2][2] * z + m[2][3],
    )


def compress_track(tr, eps_t=1e-4, eps_r=1e-4, eps_s=1e-4):
    """Если дорожка неподвижна на всех кадрах клипа, оставляем 1 кадр."""
    ts, rs, ss = tr["t"], tr["r"], tr["s"]
    if len(ts) <= 1:
        return tr
    t0, r0, s0 = ts[0], rs[0], ss[0]
    for i in range(1, len(ts)):
        if any(abs(ts[i][k] - t0[k]) > eps_t for k in range(3)):
            return tr
        if any(abs(ss[i][k] - s0[k]) > eps_s for k in range(3)):
            return tr
        dot = sum(rs[i][k] * r0[k] for k in range(4))
        if abs(dot) < 1.0 - eps_r:
            return tr
    return {"t": [t0], "r": [r0], "s": [s0]}


def build_track(matrices, scale=1.0):
    return compress_track(pw.track_json(matrices, scale))


def is_screen_material(name):
    low = (name or "").lower()
    return "pda_old_on" in low or low.endswith("_on") or "screen" in low


def main():
    ap = argparse.ArgumentParser(description="Подготовка 60 FPS 3D-ПДА из .glb")
    ap.add_argument("glb", nargs="?", default=DEFAULT_GLB, help="путь к .glb (по умолчанию art/pda/pda_animations_60fps.glb)")
    ap.add_argument("--fps", type=float, default=60.0, help="частота сэмплирования (по умолчанию 60)")
    args = ap.parse_args()

    try:
        from PIL import Image
    except ImportError:
        sys.exit("ОШИБКА: нужен Pillow: pip install pillow")
    Image.MAX_IMAGE_PIXELS = None

    if not os.path.isdir(ASSETS):
        sys.exit("ОШИБКА: запускайте из корня проекта (там, где build.gradle)")
    if not os.path.isfile(args.glb):
        sys.exit("ОШИБКА: файл не найден: " + args.glb)

    js, blob = pg.load_glb(args.glb)
    g = pg.Gltf(js, blob)
    nodes = js["nodes"]
    parent = {}
    for i, n in enumerate(nodes):
        for c in n.get("children", []):
            parent[c] = i

    cam_node = None
    fov_y = 58.72
    for i, n in enumerate(nodes):
        if "camera" in n:
            cam_node = i
            cam_def = js["cameras"][n["camera"]]
            if cam_def.get("type") == "perspective":
                fov_y = math.degrees(cam_def["perspective"]["yfov"])
            break
    if cam_node is None:
        sys.exit("ОШИБКА: в .glb не найдена камера (Camera)")
    print("Камера: node[%d] '%s', fovY=%.2f°" % (cam_node, nodes[cam_node].get("name"), fov_y))

    def find_node(name):
        for i, n in enumerate(nodes):
            if n.get("name") == name:
                return i
        return None

    jnt_pda_node = find_node("jnt_pda")
    jnt_offset_node = find_node("jnt_offset")
    lhand_node = find_node("Arm:Left:Lower_end")
    larm_upper_node = find_node("Arm:Left:Upper")
    rarm_upper_node = find_node("Arm:Right:Upper")
    btn_top_node = find_node("btn_top_out")
    btn_bot_node = find_node("btn_bot_out")

    def is_under_camera(ni):
        k = parent.get(ni)
        while k is not None:
            if k == cam_node:
                return True
            k = parent.get(k)
        return False

    # Считываем все 10 клипов
    clips_raw = {}
    for a in js.get("animations", []):
        raw_name = a.get("name", "")
        key = CLIP_MAP.get(raw_name)
        if key is None:
            print("  пропуск лишней анимации:", raw_name)
            continue
        channels = {}
        t_min, t_max = float("inf"), float("-inf")
        for ch in a["channels"]:
            s = a["samplers"][ch["sampler"]]
            times = [t[0] for t in g.read(s["input"])]
            vals = g.read(s["output"])
            channels[(ch["target"]["node"], ch["target"]["path"])] = pw.Channel(
                times, vals, s.get("interpolation", "LINEAR")
            )
            t_min = min(t_min, times[0])
            t_max = max(t_max, times[-1])
        frames = max(2, int(round((t_max - t_min) * args.fps)) + 1)
        clips_raw[key] = {
            "source": raw_name,
            "t_min": t_min,
            "t_max": t_max,
            "frames": frames,
            "channels": channels,
        }
        print("  клип %-14s <- %-18s %3d кадров (%.3f..%.3f с)" % (key, raw_name, frames, t_min, t_max))

    missing = [k for k in CLIP_MAP.values() if k not in clips_raw]
    if missing:
        sys.exit("ОШИБКА: в .glb не хватает клипов: " + ", ".join(missing))

    # Синтезируем клипы перелистывания назад (нажатие нижней физической кнопки btn_bot_out)
    if rarm_upper_node is not None and btn_top_node is not None and btn_bot_node is not None:
        clips_raw["tab_prev"] = synthesize_tab_prev(
            clips_raw["tab_next"], rarm_upper_node, btn_top_node, btn_bot_node, nodes
        )
        clips_raw["zoom_tab_prev"] = synthesize_tab_prev(
            clips_raw["zoom_tab_next"], rarm_upper_node, btn_top_node, btn_bot_node, nodes
        )
        print("  клип %-14s <- синтез btn_bot_out (%d кадров)" % ("tab_prev", clips_raw["tab_prev"]["frames"]))
        print("  клип %-14s <- синтез btn_bot_out (%d кадров)" % ("zoom_tab_prev", clips_raw["zoom_tab_prev"]["frames"]))

    # Смягчаем отдачу корпуса jnt_offset при нажатиях кнопок (кнопки и правая рука не трогаем)
    for cname in ("tab_next", "tab_prev", "map_click"):
        if cname in clips_raw:
            damp_click_recoil(clips_raw[cname], jnt_offset_node, CLICK_RECOIL_SCALE_HAND)
    for cname in ("zoom_tab_next", "zoom_tab_prev", "zoom_map_click"):
        if cname in clips_raw:
            damp_click_recoil(clips_raw[cname], jnt_offset_node, CLICK_RECOIL_SCALE_ZOOM)

    # Проверяем баг экспорта Blender NLA: попала ли одна и та же кривая jnt_pda.translation в несколько клипов
    leaked_jnt_pda = False
    if jnt_pda_node is not None and lhand_node is not None:
        ch_idle = clips_raw["idle"]["channels"].get((jnt_pda_node, "translation"))
        ch_zout = clips_raw["zoom_out"]["channels"].get((jnt_pda_node, "translation"))
        if ch_idle and ch_zout:
            d0 = sum(abs(ch_idle.values[0][k] - ch_zout.values[0][k]) for k in range(3))
            span = sum(abs(ch_idle.values[0][k] - ch_idle.values[-1][k]) for k in range(3))
            if d0 < 1e-4 and span > 0.1:
                leaked_jnt_pda = True
                print("  [FIX] Обнаружен баг NLA-экспорта Blender на jnt_pda.translation — привязываем смещение ПДА к левой руке (Arm:Left:Lower_end)")

    def make_evaluator(clip, lh_idle_ref=None):
        channels = clip["channels"]
        t_min = clip["t_min"]
        cache = {}
        world_cache = {}

        def local(i, f):
            n = nodes[i]
            t = t_min + f / args.fps
            parts = []
            for path, default in (("translation", (0, 0, 0)), ("rotation", (0, 0, 0, 1)), ("scale", (1, 1, 1))):
                if leaked_jnt_pda and i == jnt_pda_node and path == "translation":
                    parts.append(tuple(n.get(path, default)))
                    continue
                c = channels.get((i, path))
                parts.append(c.at(path, t) if c else tuple(n.get(path, default)))
            return pg.trs_matrix(*parts)

        def world(i, f):
            key = (i, f)
            if key not in world_cache:
                m = local(i, f)
                if i in parent:
                    m = pg.mat_mul(world(parent[i], f), m)
                world_cache[key] = m
            return world_cache[key]

        def cam_space(i, f):
            """Матрица узла в системе координат камеры (если узел дочерний к камере — идём вверх до камеры)."""
            key = (i, f)
            if key not in cache:
                if i == cam_node:
                    m = pw.identity()
                elif is_under_camera(i):
                    m = local(i, f)
                    p = parent[i]
                    if p != cam_node:
                        m = pg.mat_mul(cam_space(p, f), m)
                else:
                    m = pg.mat_mul(pw.inv_affine(world(cam_node, f)), world(i, f))
                # Чуть отводим левую руку влево/вниз, чтобы она держала рамку ПДА и не закрывала экран
                if i == larm_upper_node:
                    m = [row[:] for row in m]
                    m[0][3] += LEFT_ARM_OFFSET_CAM[0]
                    m[1][3] += LEFT_ARM_OFFSET_CAM[1]
                    m[2][3] += LEFT_ARM_OFFSET_CAM[2]
                # Привязываем корень ПДА к траектории левой руки относительно позы PDA_Idle
                if leaked_jnt_pda and lh_idle_ref is not None and i == jnt_pda_node:
                    lh = cam_space(lhand_node, f)
                    m = [row[:] for row in m]
                    m[0][3] += lh[0][3] - lh_idle_ref[0]
                    m[1][3] += lh[1][3] - lh_idle_ref[1]
                    m[2][3] += lh[2][3] - lh_idle_ref[2]
                cache[key] = m
            return cache[key]

        return cam_space, world

    # Опорное положение левой руки в конце PDA_Idle (где jnt_pda находится в [0, 0, 0])
    lh_idle_ref = None
    if leaked_jnt_pda:
        idle_cs, _ = make_evaluator(clips_raw["idle"], None)
        m_lh = idle_cs(lhand_node, clips_raw["idle"]["frames"] - 1)
        lh_idle_ref = (m_lh[0][3], m_lh[1][3], m_lh[2][3])

    # Выгружаем текстуры и проверяем их реальную непрозрачность
    os.makedirs(TEX_DIR, exist_ok=True)
    os.makedirs(os.path.dirname(OUT_JSON), exist_ok=True)

    def image_of(mi):
        if mi is None:
            return None
        base = js["materials"][mi].get("pbrMetallicRoughness", {}).get("baseColorTexture")
        return js["textures"][base["index"]]["source"] if base else None

    def normal_image_of(mi):
        if mi is None:
            return None
        nt = js["materials"][mi].get("normalTexture")
        return js["textures"][nt["index"]]["source"] if nt else None

    saved_tex = {}
    tex_info = {}
    for mi, mat in enumerate(js.get("materials", [])):
        if is_screen_material(mat.get("name")):
            continue
        img_idx = image_of(mi)
        if img_idx is None or img_idx in saved_tex:
            continue
        im = Image.open(io.BytesIO(g.image_bytes(img_idx))).convert("RGBA")
        w, h = im.size
        min_a, max_a = im.getchannel("A").getextrema()
        is_pixel = max(w, h) <= 128
        tex_name = "pda_arms" if is_pixel else "pda_body"
        if tex_name in saved_tex.values():
            tex_name = "pda_tex_%d" % img_idx
        norm_idx = normal_image_of(mi)
        if not is_pixel and norm_idx is not None:
            nim = Image.open(io.BytesIO(g.image_bytes(norm_idx))).convert("RGBA")
            # Сохраняем исходную normal-карту для GLSL-шейдера корпуса ПДА
            norm_path = os.path.join(TEX_DIR, tex_name + "_n.png")
            nim.save(norm_path)
            print("Текстура нормалей: %s_n.png (%dx%d)" % (tex_name, nim.size[0], nim.size[1]))
            # И лёгкий запечённый рельеф в диффуз как фоллбек без шейдера
            im = bake_normal_relief(im, nim)
            print("  запечён рельеф из normal-карты [%d] в %s.png" % (norm_idx, tex_name))
        out_path = os.path.join(TEX_DIR, tex_name + ".png")
        im.save(out_path)
        saved_tex[img_idx] = tex_name
        tex_info[img_idx] = {"name": tex_name, "pixel": is_pixel, "opaque": min_a >= 250}
        print("Текстура: %s.png (%dx%d, pixel=%s, alpha=%d..%d)" % (tex_name, w, h, is_pixel, min_a, max_a))

    # Разбираем геометрию на rigidParts, skinnedParts и screenPart
    rigid_specs = []
    skinned_specs = []
    screen_spec = None

    zoom_cam_space, _ = make_evaluator(clips_raw["zoom_idle"], lh_idle_ref)

    for ni, n in enumerate(nodes):
        if "mesh" not in n:
            continue
        mesh = js["meshes"][n["mesh"]]
        for pi, prim in enumerate(mesh["primitives"]):
            attrs = prim["attributes"]
            pos = g.read(attrs["POSITION"])
            nor = g.read(attrs["NORMAL"])
            uv = g.read(attrs["TEXCOORD_0"]) if "TEXCOORD_0" in attrs else [(0.0, 0.0)] * len(pos)
            idx = [v[0] for v in g.read(prim["indices"])]
            mi = prim.get("material")
            mat_name = js["materials"][mi]["name"] if mi is not None else "-"
            base_name = n["name"] if pi == 0 else "%s_%d" % (n["name"], pi)

            # Отдельный живой экран ПДА
            if is_screen_material(mat_name):
                if "skin" not in n:
                    sys.exit("ОШИБКА: экран ПДА без скелета не поддержан")
                skin = js["skins"][n["skin"]]
                jn = g.read(attrs["JOINTS_0"])
                wt = g.read(attrs["WEIGHTS_0"])
                main_j = jn[0][max(range(4), key=lambda k: wt[0][k])]
                joint_node = skin["joints"][main_j]
                ibm = pw.mat_from_flat(g.read(skin["inverseBindMatrices"])[main_j])
                # Вычисляем 4 вершины в camera-space в позе PDA_Zoom_Idle (кадр 0), чтобы точно определить TL/TR/BR/BL
                m_zoom = pg.mat_mul(zoom_cam_space(joint_node, 0), ibm)
                cam_pts = [mat_mul_vec(m_zoom, p) for p in pos]
                if len(pos) != 4:
                    sys.exit("ОШИБКА: ожидалось 4 вершины у экрана ПДА, найдено %d" % len(pos))
                # Сортируем по Y (верхние 2, нижние 2), затем по X (левая, правая)
                by_y = sorted(range(4), key=lambda v: cam_pts[v][1], reverse=True)
                top = sorted(by_y[:2], key=lambda v: cam_pts[v][0])
                bot = sorted(by_y[2:], key=lambda v: cam_pts[v][0])
                tl, tr, bl, br = top[0], top[1], bot[0], bot[1]
                # Канонические UV для OpenGL FBO (v=1 верх, v=0 низ)
                norm_uv = [(0.0, 0.0)] * 4
                norm_uv[tl] = (0.0, 1.0)
                norm_uv[tr] = (1.0, 1.0)
                norm_uv[br] = (1.0, 0.0)
                norm_uv[bl] = (0.0, 0.0)
                # Убедимся, что треугольники смотрят к камере (TL -> BL -> BR, TL -> BR -> TR)
                screen_indices = [tl, bl, br, tl, br, tr]
                corners_local = [pos[tl], pos[tr], pos[br], pos[bl]]
                screen_w = abs(cam_pts[tr][0] - cam_pts[tl][0])
                screen_h = abs(cam_pts[tl][1] - cam_pts[bl][1])
                print("Экран ПДА: %s (joint=%s, %d вершин, %.3fx%.3f м, aspect=%.3f)" % (
                    base_name, nodes[joint_node]["name"], len(pos), screen_w, screen_h, screen_w / max(1e-6, screen_h)))
                screen_spec = {
                    "name": base_name,
                    "jointNode": joint_node,
                    "ibm": ibm,
                    "positions": [round(c, 5) for q in pos for c in q],
                    "normals": [round(c, 3) for q in nor for c in q],
                    "uvs": [round(c, 5) for q in norm_uv for c in q],
                    "indices": screen_indices,
                    "corners": [round(c, 5) for q in corners_local for c in q],
                }
                continue

            img_idx = image_of(mi)
            info = tex_info.get(img_idx, {"name": "", "pixel": False, "opaque": True})
            blend = (mi is not None and js["materials"][mi].get("alphaMode") == "BLEND" and not info["opaque"])

            if "skin" not in n:
                rigid_specs.append({
                    "name": base_name,
                    "texture": info["name"],
                    "pixel": info["pixel"],
                    "blend": blend,
                    "node": ni,
                    "ibm": None,
                    "positions": [round(c, 5) for q in pos for c in q],
                    "normals": [round(c, 3) for q in nor for c in q],
                    "uvs": [round(c, 5) for q in uv for c in q],
                    "indices": idx,
                })
                continue

            skin = js["skins"][n["skin"]]
            jn = g.read(attrs["JOINTS_0"])
            wt = g.read(attrs["WEIGHTS_0"])
            blended = any(max(w) < 0.995 for w in wt)
            if blended:
                used = sorted(set(jn[v][k] for v in range(len(pos)) for k in range(4) if wt[v][k] > 1e-4))
                remap = {j: i for i, j in enumerate(used)}
                vj, vw = [], []
                for v in range(len(pos)):
                    pairs = sorted([(wt[v][k], jn[v][k]) for k in range(4) if wt[v][k] > 1e-4], reverse=True)[:4]
                    total = sum(w for w, _ in pairs) or 1.0
                    pairs += [(0.0, pairs[0][1])] * (4 - len(pairs))
                    vj.extend(remap[j] for _, j in pairs)
                    vw.extend(round(w / total, 4) for w, _ in pairs)
                ibms = g.read(skin["inverseBindMatrices"])
                skinned_specs.append({
                    "name": base_name,
                    "texture": info["name"],
                    "pixel": info["pixel"],
                    "blend": blend,
                    "positions": [round(c, 5) for q in pos for c in q],
                    "normals": [round(c, 3) for q in nor for c in q],
                    "uvs": [round(c, 5) for q in uv for c in q],
                    "indices": idx,
                    "joints": vj,
                    "weights": vw,
                    "jointNodes": [skin["joints"][j] for j in used],
                    "jointIbms": [pw.mat_from_flat(ibms[j]) for j in used],
                    "jointNames": [nodes[skin["joints"][j]]["name"] for j in used],
                })
                print("Скин: %s (%d треуг., %d костей, pixel=%s)" % (base_name, len(idx) // 3, len(used), info["pixel"]))
            else:
                # Жёсткие куски по главной кости (корпус + 6 отдельных кнопок ПДА)
                main = [jn[v][max(range(4), key=lambda k: wt[v][k])] for v in range(len(pos))]
                by_joint = {}
                for k in range(0, len(idx), 3):
                    by_joint.setdefault(main[idx[k]], []).append(idx[k:k + 3])
                ibms = g.read(skin["inverseBindMatrices"])
                for j, tris in sorted(by_joint.items()):
                    rm, p2, n2, u2, i2 = {}, [], [], [], []
                    for tri in tris:
                        for v in tri:
                            if v not in rm:
                                rm[v] = len(p2)
                                p2.append(pos[v])
                                n2.append(nor[v])
                                u2.append(uv[v])
                            i2.append(rm[v])
                    jname = nodes[skin["joints"][j]]["name"]
                    rigid_specs.append({
                        "name": "%s_%s" % (base_name, jname),
                        "texture": info["name"],
                        "pixel": info["pixel"],
                        "blend": blend,
                        "node": skin["joints"][j],
                        "ibm": pw.mat_from_flat(ibms[j]),
                        "positions": [round(c, 5) for q in p2 for c in q],
                        "normals": [round(c, 3) for q in n2 for c in q],
                        "uvs": [round(c, 5) for q in u2 for c in q],
                        "indices": i2,
                    })
                    print("Жёсткая часть: %s (%d треуг., кость=%s)" % (
                        "%s_%s" % (base_name, jname), len(tris), jname))

    if screen_spec is None:
        sys.exit("ОШИБКА: экран ПДА (MI_que_pda_old_on) не найден")

    # Генерируем дорожки для каждого из 10 клипов
    clips_out = {}
    for key, clip in clips_raw.items():
        cam_space, world = make_evaluator(clip, lh_idle_ref)
        frames = clip["frames"]

        rigid_tracks = []
        for sp in rigid_specs:
            if sp["ibm"] is not None:
                mats = [pg.mat_mul(cam_space(sp["node"], f), sp["ibm"]) for f in range(frames)]
            else:
                mats = [cam_space(sp["node"], f) for f in range(frames)]
            rigid_tracks.append(build_track(mats))

        skinned_tracks = []
        for sp in skinned_specs:
            jtracks = []
            for jnode, jibm in zip(sp["jointNodes"], sp["jointIbms"]):
                mats = [pg.mat_mul(cam_space(jnode, f), jibm) for f in range(frames)]
                jtracks.append(build_track(mats))
            skinned_tracks.append(jtracks)

        screen_mats = [pg.mat_mul(cam_space(screen_spec["jointNode"], f), screen_spec["ibm"]) for f in range(frames)]
        screen_track = build_track(screen_mats)

        # Относительное движение камеры внутри клипа (относительно кадра 0 клипа)
        cam0_inv = pw.inv_affine(world(cam_node, 0))
        cam_deltas = [pg.mat_mul(cam0_inv, world(cam_node, f)) for f in range(frames)]
        cam_track = build_track(cam_deltas)

        clips_out[key] = {
            "frames": frames,
            "rigidTracks": rigid_tracks,
            "skinnedJointTracks": skinned_tracks,
            "screenTrack": screen_track,
            "cameraMotion": cam_track,
        }

    out = {
        "version": 2,
        "fps": args.fps,
        "fovY": round(fov_y, 3),
        "rigidParts": [
            {
                "name": sp["name"],
                "texture": sp["texture"],
                "pixel": sp["pixel"],
                "blend": sp["blend"],
                "positions": sp["positions"],
                "normals": sp["normals"],
                "uvs": sp["uvs"],
                "indices": sp["indices"],
            }
            for sp in rigid_specs
        ],
        "skinnedParts": [
            {
                "name": sp["name"],
                "texture": sp["texture"],
                "pixel": sp["pixel"],
                "blend": sp["blend"],
                "positions": sp["positions"],
                "normals": sp["normals"],
                "uvs": sp["uvs"],
                "indices": sp["indices"],
                "joints": sp["joints"],
                "weights": sp["weights"],
                "jointNames": sp["jointNames"],
            }
            for sp in skinned_specs
        ],
        "screenPart": {
            "name": screen_spec["name"],
            "positions": screen_spec["positions"],
            "normals": screen_spec["normals"],
            "uvs": screen_spec["uvs"],
            "indices": screen_spec["indices"],
            "corners": screen_spec["corners"],
        },
        "clips": clips_out,
    }

    with open(OUT_JSON, "w", encoding="utf-8") as f:
        json.dump(out, f, separators=(",", ":"))
    size_kb = os.path.getsize(OUT_JSON) / 1024.0
    print("\nГотово: %s (%.1f КБ)" % (OUT_JSON, size_kb))


if __name__ == "__main__":
    main()
