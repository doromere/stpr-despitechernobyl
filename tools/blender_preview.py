#!/usr/bin/env python3
"""
Снимок сцены из Blender без Blender на компьютере: открывает .blend или .glb через модуль bpy и рисует картинку.
Нужен для облачной среды, где нет программы Blender (у автора она есть, ему этот скрипт не нужен).

Установка один раз (около 400 МБ, у вас в PowerShell тоже можно, нужен Python 3.13; версия bpy должна совпадать с вашим Blender, у вас 5.2):
    python -m venv bpyenv
    bpyenv/bin/pip install bpy              (в Windows: bpyenv\\Scripts\\pip install bpy)

Запуск (в облаке без экрана через xvfb-run, программная графика, один кадр около минуты):
    LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1280x720x24" bpyenv/bin/python -I tools/blender_preview.py \
        art/weapons/HK416_MODEL_animation.glb out.png --frame 100 --hide Character,"2nd Layer",Steve_Hat

Параметры: путь к .blend или .glb, куда сохранить .png, --frame (кадр, по умолчанию 1), --camera (имя камеры, по умолчанию первая),
--hide (имена объектов через запятую, не рисовать; можно начало имени с *), --size 1280x720, --samples 16,
--sun 4 (сила солнца для .glb без света; 0: без добавочного света), --info (только описать сцену: объекты, материалы, маркеры, камеры, без картинки),
--save-blend файл.blend (сохранить сцену как .blend, например после импорта .glb).
"""
import argparse
import math
import os
import sys

try:
    import bpy
except ImportError:
    sys.exit("ОШИБКА: нет модуля bpy: pip install bpy (см. начало файла)")


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    ap = argparse.ArgumentParser(description="Снимок сцены из .blend или .glb через bpy")
    ap.add_argument("source")
    ap.add_argument("out", nargs="?", default="")
    ap.add_argument("--frame", type=int, default=1)
    ap.add_argument("--camera", default="")
    ap.add_argument("--hide", default="")
    ap.add_argument("--size", default="1280x720")
    ap.add_argument("--samples", type=int, default=16)
    ap.add_argument("--sun", type=float, default=4.0)
    ap.add_argument("--info", action="store_true")
    ap.add_argument("--save-blend", default="")
    args = ap.parse_args(argv)

    src = os.path.abspath(args.source)
    low = src.lower()
    if low.endswith(".blend"):
        bpy.ops.wm.open_mainfile(filepath=src)
    elif low.endswith((".glb", ".gltf")):
        bpy.ops.wm.read_factory_settings(use_empty=True)
        bpy.ops.import_scene.gltf(filepath=src)
    else:
        sys.exit("ОШИБКА: нужен .blend или .glb")
    sc = bpy.context.scene

    if args.info:
        print("сцена %s, кадры %d..%d, %g к/с" % (sc.name, sc.frame_start, sc.frame_end, sc.render.fps))
        print("объектов: %d, материалов: %d, камер: %d" % (len(bpy.data.objects), len(bpy.data.materials), len(bpy.data.cameras)))
        print("маркеры времени:", [(m.name, m.frame) for m in sc.timeline_markers])
        print("действия (анимации):", [(a.name, tuple(int(x) for x in a.frame_range)) for a in bpy.data.actions])
        for m in bpy.data.materials:
            nodes = [n.bl_idname.replace("ShaderNode", "") for n in m.node_tree.nodes] if m.use_nodes and m.node_tree else []
            print("  материал %-40s узлы: %s" % (m.name, ",".join(sorted(set(nodes)))))
        for o in bpy.data.objects:
            extra = {k: o[k] for k in o.keys() if not k.startswith("_")}
            print("  объект %-30s %-8s ограничения: %d, модификаторы: %d, свои свойства: %s" % (
                o.name, o.type, len(o.constraints), len(getattr(o, "modifiers", [])), extra))
        return

    if not args.out:
        sys.exit("ОШИБКА: укажите, куда сохранить картинку")
    hide = [h.strip() for h in args.hide.split(",") if h.strip()]
    for o in bpy.data.objects:
        for h in hide:
            if o.name == h or (h.endswith("*") and o.name.startswith(h[:-1])):
                o.hide_render = True
                o.hide_viewport = True
    cams = [o for o in bpy.data.objects if o.type == "CAMERA"]
    if args.camera:
        cams = [o for o in cams if o.name == args.camera]
    if not cams:
        sys.exit("ОШИБКА: в сцене нет такой камеры")
    sc.camera = cams[0]
    sc.frame_set(args.frame)
    if low.endswith((".glb", ".gltf")):
        w = bpy.data.worlds.new("w")
        sc.world = w
        w.use_nodes = True
        bg = w.node_tree.nodes["Background"]
        bg.inputs[0].default_value = (0.45, 0.62, 0.95, 1)
        bg.inputs[1].default_value = 1.0
        if args.sun > 0:
            sun = bpy.data.lights.new("sun", "SUN")
            sun.energy = args.sun
            so = bpy.data.objects.new("sun", sun)
            sc.collection.objects.link(so)
            so.rotation_euler = (math.radians(50), 0, math.radians(30))
    sc.render.engine = "BLENDER_EEVEE"
    sc.render.resolution_x, sc.render.resolution_y = (int(v) for v in args.size.split("x"))
    sc.render.resolution_percentage = 100
    sc.render.filepath = os.path.abspath(args.out)
    try:
        sc.eevee.taa_render_samples = args.samples
    except AttributeError:
        pass
    if args.save_blend:
        bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args.save_blend))
    bpy.ops.render.render(write_still=True)
    print("записано", sc.render.filepath)


if __name__ == "__main__":
    main()
