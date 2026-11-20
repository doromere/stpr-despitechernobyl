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


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    ap = argparse.ArgumentParser(description="Экспорт .blend в .glb с камерой")
    ap.add_argument("source")
    ap.add_argument("out")
    ap.add_argument("--textures-from", default="")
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
    sc = bpy.context.scene
    print("сцена %s, кадры %d..%d, %g к/с, камера %s" % (sc.name, sc.frame_start, sc.frame_end, sc.render.fps / sc.render.fps_base,
                                                     sc.camera.name if sc.camera else "нет"))
    bpy.ops.export_scene.gltf(filepath=os.path.abspath(args.out), export_format="GLB", export_cameras=True,
                              export_lights=False, export_animations=True)
    print("записано %s (%.2f МБ)" % (args.out, os.path.getsize(args.out) / 1e6))


if __name__ == "__main__":
    main()
