#!/usr/bin/env python3
"""
Подготовка 3D-модели артефакта из .glb (glTF 2.0 из Blender) для мода.

Запуск из корня проекта (нужен Pillow один раз: pip install pillow):

    python tools/prepare_artifact_model.py путь/к/модели.glb porcupine

Второй параметр это имя артефакта (как в items.json и artifacts.json: маленькие латинские буквы, цифры и _).

Что делает:
  1. Читает сетки, развёртку, материалы и (если есть) анимацию из .glb.
  2. Подгоняет размер: самая большая сторона модели (по всем кадрам анимации) становится единицей, модель ставится по центру, низ на нулевой высоте.
     Настоящий размер в мире задаётся параметром --scale (в блоках, по умолчанию 0.35: модель с самой большой стороной 35 см).
  3. Анимация (по желанию): запекаются покадровые положения. Поддерживается всё, что умеет Blender при экспорте в glTF:
       - анимация объектов (поворот, перемещение, масштаб, в том числе иерархия объектов);
       - скелет (арматура и веса вершин, до 4 костей на вершину);
       - формы-ключи (Shape Keys), например «дыхание» или пульсация.
     Все эти виды можно смешивать в одной модели. Берётся одна анимация (по имени --anim, иначе первая); она зацикливается.
  4. Записывает assets/despitechernobyl/artifact_models/<имя>.json и текстуры textures/artifact_models/<имя>_N.png.
Повторный запуск перезаписывает файлы. Игра сама подхватит модель: ничего больше править не надо (см. docs/34-artifact-models-guide.md).

Параметры:
  --anim ИМЯ        какую анимацию взять (по умолчанию первая в файле)
  --fps 30          сколько кадров в секунду запекать (больше плавнее, но больше файл)
  --scale 0.35      размер самой большой стороны модели в мире, блоков
  --spin 0          вращение, градусов в секунду (по умолчанию: у статичной модели 25, у анимированной 0)
  --no-bob          не покачивать модель вверх-вниз, когда она лежит на земле
  --glow            рисовать без затенения (светится в темноте, как будто сама излучает свет)
  --lift 0.0        на сколько блоков поднять модель над землёй
  --fit all         по чему подгонять размер: по всем кадрам анимации (all, по умолчанию) или по первому (first)
  --tint 362518     перекрасить текстуру в этот оттенок (рисунок и прозрачность сохраняются); none вернёт цвета из .glb
  --texture путь.png  взять свою текстуру вместо текстуры из .glb (остаётся при повторных запусках)
  --tex-width 512   самая большая ширина текстуры после сжатия
  --dry-run         только показать, что получится
"""
import argparse
import base64
import hashlib
import io
import json
import math
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import prepare_glb as pg  # noqa: E402

ROOT = os.path.dirname(HERE)
MOD = "despitechernobyl"
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", MOD)
MODEL_DIR = os.path.join(ASSETS, "artifact_models")
TEX_DIR = os.path.join(ASSETS, "textures", "artifact_models")
MAX_FRAMES = 240
SOFT_TRIANGLES = 6000
FORMAT = "despitechernobyl-artifact-model"
NORM_MAX = {5120: 127.0, 5121: 255.0, 5122: 32767.0, 5123: 65535.0}


class Problem(Exception):
    pass


# ---------------------------------------------------------------------------------------------------- чтение .glb

def read_accessor(g, idx):
    """Значения акцессора как список кортежей; целые «нормализованные» числа (веса, развёртка) переводятся в 0..1."""
    a = g.js["accessors"][idx]
    if "sparse" in a:
        raise Problem("в модели есть «разреженные» данные (sparse). При экспорте из Blender снимите галочку Shape Keys > Use Sparse Accessor "
                      "(или не используйте её) и экспортируйте заново")
    vals = g.read(idx)
    if a.get("normalized") and a["componentType"] in NORM_MAX:
        m = NORM_MAX[a["componentType"]]
        vals = [tuple(max(-1.0, v / m) for v in t) for t in vals]
    return vals


def mat_from_gltf(flat):
    """glTF хранит матрицу по столбцам; здесь матрица списком строк."""
    return [[flat[c * 4 + r] for c in range(4)] for r in range(4)]


def flat_col_major(m):
    return [m[r][c] for c in range(4) for r in range(4)]


def identity():
    return [[1.0 if i == j else 0.0 for j in range(4)] for i in range(4)]


def node_local(node):
    if "matrix" in node:
        return mat_from_gltf(node["matrix"])
    return pg.trs_matrix(node.get("translation", (0, 0, 0)), node.get("rotation", (0, 0, 0, 1)), node.get("scale", (1, 1, 1)))


class Model:
    """Сцена из .glb: узлы, анимация и расчёт положений в нужный момент времени."""

    def __init__(self, js, blob, anim_name):
        self.js = js
        self.g = pg.Gltf(js, blob)
        self.nodes = js.get("nodes", [])
        self.parent = {}
        for i, n in enumerate(self.nodes):
            for c in n.get("children", []):
                self.parent[c] = i
        self.channels = {}
        self.duration = 0.0
        self.anim_names = [a.get("name", "анимация %d" % k) for k, a in enumerate(js.get("animations", []))]
        self.anim_used = None
        self.warnings = []
        anims = js.get("animations", [])
        if anims:
            pick = 0
            if anim_name:
                if anim_name not in self.anim_names:
                    raise Problem("в файле нет анимации «%s». Есть: %s" % (anim_name, ", ".join(self.anim_names)))
                pick = self.anim_names.index(anim_name)
            self._load_animation(anims[pick])
            self.anim_used = self.anim_names[pick]

    def _load_animation(self, a):
        for ch in a["channels"]:
            tgt = ch["target"]
            if "node" not in tgt:
                continue
            s = a["samplers"][ch["sampler"]]
            ts = [t[0] for t in read_accessor(self.g, s["input"])]
            vs = read_accessor(self.g, s["output"])
            interp = s.get("interpolation", "LINEAR")
            path = tgt["path"]
            cubic = interp == "CUBICSPLINE"
            if path == "weights":
                per_key = len(vs) // max(1, len(ts) * (3 if cubic else 1))
                vs = [tuple(vs[k * per_key + j][0] for j in range(per_key)) for k in range(len(vs) // max(1, per_key))]
            if cubic:
                vs = vs[1::3]  # значения без касательных; между ключами линейно (небольшое упрощение)
                self.warnings.append("в анимации есть кривые Безье (CUBICSPLINE): между ключами они заменены линейными. "
                                     "Чтобы совпадало точно, при экспорте включите Animation > Always Sample Animations")
                interp = "LINEAR"
            if not ts:
                continue
            self.channels[(tgt["node"], path)] = (ts, vs, interp)
            self.duration = max(self.duration, ts[-1])

    def _sample(self, node, path, t, default):
        c = self.channels.get((node, path))
        if c is None:
            return default
        return pg.sample_channel(path, c[0], c[1], c[2], t)

    def local(self, i, t):
        n = self.nodes[i]
        if "matrix" in n:
            return mat_from_gltf(n["matrix"])
        return pg.trs_matrix(self._sample(i, "translation", t, tuple(n.get("translation", (0, 0, 0)))),
                             self._sample(i, "rotation", t, tuple(n.get("rotation", (0, 0, 0, 1)))),
                             self._sample(i, "scale", t, tuple(n.get("scale", (1, 1, 1)))))

    def world_all(self, t):
        cache = {}

        def w(i):
            if i in cache:
                return cache[i]
            m = self.local(i, t)
            if i in self.parent:
                m = pg.mat_mul(w(self.parent[i]), m)
            cache[i] = m
            return m

        for i in range(len(self.nodes)):
            w(i)
        return cache

    def morph_weights(self, node_index, mesh, t):
        n = self.nodes[node_index]
        base = n.get("weights") or mesh.get("weights") or []
        count = len(mesh["primitives"][0].get("targets", []))
        base = list(base) + [0.0] * (count - len(base))
        got = self._sample(node_index, "weights", t, None)
        return list(got) if got is not None else base[:count]

    def scene_nodes(self):
        scene = self.js.get("scenes", [{}])[self.js.get("scene", 0)] if self.js.get("scenes") else {}
        roots = scene.get("nodes") or [i for i in range(len(self.nodes)) if i not in self.parent]
        out = []

        def walk(i):
            out.append(i)
            for c in self.nodes[i].get("children", []):
                walk(c)

        for r in roots:
            walk(r)
        return out


# ---------------------------------------------------------------------------------------------------- части модели

class Part:
    def __init__(self):
        self.node = 0
        self.mesh = None
        self.pos = []
        self.nrm = []
        self.uv = []
        self.idx = []
        self.material = None
        self.skin = None  # {"joints": [узлы], "ibm": [матрицы], "ji": [...], "jw": [...]}
        self.targets = []  # список списков смещений (x, y, z на вершину) для форм-ключей


def smooth_normals(pos, idx):
    acc = [[0.0, 0.0, 0.0] for _ in pos]
    for k in range(0, len(idx), 3):
        a, b, c = idx[k], idx[k + 1], idx[k + 2]
        u = [pos[b][i] - pos[a][i] for i in range(3)]
        v = [pos[c][i] - pos[a][i] for i in range(3)]
        n = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]]
        for vi in (a, b, c):
            for i in range(3):
                acc[vi][i] += n[i]
    out = []
    for n in acc:
        l = math.sqrt(sum(x * x for x in n)) or 1.0
        out.append((n[0] / l, n[1] / l, n[2] / l))
    return out


def collect_parts(model):
    js, g = model.js, model.g
    parts = []
    for ni in model.scene_nodes():
        node = model.nodes[ni]
        if "mesh" not in node:
            continue
        mesh = js["meshes"][node["mesh"]]
        skin = None
        if "skin" in node:
            sk = js["skins"][node["skin"]]
            joints = sk["joints"]
            if "inverseBindMatrices" in sk:
                ibm = [mat_from_gltf(m) for m in read_accessor(g, sk["inverseBindMatrices"])]
            else:
                ibm = [identity() for _ in joints]
            skin = {"joints": joints, "ibm": ibm}
        for prim in mesh["primitives"]:
            if prim.get("mode", 4) != 4:
                model.warnings.append("часть сетки «%s» не из треугольников и пропущена" % mesh.get("name", node.get("name", "?")))
                continue
            at = prim["attributes"]
            if "POSITION" not in at:
                continue
            p = Part()
            p.node = ni
            p.mesh = mesh
            p.pos = read_accessor(g, at["POSITION"])
            p.idx = [i[0] for i in read_accessor(g, prim["indices"])] if "indices" in prim else list(range(len(p.pos)))
            p.uv = read_accessor(g, at["TEXCOORD_0"]) if "TEXCOORD_0" in at else [(0.0, 0.0)] * len(p.pos)
            p.nrm = read_accessor(g, at["NORMAL"]) if "NORMAL" in at else smooth_normals(p.pos, p.idx)
            p.material = prim.get("material")
            if skin and "JOINTS_0" in at and "WEIGHTS_0" in at:
                p.skin = dict(skin)
                p.skin["ji"] = [tuple(int(x) for x in t) for t in read_accessor(g, at["JOINTS_0"])]
                p.skin["jw"] = read_accessor(g, at["WEIGHTS_0"])
            elif skin:
                model.warnings.append("у сетки «%s» есть скелет, но нет весов вершин: кости к ней не применяются" % mesh.get("name", "?"))
            for tg in prim.get("targets", []):
                if "POSITION" in tg:
                    p.targets.append(read_accessor(g, tg["POSITION"]))
                else:
                    p.targets.append([(0.0, 0.0, 0.0)] * len(p.pos))
            parts.append(p)
    return parts


def skin_matrices(model, p, world):
    return [pg.mat_mul(world[j], p.skin["ibm"][k]) for k, j in enumerate(p.skin["joints"])]


def posed_positions(model, p, t, world=None):
    """Положения вершин части в момент t (до нормализации размера)."""
    world = world or model.world_all(t)
    pos = [tuple(v) for v in p.pos]
    if p.targets:
        w = model.morph_weights(p.node, p.mesh, t)
        if any(abs(x) > 1e-9 for x in w):
            out = []
            for vi, v in enumerate(pos):
                x, y, z = v
                for ti, tg in enumerate(p.targets):
                    if ti < len(w) and w[ti]:
                        d = tg[vi]
                        x += d[0] * w[ti]
                        y += d[1] * w[ti]
                        z += d[2] * w[ti]
                out.append((x, y, z))
            pos = out
    if p.skin:
        jm = skin_matrices(model, p, world)
        out = []
        for vi, v in enumerate(pos):
            sx = sy = sz = 0.0
            for k in range(4):
                wt = p.skin["jw"][vi][k]
                if wt:
                    q = pg.apply(jm[p.skin["ji"][vi][k]], v)
                    sx += q[0] * wt
                    sy += q[1] * wt
                    sz += q[2] * wt
            out.append((sx, sy, sz))
        return out
    m = world[p.node]
    return [pg.apply(m, v) for v in pos]


# ---------------------------------------------------------------------------------------------------- текстуры

def image_for_material(model, mat_index):
    """Байты картинки основной текстуры материала или None."""
    js = model.js
    if mat_index is None:
        return None
    mat = js.get("materials", [])[mat_index]
    tex = mat.get("pbrMetallicRoughness", {}).get("baseColorTexture")
    if not tex:
        return None
    src = js["textures"][tex["index"]].get("source")
    if src is None:
        return None
    img = js["images"][src]
    if "bufferView" in img:
        return model.g.image_bytes(src)
    uri = img.get("uri", "")
    if uri.startswith("data:"):
        return base64.b64decode(uri.split(",", 1)[1])
    raise Problem("текстура лежит отдельным файлом (%s). Экспортируйте .glb так, чтобы текстуры были внутри (формат glTF Binary)" % uri)


def recolor(img, tint_hex):
    """Перекрашивает картинку в оттенок tint_hex, сохраняя рисунок: яркость и насыщенность каждой точки пересчитываются так, чтобы средний цвет стал
    заданным (тёмное остаётся тёмным, светлое светлым, серое серым), прозрачность не меняется."""
    import colorsys
    import numpy as np
    from PIL import Image
    if not re.fullmatch(r"[0-9a-fA-F]{6}", tint_hex):
        raise Problem("--tint: шесть символов 0-9 и a-f, например 362518")
    target = tuple(int(tint_hex[i:i + 2], 16) / 255.0 for i in (0, 2, 4))
    th, ts, tv = colorsys.rgb_to_hsv(*target)
    arr = np.asarray(img.convert("RGBA")).astype(np.float32) / 255.0
    rgb, alpha = arr[..., :3], arr[..., 3]
    mx = rgb.max(-1)
    mn = rgb.min(-1)
    sat = np.where(mx > 1e-6, (mx - mn) / np.maximum(mx, 1e-6), 0.0)
    opaque = alpha > 0.5
    if not opaque.any():
        return img
    v_mean = float(mx[opaque].mean()) or 1.0
    s_mean = float(sat[opaque].mean()) or 1.0
    v = np.clip(mx * (tv / v_mean), 0.0, 1.0)
    sv = np.clip(sat * (ts / s_mean), 0.0, 1.0)
    h6 = (th % 1.0) * 6.0
    k = int(h6) % 6
    f = h6 - int(h6)
    p = v * (1.0 - sv)
    q = v * (1.0 - sv * f)
    t = v * (1.0 - sv * (1.0 - f))
    r, g, b = [(v, t, p), (q, v, p), (p, v, t), (p, q, v), (t, p, v), (v, p, q)][k]
    out = np.stack([r, g, b, alpha], axis=-1)
    return Image.fromarray((np.clip(out, 0.0, 1.0) * 255.0 + 0.5).astype(np.uint8), "RGBA")


def make_textures(model, parts, name, tex_width, dry, tint=None, custom=None, keep_custom=False):
    """Возвращает (список имён файлов текстур, номер текстуры для каждого материала). Одинаковые картинки не дублируются. Файлы пишет, если не dry.
    tint: перекрасить текстуры из .glb в этот оттенок; custom: путь к своему PNG вместо текстуры из .glb; keep_custom: оставить уже лежащий свой файл."""
    from PIL import Image
    used = []
    for p in parts:
        if p.material not in used:
            used.append(p.material)
    names = []
    index_of = {}
    if custom is not None or keep_custom:
        # одна текстура на всю модель: свой PNG (новый или уже лежащий в папке текстур)
        fname = "%s_0.png" % name
        if custom is not None:
            img = Image.open(custom).convert("RGBA")
            if img.width > tex_width:
                img = img.resize((tex_width, max(1, round(img.height * tex_width / img.width))), Image.LANCZOS)
            if tint:
                img = recolor(img, tint)
            if not dry:
                os.makedirs(TEX_DIR, exist_ok=True)
                img.save(os.path.join(TEX_DIR, fname), "PNG")
        elif not os.path.isfile(os.path.join(TEX_DIR, fname)):
            raise Problem("в модели отмечена своя текстура, но файла %s нет. Подставьте её: --texture путь.png" % fname)
        for mat in used:
            index_of[mat] = 0
        return ["artifact_models/" + fname], index_of
    seen = {}  # ключ картинки (хэш байтов или цвет) -> номер текстуры
    for mat in used:
        data = image_for_material(model, mat)
        if data is not None:
            key = hashlib.md5(data).hexdigest()
        else:
            color = (1.0, 1.0, 1.0, 1.0)
            if mat is not None:
                color = model.js["materials"][mat].get("pbrMetallicRoughness", {}).get("baseColorFactor", color)
            key = "color%r" % (tuple(color),)
        if key in seen:
            index_of[mat] = seen[key]
            continue
        k = len(names)
        fname = "%s_%d.png" % (name, k)
        if data is not None:
            img = Image.open(io.BytesIO(data)).convert("RGBA")
            if img.width > tex_width:
                img = img.resize((tex_width, max(1, round(img.height * tex_width / img.width))), Image.LANCZOS)
            if tint:
                img = recolor(img, tint)
        else:
            img = Image.new("RGBA", (4, 4), tuple(int(round(max(0.0, min(1.0, c)) * 255)) for c in color))
        if not dry:
            os.makedirs(TEX_DIR, exist_ok=True)
            img.save(os.path.join(TEX_DIR, fname), "PNG")
        names.append("artifact_models/" + fname)
        seen[key] = k
        index_of[mat] = k
    return names, index_of


# ---------------------------------------------------------------------------------------------------- запись

def r(values, digits=5):
    return [round(v, digits) + 0.0 for v in values]


def constant(frames_data, eps=1e-6):
    first = frames_data[0]
    return all(all(abs(a - b) <= eps for a, b in zip(first, f)) for f in frames_data[1:])


def closes_loop(model, parts):
    """Совпадает ли поза в последнем ключе анимации с позой в первом (тогда последний кадр лишний: он повторял бы первый)."""
    a = model.world_all(0.0)
    b = model.world_all(model.duration)
    for i in a:
        for r in range(4):
            for c in range(4):
                if abs(a[i][r][c] - b[i][r][c]) > 1e-4:
                    return False
    for p in parts:
        if p.targets:
            wa = model.morph_weights(p.node, p.mesh, 0.0)
            wb = model.morph_weights(p.node, p.mesh, model.duration)
            if any(abs(x - y) > 1e-4 for x, y in zip(wa, wb)):
                return False
    return True


# ---------------------------------------------------------------------------------------------------- эффекты (красота)

FX_NAMES = ("glow", "sparks", "electric", "ghost", "aura", "none")
FX_COLORS = {"glow": (0.55, 0.75, 1.0), "sparks": (1.0, 0.85, 0.5), "electric": (0.5, 0.7, 1.0), "ghost": (0.6, 0.8, 1.0), "aura": (0.55, 0.85, 1.0)}


def fx_preset(name, p):
    """Готовые наборы эффектов; p это общая сила (1 обычная). Размеры в размерах модели (1 это самая большая сторона модели)."""
    a = lambda v: round(min(1.0, v * p), 3)
    if name == "glow":
        return {"halo": {"size": 2.2, "alpha": a(0.4), "pulse": 0.25, "speed": 0.5},
                "ground": {"size": 2.6, "alpha": a(0.35)},
                "emissive": {"gain": round(0.3 * p, 3), "pulse": 0.3, "speed": 0.5}}
    if name == "sparks":
        return {"sparks": {"count": max(1, int(round(8 * p))), "size": 0.06, "rise": 0.8, "spread": 0.45, "life": 1.5}}
    if name == "electric":
        return {"arcs": {"count": max(1, int(round(3 * p))), "length": 0.6, "period": 0.9, "alpha": 0.9},
                "halo": {"size": 1.6, "alpha": a(0.25), "pulse": 0.5, "speed": 1.3},
                "sparks": {"count": max(1, int(round(4 * p))), "size": 0.04, "rise": 0.5, "spread": 0.35, "life": 0.9}}
    if name == "ghost":
        return {"opacity": {"value": round(max(0.2, 1.0 - 0.35 * p), 3), "pulse": 0.15, "speed": 0.4, "additive": False},
                "emissive": {"gain": round(0.3 * p, 3), "pulse": 0.3, "speed": 0.4}}
    if name == "aura":
        out = fx_preset("glow", p)
        out.update(fx_preset("sparks", p))
        return out
    raise Problem("нет такого набора эффектов «%s». Есть: %s" % (name, ", ".join(FX_NAMES)))


def compose_fx(names, color_hex, power):
    """Складывает наборы эффектов в один блок fx для файла модели. Возвращает None, если наборов нет."""
    if not names:
        return None
    if "none" in names:
        return {}
    block = {}
    for n in names:
        for section, values in fx_preset(n, power).items():
            if section not in block:
                block[section] = dict(values)
            else:  # два набора задали одно и то же: берём сильнее (у прозрачности наоборот, прозрачнее)
                for k, v in values.items():
                    if isinstance(v, bool):
                        block[section][k] = block[section].get(k, False) or v
                    elif k == "value":
                        block[section][k] = min(block[section].get(k, v), v)
                    else:
                        block[section][k] = max(block[section].get(k, v), v)
    if color_hex:
        if not re.fullmatch(r"[0-9a-fA-F]{6}", color_hex):
            raise Problem("--fx-color: шесть символов 0-9 и a-f, например 5aa0ff")
        color = tuple(int(color_hex[i:i + 2], 16) / 255.0 for i in (0, 2, 4))
    else:
        color = FX_COLORS[names[0]]
    block["color"] = [round(c, 3) for c in color]
    return block


def apply_emissive(block, value):
    """Сила подсветки самой модели (число добавляется к её текстуре): 0 выключает, 0.3 как в наборе glow, больше ярче. Меняет блок fx на месте."""
    if value is None:
        return block
    if value < 0:
        raise Problem("--fx-emissive не может быть отрицательным")
    block = dict(block or {})
    if value == 0:
        block.pop("emissive", None)
    else:
        old = block.get("emissive", {})
        block["emissive"] = {"gain": round(value, 3), "pulse": old.get("pulse", 0.3), "speed": old.get("speed", 0.5)}
    return block


def existing_model(name):
    path = os.path.join(MODEL_DIR, name + ".json")
    if os.path.isfile(path):
        try:
            with open(path, encoding="utf-8") as f:
                return json.load(f)
        except (OSError, ValueError):
            return {}
    return {}


def build(args):
    try:
        import PIL  # noqa: F401
    except ImportError:
        raise Problem("нужен Pillow: pip install pillow")
    if not re.fullmatch(r"[a-z][a-z0-9_]*", args.name):
        raise Problem("имя артефакта: маленькие латинские буквы, цифры и _, начинается с буквы (например porcupine)")
    if not os.path.isfile(args.glb):
        raise Problem("не нашёл файл " + args.glb)
    old = existing_model(args.name)  # прежние настройки вида сохраняются, пока вы не задали новые
    args.fps = args.fps if args.fps is not None else 30.0
    scale = args.scale if args.scale is not None else old.get("scale", 0.35)
    lift = args.lift if args.lift is not None else old.get("lift", 0.0)
    if getattr(args, "no_bob", False):
        bob = False
    elif getattr(args, "bob", False):
        bob = True
    else:
        bob = old.get("bob", True)
    if getattr(args, "glow", False):
        glow = True
    elif getattr(args, "no_glow", False):
        glow = False
    else:
        glow = old.get("glow", False)
    tint_arg = getattr(args, "tint", None)
    if tint_arg is None:
        tint = old.get("tint")
    else:
        tint = None if tint_arg.lower() == "none" else tint_arg.lower()
    custom_path = getattr(args, "texture", None)
    if custom_path and not os.path.isfile(custom_path):
        raise Problem("не нашёл файл текстуры " + custom_path)
    keep_custom = bool(old.get("customTexture")) and not custom_path and tint_arg is None
    fx_names = getattr(args, "fx", None) or []
    fx_block = compose_fx(fx_names, getattr(args, "fx_color", None), getattr(args, "fx_power", 1.0) or 1.0)
    if fx_block is None:
        fx_block = old.get("fx")  # наборов не задано: прежние эффекты остаются
    fx_block = apply_emissive(fx_block, getattr(args, "fx_emissive", None))
    js, blob = pg.load_glb(args.glb)
    model = Model(js, blob, args.anim)
    parts = collect_parts(model)
    if not parts:
        raise Problem("в файле нет сеток (мешей). Проверьте, что при экспорте включены Mesh/Geometry")

    triangles = sum(len(p.idx) // 3 for p in parts)
    vertices = sum(len(p.pos) for p in parts)
    if triangles > SOFT_TRIANGLES:
        model.warnings.append("в модели %d треугольников: для артефакта, который лежит в мире десятками, это тяжело. Лучше до %d (в Blender: Decimate)"
                              % (triangles, SOFT_TRIANGLES))

    # --- анимация: сколько кадров
    frames = 1
    loop_note = ""
    if model.channels and model.duration > 0:
        frames = max(1, int(round(model.duration * args.fps)))
        if closes_loop(model, parts):
            loop_note = "последний ключ равен первому, повтор отброшен"
        else:
            frames += 1  # последний ключ другой: он тоже кадр, цикл возвращается от него к первому
            loop_note = "последний ключ отличается от первого, цикл переходит от него к началу"
        if frames > MAX_FRAMES:
            raise Problem("анимация слишком длинная: %d кадров при %g к/с (допустимо до %d). Уменьшите --fps или укоротите анимацию" % (frames, args.fps, MAX_FRAMES))
    times = [f / args.fps for f in range(frames)]

    # --- нормализация размера: по всем кадрам анимации (модель не вылезет за заданный размер и не уйдёт под землю),
    #     или только по первому кадру (--fit first)
    if getattr(args, "fit", "all") == "first" or len(times) == 1:
        fit_times = [0.0]
    else:
        step = max(1, len(times) // 48)
        fit_times = [times[i] for i in range(0, len(times), step)]
    mn = [1e30] * 3
    mx = [-1e30] * 3
    for t in fit_times:
        world_t = model.world_all(t)
        for p in parts:
            for v in posed_positions(model, p, t, world_t):
                for i in range(3):
                    mn[i] = min(mn[i], v[i])
                    mx[i] = max(mx[i], v[i])
    ext = [mx[i] - mn[i] for i in range(3)]
    biggest = max(ext)
    if biggest <= 1e-9:
        raise Problem("у модели нулевой размер")
    s = 1.0 / biggest
    norm = [[s, 0, 0, -(mn[0] + mx[0]) / 2 * s], [0, s, 0, -mn[1] * s], [0, 0, s, -(mn[2] + mx[2]) / 2 * s], [0, 0, 0, 1]]

    # --- запекание
    worlds = [model.world_all(t) for t in times]
    if old.get("customTexture") and not custom_path and tint_arg is not None:
        raise Problem("у этого артефакта своя текстура (--texture): перекрасить её нельзя, перекрасьте свой файл или подставьте новый вместе с --tint")
    tex_names, tex_index = make_textures(model, parts, args.name, args.tex_width, args.dry_run, tint=tint, custom=custom_path, keep_custom=keep_custom)
    parts_json = []
    animated_parts = 0
    for p in parts:
        mat_flags = {}
        if p.material is not None:
            m = js["materials"][p.material]
            mat_flags = {"blend": m.get("alphaMode", "OPAQUE") == "BLEND", "double": bool(m.get("doubleSided", False))}
        d = {"tex": tex_index[p.material], "blend": mat_flags.get("blend", False), "double": mat_flags.get("double", False)}
        d["pos"] = r([c for v in p.pos for c in v], 5)
        d["nrm"] = r([c for v in p.nrm for c in v], 4)
        d["uv"] = r([c for v in p.uv for c in v[:2]], 5)
        d["idx"] = list(p.idx)
        if p.skin:
            n_joints = len(p.skin["joints"])
            ji, jw = [], []
            for vi in range(len(p.pos)):
                pairs = sorted(zip(p.skin["ji"][vi], p.skin["jw"][vi]), key=lambda x: -x[1])[:4]
                total = sum(w for _, w in pairs) or 1.0
                pairs += [(0, 0.0)] * (4 - len(pairs))
                for j, w in pairs:
                    ji.append(int(j))
                    jw.append(round(w / total, 4))
            per_frame = []
            for w_ in worlds:
                jm = skin_matrices(model, p, w_)
                per_frame.append([c for m_ in jm for c in flat_col_major(pg.mat_mul(norm, m_))])
            if constant(per_frame):
                per_frame = per_frame[:1]
            else:
                animated_parts += 1
            d["skin"] = {"n": n_joints, "ji": ji, "jw": jw, "jm": r([c for f in per_frame for c in f], 5)}
        else:
            per_frame = [flat_col_major(pg.mat_mul(norm, w_[p.node])) for w_ in worlds]
            if constant(per_frame):
                per_frame = per_frame[:1]
            else:
                animated_parts += 1
            d["mat"] = r([c for f in per_frame for c in f], 5)
        if p.targets:
            wf = [model.morph_weights(p.node, p.mesh, t) for t in times]
            if constant(wf) and all(abs(x) < 1e-9 for x in wf[0]):
                pass  # формы-ключи не меняются и в нуле: данные не нужны
            else:
                if constant(wf):
                    wf = wf[:1]
                else:
                    animated_parts += 1
                d["morph"] = {"t": len(p.targets), "d": [r([c for v in tg for c in v], 5) for tg in p.targets], "w": r([x for f in wf for x in f], 4)}
        parts_json.append(d)

    animated = animated_parts > 0
    out = {
        "format": FORMAT, "version": 1, "name": args.name,
        "fps": args.fps, "frames": frames if animated else 1,
        "scale": scale, "lift": lift,
        "spin": args.spin if args.spin is not None else (0.0 if animated else 25.0),
        "bob": bob, "glow": bool(glow),
        "size": [round(e * s, 4) for e in ext],
        "textures": tex_names, "parts": parts_json,
    }
    if fx_block:
        out["fx"] = fx_block
    if tint:
        out["tint"] = tint
    if custom_path or keep_custom:
        out["customTexture"] = True
    model.loop_note = loop_note
    model.display_scale = scale
    return model, out, {"triangles": triangles, "vertices": vertices, "parts": len(parts), "animated": animated, "frames": frames,
                        "size": ext, "textures": len(tex_names)}


def main():
    ap = argparse.ArgumentParser(description="3D-модель артефакта из .glb для мода (подробно: docs/34-artifact-models-guide.md)")
    ap.add_argument("glb", help="файл .glb из Blender")
    ap.add_argument("name", help="имя артефакта, например porcupine")
    ap.add_argument("--anim", default=None, help="имя анимации (по умолчанию первая)")
    ap.add_argument("--fps", type=float, default=None)
    ap.add_argument("--scale", type=float, default=None, help="размер самой большой стороны в мире, блоков")
    ap.add_argument("--spin", type=float, default=None, help="вращение, градусов в секунду")
    ap.add_argument("--no-bob", action="store_true")
    ap.add_argument("--bob", action="store_true")
    ap.add_argument("--glow", action="store_true")
    ap.add_argument("--no-glow", action="store_true")
    ap.add_argument("--lift", type=float, default=None)
    ap.add_argument("--fit", choices=("all", "first"), default="all")
    ap.add_argument("--fx", action="append", default=[], choices=FX_NAMES, help="эффекты: glow, sparks, electric, ghost, aura (можно несколько), none убирает")
    ap.add_argument("--fx-color", default=None, help="цвет эффектов, шесть символов, например 5aa0ff")
    ap.add_argument("--fx-power", type=float, default=1.0, help="сила эффектов (1 обычная)")
    ap.add_argument("--fx-emissive", type=float, default=None, help="сила подсветки самой модели: 0 выключить, 0.3 как в наборе glow, больше ярче")
    ap.add_argument("--tint", default=None, help="перекрасить текстуру в оттенок (шесть символов, например 362518); none возвращает цвета из .glb")
    ap.add_argument("--texture", default=None, help="своя текстура PNG вместо текстуры из .glb")
    ap.add_argument("--tex-width", type=int, default=512)
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    try:
        model, out, info = build(args)
    except Problem as e:
        print("ОШИБКА:", e)
        return 1
    print("Модель %s%s:" % (args.name, " (пробный запуск, ничего не пишется)" if args.dry_run else ""))
    print("  частей сетки: %d, вершин: %d, треугольников: %d, текстур: %d" % (info["parts"], info["vertices"], info["triangles"], info["textures"]))
    print("  размер в исходных единицах: %.3f x %.3f x %.3f (после подгонки самая большая сторона = %g блока)" % (info["size"][0], info["size"][1], info["size"][2], model.display_scale))
    if model.anim_names:
        print("  анимации в файле: %s; взята: %s" % (", ".join(model.anim_names), model.anim_used))
    if info["animated"]:
        print("  анимация: %d кадров при %g к/с (%.2f с), зациклена (%s)" % (info["frames"], args.fps, info["frames"] / args.fps, model.loop_note))
    else:
        print("  анимации нет (или она ничего не двигает): модель статичная, будет медленно вращаться")
    for w in dict.fromkeys(model.warnings):
        print("  ВНИМАНИЕ:", w)
    if args.dry_run:
        return 0
    os.makedirs(MODEL_DIR, exist_ok=True)
    path = os.path.join(MODEL_DIR, args.name + ".json")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, separators=(",", ":"))
    # лишние текстуры от прошлых запусков убираем
    keep = {os.path.basename(t) for t in out["textures"]}
    if os.path.isdir(TEX_DIR):
        for fn in os.listdir(TEX_DIR):
            if re.fullmatch(re.escape(args.name) + r"_\d+\.png", fn) and fn not in keep:
                os.remove(os.path.join(TEX_DIR, fn))
    print("  записано: %s (%.0f КБ)" % (os.path.relpath(path, ROOT), os.path.getsize(path) / 1024.0))
    for t in out["textures"]:
        print("  записано: src/main/resources/assets/%s/textures/%s" % (MOD, t))
    print("Готово. Игра подхватит модель при следующем запуске (gradlew runClient).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
