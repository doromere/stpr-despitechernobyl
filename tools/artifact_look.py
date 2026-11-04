#!/usr/bin/env python3
"""Меняет ВИД артефакта (размер, вращение, свечение, искры, молнии, прозрачность) без Blender и без повторной конвертации модели.
Работает с готовым файлом assets/despitechernobyl/artifact_models/<имя>.json (его делает tools/prepare_artifact_model.py или tools/new_artifact.py).

Запуск из корня репозитория:
  python tools/artifact_look.py porcupine                          показать текущий вид
  python tools/artifact_look.py porcupine --fx glow --fx electric  включить свечение и электрические дуги (вместо прежних эффектов)
  python tools/artifact_look.py porcupine --fx-color 5aa0ff        поменять цвет эффектов (прежние эффекты остаются)
  python tools/artifact_look.py porcupine --fx none                убрать все эффекты
  python tools/artifact_look.py porcupine --scale 0.5 --spin 40    размер в блоках и вращение (градусов в секунду)

Наборы эффектов (--fx, можно несколько):
  glow      мягкий ореол вокруг, свечение на земле, подсветка самой модели
  sparks    искры, что поднимаются от артефакта и гаснут
  electric  электрические дуги вокруг, лёгкий ореол и несколько искр
  ghost     полупрозрачная модель с лёгкой подсветкой
  aura      свечение вместе с искрами
  none      убрать эффекты
Параметры эффектов: --fx-color RRGGBB (цвет), --fx-power 1.5 (сила: 1 обычная, 0.5 слабее, 2 сильнее).
Подсветка самой модели: --fx-emissive 0.1 (0 выключить, 0.3 как в наборе glow, больше ярче; хорошо ослабить, если свечение «забивает» цвет текстуры).
Остальное: --scale, --lift (поднять над землёй), --spin, --bob / --no-bob (покачивание), --glow / --no-glow (модель светится без затенения).
Подробно и с картинками шагов: docs/34-artifact-models-guide.md. Тонкая настройка чисел: прямо в файле модели, блок "fx" (см. гайд).
"""
import argparse
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import prepare_artifact_model as pam  # noqa: E402


def describe(d):
    fx = d.get("fx") or {}
    print("Артефакт %s: %d кадров, размер в мире %g блока (поднят на %g), вращение %g град/с, покачивание %s, модель светится: %s" % (
        d["name"], d.get("frames", 1), d.get("scale", 0.35), d.get("lift", 0.0), d.get("spin", 0.0), "да" if d.get("bob", True) else "нет",
        "да" if d.get("glow") else "нет"))
    if not fx:
        print("  эффектов нет")
        return
    names = {"halo": "ореол", "ground": "свечение на земле", "emissive": "подсветка модели", "sparks": "искры", "arcs": "электрические дуги", "opacity": "прозрачность"}
    print("  эффекты (цвет %s):" % ", ".join("%g" % c for c in fx.get("color", [])))
    for key, title in names.items():
        if key in fx:
            print("    %s: %s" % (title, ", ".join("%s=%s" % kv for kv in fx[key].items())))


def apply(name, args):
    path = os.path.join(pam.MODEL_DIR, name + ".json")
    if not os.path.isfile(path):
        raise pam.Problem("у артефакта %s нет 3D-модели (нет файла %s). Сначала: python tools/new_artifact.py %s --model путь.glb" % (
            name, os.path.relpath(path, pam.ROOT), name))
    with open(path, encoding="utf-8") as f:
        d = json.load(f)
    changed = False
    for key, value in (("scale", args.scale), ("lift", args.lift), ("spin", args.spin)):
        if value is not None:
            d[key] = value
            changed = True
    if args.bob or args.no_bob:
        d["bob"] = bool(args.bob)
        changed = True
    if args.glow or args.no_glow:
        d["glow"] = bool(args.glow)
        changed = True
    if args.fx:
        block = pam.apply_emissive(pam.compose_fx(args.fx, args.fx_color, args.fx_power), args.fx_emissive)
        if block:
            d["fx"] = block
        else:
            d.pop("fx", None)
        changed = True
    elif args.fx_emissive is not None and not args.fx_color and args.fx_power is None:
        block = pam.apply_emissive(d.get("fx") or {}, args.fx_emissive)
        if block:
            d["fx"] = block
        else:
            d.pop("fx", None)
        changed = True
    elif args.fx_color or args.fx_power is not None:
        if not d.get("fx"):
            raise pam.Problem("у артефакта нет эффектов, цвет менять не у чего. Сначала включите их: --fx glow")
        if args.fx_color:
            block = pam.compose_fx(["glow"], args.fx_color, 1.0)
            d["fx"]["color"] = block["color"]
        if args.fx_power is not None:
            raise pam.Problem("--fx-power меняет силу только вместе с наборами: --fx glow --fx-power 1.5")
        changed = True
    return path, d, changed


def main():
    ap = argparse.ArgumentParser(description="Поменять вид артефакта без Blender (подробно: docs/34-artifact-models-guide.md)")
    ap.add_argument("name", help="имя артефакта, например porcupine")
    ap.add_argument("--fx", action="append", default=[], choices=pam.FX_NAMES)
    ap.add_argument("--fx-color", default=None)
    ap.add_argument("--fx-power", type=float, default=None)
    ap.add_argument("--fx-emissive", type=float, default=None)
    ap.add_argument("--scale", type=float, default=None)
    ap.add_argument("--lift", type=float, default=None)
    ap.add_argument("--spin", type=float, default=None)
    ap.add_argument("--bob", action="store_true")
    ap.add_argument("--no-bob", action="store_true")
    ap.add_argument("--glow", action="store_true")
    ap.add_argument("--no-glow", action="store_true")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    if args.fx and args.fx_power is None:
        args.fx_power = 1.0
    try:
        path, d, changed = apply(args.name, args)
    except pam.Problem as e:
        print("ОШИБКА:", e)
        return 1
    describe(d)
    if not changed:
        return 0
    if args.dry_run:
        print("(пробный запуск: файл не меняется)")
        return 0
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(d, f, separators=(",", ":"))
    print("Готово: %s. Перезапустите игру или нажмите F3+T (перезагрузка ресурсов)." % os.path.relpath(path, pam.ROOT))
    return 0


if __name__ == "__main__":
    sys.exit(main())
