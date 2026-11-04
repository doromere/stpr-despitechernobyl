#!/usr/bin/env python3
"""Добавляет в мод новый артефакт одной командой: предмет, значок, свойства, места появления и (по желанию) 3D-модель.
Подробный гайд с картинками шагов и частыми ошибками: docs/34-artifact-models-guide.md.

Запуск из корня репозитория (нужен Python 3 и один раз Pillow: pip install pillow):

  python tools/new_artifact.py porcupine --ru "Дикобраз" --en "Porcupine" --effect radiationRemoval=0.15 --effect bleedChance=25 --spawn fuzz=3 --model art/artifacts/porcupine.glb

Что создаётся и правится:
  1. предмет (tools/new_item.py): ModItems.java, items.json, модель предмета, текстура 32x32;
  2. значок в инвентарь: из вашей картинки (--icon) или нарисованный шар вашего цвета (--color), если картинки нет;
  3. запись в assets/despitechernobyl/artifacts.json: свойства (--effect) и где появляется (--spawn);
  4. 3D-модель (tools/prepare_artifact_model.py), если дан --model: модель лежит на земле вместо значка и играет анимацию;
  5. эффекты для красоты (--fx glow|sparks|electric|ghost|aura, --fx-color, --fx-power): свечение, искры, электрические дуги, прозрачность.
Редкость считается из свойств сама. Если артефакт уже есть, повторный запуск обновит только то, что вы указали
(например, только --model, чтобы подменить модель, или только --effect, чтобы поменять свойства).

Свойства (--effect имя=число, плюс полезен, минус вреден; можно несколько раз):
  capacity (кг переносимого веса), stamina (запас выносливости), speed (скорость, %), bulletResist (пулестойкость, %),
  protRadiation, protChemical, protPsionic, protThermal, protElectric (защита, 100 закрывает один уровень опасности),
  regen (здоровье в секунду), radiationRemoval (вывод радиации в секунду), maxHealth (здоровье, 2 это сердце),
  bleedChance (шанс кровотечения, %; плюс вреден; кровотечения в игре пока нет),
  ruptureResist (защита от разрыва, %: меньше урона от ударов мобов вблизи),
  radiation (радиация самого артефакта, плюс вреден: артефакт «фонит»; единица это 0.005 дозы в секунду, то есть 5 это 0.025).
Где появляется (--spawn вид=вес, чем больше вес, тем чаще; можно несколько раз):
  springboard, vortex, whirl, pendulum, electra, plasma, fry, steam, kissel, fuzz, psi_wall, bubble.
"""
import argparse
import colorsys
import hashlib
import json
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "despitechernobyl")
ARTIFACTS_JSON = os.path.join(ASSETS, "artifacts.json")
ITEMS_JSON = os.path.join(ASSETS, "items.json")
MOD = "despitechernobyl"

EFFECT_KEYS = ("capacity", "stamina", "speed", "bulletResist", "protRadiation", "protChemical", "protPsionic", "protThermal", "protElectric",
               "regen", "radiationRemoval", "maxHealth", "bleedChance", "ruptureResist", "radiation")
SPAWN_KINDS = ("springboard", "vortex", "whirl", "pendulum", "electra", "plasma", "fry", "steam", "kissel", "fuzz", "psi_wall", "bubble")


class Problem(Exception):
    pass


def parse_args():
    p = argparse.ArgumentParser(description="Добавить артефакт одной командой (подробно: docs/34-artifact-models-guide.md)",
                                formatter_class=argparse.RawDescriptionHelpFormatter, epilog="Свойства" + __doc__.split("Свойства", 1)[1])
    p.add_argument("name", help="имя артефакта: маленькие латинские буквы, цифры и _, например porcupine")
    p.add_argument("--ru", help="название по-русски (обязательно для нового артефакта)")
    p.add_argument("--en", help="название по-английски (обязательно для нового артефакта)")
    p.add_argument("--desc-ru", default="", help="описание в подсказке по-русски")
    p.add_argument("--desc-en", default="", help="описание в подсказке по-английски")
    p.add_argument("--effect", action="append", default=[], metavar="СВОЙСТВО=ЧИСЛО", help="свойство артефакта (можно несколько раз), например speed=5")
    p.add_argument("--spawn", action="append", default=[], metavar="ВИД=ВЕС", help="где появляется (можно несколько раз), например fuzz=3")
    p.add_argument("--weight", type=float, default=0.4, help="вес в кг (по умолчанию 0.4)")
    p.add_argument("--model", help="3D-модель .glb из Blender (с анимацией или без)")
    p.add_argument("--anim", help="имя анимации в .glb (по умолчанию первая)")
    p.add_argument("--fps", type=float, default=None, help="кадров в секунду при запекании анимации (по умолчанию 30)")
    p.add_argument("--scale", type=float, default=None, help="размер модели в мире, блоков (самая большая сторона; по умолчанию 0.35, при обновлении остаётся прежний)")
    p.add_argument("--spin", type=float, help="вращение модели, градусов в секунду (у статичной по умолчанию 25, у анимированной 0)")
    p.add_argument("--no-bob", action="store_true", help="не покачивать модель над землёй")
    p.add_argument("--bob", action="store_true", help="снова включить покачивание")
    p.add_argument("--glow", action="store_true", help="модель светится (рисуется без затенения)")
    p.add_argument("--no-glow", action="store_true", help="выключить свечение модели без затенения")
    p.add_argument("--lift", type=float, default=None, help="поднять модель над землёй, блоков")
    p.add_argument("--tint", default=None, help="перекрасить текстуру модели в оттенок, шесть символов, например 362518 (none вернёт цвета из .glb)")
    p.add_argument("--texture", default=None, help="своя текстура PNG вместо текстуры из .glb")
    p.add_argument("--fx", action="append", default=[], choices=("glow", "sparks", "electric", "ghost", "aura", "none"),
                   help="эффекты для красоты (можно несколько): glow свечение, sparks искры, electric электрические дуги, ghost прозрачность, aura свечение с искрами, none убрать")
    p.add_argument("--fx-color", default=None, help="цвет эффектов, шесть символов, например 5aa0ff")
    p.add_argument("--fx-emissive", type=float, default=None, help="сила подсветки самой модели: 0 выключить, 0.3 как в наборе glow, больше ярче")
    p.add_argument("--fx-power", type=float, default=None, help="сила эффектов (1 обычная, 0.5 слабее, 2 сильнее)")
    p.add_argument("--icon", help="ваша картинка PNG для значка в инвентаре (лучше квадратная, с прозрачным фоном)")
    p.add_argument("--icon-tint", default=None, help="перекрасить вашу картинку значка (--icon) в оттенок, шесть символов, например 1f2838: рисунок и прозрачность сохраняются")
    p.add_argument("--trim", action="store_true", help="обрезать пустые поля вокруг вашей картинки (--icon)")
    p.add_argument("--color", help="цвет нарисованного значка, если картинки нет: шесть символов, например 7a4cc8")
    p.add_argument("--dry-run", action="store_true", help="только показать, что будет сделано")
    return p.parse_args()


def number(text, what):
    try:
        value = float(text)
    except ValueError:
        raise Problem("%s: «%s» не число" % (what, text))
    if value != value or value in (float("inf"), float("-inf")):
        raise Problem("%s: число должно быть конечным" % what)
    return int(value) if value == int(value) else value


def parse_pairs(items, allowed, what):
    out = {}
    for item in items:
        key, sep, value = item.partition("=")
        if not sep:
            raise Problem("%s пишется так: имя=число (например speed=5), а не «%s»" % (what, item))
        if key not in allowed:
            raise Problem("%s: нет такого имени «%s». Можно: %s" % (what, key, ", ".join(allowed)))
        out[key] = number(value, what + " " + key)
    return out


def check(args):
    if not re.fullmatch(r"[a-z][a-z0-9_]*", args.name):
        raise Problem("имя артефакта: маленькие латинские буквы, цифры и _, начинается с буквы (например porcupine)")
    effects = parse_pairs(args.effect, EFFECT_KEYS, "--effect")
    spawn = parse_pairs(args.spawn, SPAWN_KINDS, "--spawn")
    for kind, w in spawn.items():
        if w <= 0:
            raise Problem("--spawn %s: вес должен быть больше нуля" % kind)
    for k, v in effects.items():
        if v == 0:
            raise Problem("--effect %s: ноль ничего не даёт, уберите это свойство" % k)
    if args.model and not os.path.isfile(args.model):
        raise Problem("не нашёл файл модели " + args.model)
    if args.icon and not os.path.isfile(args.icon):
        raise Problem("не нашёл файл значка " + args.icon)
    if args.icon_tint and not args.icon:
        raise Problem("--icon-tint перекрашивает вашу картинку: добавьте --icon путь.png")
    if args.icon_tint and not re.fullmatch(r"[0-9a-fA-F]{6}", args.icon_tint):
        raise Problem("--icon-tint: шесть символов 0-9 и a-f, например 1f2838")
    if args.color and not re.fullmatch(r"[0-9a-fA-F]{6}", args.color):
        raise Problem("--color: шесть символов 0-9 и a-f, например 7a4cc8")
    if args.weight < 0:
        raise Problem("--weight не может быть отрицательным")
    return effects, spawn


def read_text(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


# ---------------------------------------------------------------------------------------------------- artifacts.json

def inline(obj):
    return "{ " + ", ".join("%s: %s" % (json.dumps(k), json.dumps(v, ensure_ascii=False)) for k, v in obj.items()) + " }"


def format_artifacts(data):
    """Тот же вид, что у файла в репозитории: комментарий построчно, свойства и места появления в одну строку."""
    lines = ["{"]
    sections = []
    if "_comment" in data:
        body = ["  \"_comment\": ["]
        body.append(",\n".join("    " + json.dumps(c, ensure_ascii=False) for c in data["_comment"]))
        body.append("  ]")
        sections.append("\n".join(body))
    cont = ["  \"containers\": {"]
    cont.append(",\n".join("    %s: %s" % (json.dumps(k), json.dumps(v)) for k, v in data.get("containers", {}).items()))
    cont.append("  }")
    sections.append("\n".join(cont))
    arts = []
    for a in data.get("artifacts", []):
        parts = ["      \"id\": " + json.dumps(a["id"])]
        parts.append("      \"effects\": " + inline(a.get("effects", {})))
        parts.append("      \"spawn\": " + inline(a.get("spawn", {})))
        arts.append("    {\n" + ",\n".join(parts) + "\n    }")
    sections.append("  \"artifacts\": [\n" + ",\n".join(arts) + "\n  ]")
    lines.append(",\n".join(sections))
    lines.append("}")
    return "\n".join(lines) + "\n"


def updated_artifacts(raw, full_id, effects, spawn):
    data = json.loads(raw)
    entry = next((a for a in data["artifacts"] if a["id"] == full_id), None)
    if entry is None:
        if not effects:
            raise Problem("у нового артефакта должно быть хотя бы одно свойство: --effect speed=5")
        if not spawn:
            raise Problem("у нового артефакта должно быть хотя бы одно место появления: --spawn fuzz=3")
        data["artifacts"].append({"id": full_id, "effects": effects, "spawn": spawn})
        created = True
    else:
        if effects:
            entry["effects"] = effects
        if spawn:
            entry["spawn"] = spawn
        created = False
    return data, created


# ---------------------------------------------------------------------------------------------------- значок

def make_color(args):
    if args.color:
        c = tuple(int(args.color[i:i + 2], 16) for i in (0, 2, 4))
    else:
        h = int(hashlib.md5(args.name.encode("utf-8")).hexdigest()[:4], 16) / 65535.0
        c = tuple(int(255 * v) for v in colorsys.hsv_to_rgb(h, 0.55, 0.62))
    glow = tuple(min(255, int(v * 0.45 + 150)) for v in c)
    return c, glow


def make_generated_icons(args, tmp_item):
    """Шар нужного цвета: 32x32 во временный файл (для new_item.py) и 128x128 значок для инвентаря (возвращает его картинку)."""
    import gen_artifact_icons as gen
    base, glow = make_color(args)
    gen.ARTIFACTS[args.name] = (base, glow, "ring")
    small = gen.draw(args.name, 32)
    alpha = small.getchannel("A").point(lambda v: 255 if v > 90 else (v * 2 if v > 40 else 0))
    small.putalpha(alpha)
    small.save(tmp_item)
    return gen.draw(args.name, 128)


def run(cmd):
    print("  > " + " ".join(('"%s"' % c if " " in c else c) for c in cmd))
    code = subprocess.call(cmd, cwd=ROOT)
    if code != 0:
        raise Problem("команда завершилась с ошибкой (код %d), см. сообщения выше" % code)


def main():
    args = parse_args()
    try:
        effects, spawn = check(args)
        full_id = "%s:%s" % (MOD, args.name)
        items = json.loads(read_text(ITEMS_JSON))["items"]
        item_exists = any(e.get("id") == full_id for e in items)
        raw = read_text(ARTIFACTS_JSON)
        data, created_entry = updated_artifacts(raw, full_id, effects, spawn)
        if not item_exists and (not args.ru or not args.en):
            raise Problem("для нового артефакта нужны названия: --ru \"Название\" --en \"Name\"")
        look = bool(args.fx or args.fx_color or args.fx_power is not None or args.fx_emissive is not None or args.scale is not None or args.lift is not None or args.spin is not None
                    or args.bob or args.no_bob or args.glow or args.no_glow or args.tint is not None or args.texture)
        if item_exists and not created_entry and not any((args.model, args.icon, effects, spawn, look)):
            raise Problem("артефакт %s уже есть; укажите, что обновить: --model, --icon, --effect, --spawn или вид (--fx, --scale, --glow...)" % args.name)
        if look and not args.model and (created_entry or not os.path.isfile(os.path.join(ASSETS, "artifact_models", args.name + ".json"))):
            raise Problem("вид и эффекты настраиваются у 3D-модели, а у артефакта %s её ещё нет: добавьте --model путь.glb" % args.name)
        if item_exists and created_entry:
            raise Problem("предмет %s уже есть в items.json, но не записан в artifacts.json (это не артефакт). Выберите другое имя" % args.name)
        if not item_exists and not created_entry:
            raise Problem("в artifacts.json уже есть запись %s, но нет предмета: проверьте items.json" % args.name)
        if args.model:
            import prepare_artifact_model as pam
            ns = argparse.Namespace(glb=args.model, name=args.name, anim=args.anim, fps=args.fps, scale=args.scale, spin=args.spin,
                                    no_bob=args.no_bob, bob=args.bob, glow=args.glow, no_glow=args.no_glow, lift=args.lift, tex_width=512, dry_run=True,
                                    fx=args.fx, fx_color=args.fx_color, fx_power=args.fx_power if args.fx_power is not None else 1.0,
                                    fx_emissive=args.fx_emissive, tint=args.tint, texture=args.texture)
            try:
                pam.build(ns)  # пробный разбор модели до любых записей: если с моделью беда, ничего не изменится
            except pam.Problem as e:
                raise Problem("модель: " + str(e))
        new_text = format_artifacts(data)
    except Problem as e:
        print("ОШИБКА:", e)
        return 1

    print("Артефакт %s%s:" % (args.name, " (пробный запуск, ничего не меняется)" if args.dry_run else ""))
    print("  %s" % ("новый предмет и запись в artifacts.json" if created_entry else "обновление существующего артефакта"))
    if effects:
        print("  свойства:", ", ".join("%s=%s" % kv for kv in effects.items()))
    if spawn:
        print("  появляется:", ", ".join("%s (вес %s)" % kv for kv in spawn.items()))
    if args.model:
        print("  3D-модель: %s" % args.model)
    if args.fx:
        print("  эффекты: %s%s" % (", ".join(args.fx), (", цвет " + args.fx_color) if args.fx_color else ""))
    if args.icon:
        print("  значок: ваша картинка %s%s" % (args.icon, (", перекрашена в " + args.icon_tint) if args.icon_tint else ""))
    elif created_entry:
        print("  значок: нарисованный шар (позже замените своим: --icon путь.png)")
    if args.dry_run:
        return 0

    try:
        tmp = None
        generated_gui = None
        if created_entry:
            cmd = [sys.executable, os.path.join(HERE, "new_item.py"), args.name, "--ru", args.ru, "--en", args.en, "--size", "1x1",
                   "--weight", str(args.weight), "--stack", "1", "--slot", "ARTIFACT", "--personal", "no"]
            if args.desc_ru:
                cmd += ["--desc-ru", args.desc_ru]
            if args.desc_en:
                cmd += ["--desc-en", args.desc_en]
            if not args.icon:
                tmp = os.path.join(HERE, "_new_artifact_tmp.png")
                generated_gui = make_generated_icons(args, tmp)
                cmd += ["--texture", tmp]
            run(cmd)
        if args.icon:
            icon_path = args.icon
            icon_tmp = None
            if args.icon_tint:
                import prepare_artifact_model as pam
                from PIL import Image
                icon_tmp = os.path.join(HERE, "_new_artifact_icon_tmp.png")
                pam.recolor(Image.open(args.icon).convert("RGBA"), args.icon_tint).save(icon_tmp, "PNG")
                icon_path = icon_tmp
            cmd = [sys.executable, os.path.join(HERE, "item_texture.py"), args.name, icon_path]
            if args.trim:
                cmd.append("--trim")
            try:
                run(cmd)
            finally:
                if icon_tmp and os.path.exists(icon_tmp):
                    os.remove(icon_tmp)
        if generated_gui is not None:
            icon_dir = os.path.join(ASSETS, "textures", "gui", "icons")
            os.makedirs(icon_dir, exist_ok=True)
            generated_gui.save(os.path.join(icon_dir, args.name + ".png"))
        if tmp and os.path.exists(tmp):
            os.remove(tmp)
        with open(ARTIFACTS_JSON, "w", encoding="utf-8", newline="\n") as f:
            f.write(new_text)
        print("  записано: %s" % os.path.relpath(ARTIFACTS_JSON, ROOT))
        look_flags = []
        if args.scale is not None:
            look_flags += ["--scale", str(args.scale)]
        if args.lift is not None:
            look_flags += ["--lift", str(args.lift)]
        if args.spin is not None:
            look_flags += ["--spin", str(args.spin)]
        for flag, on in (("--no-bob", args.no_bob), ("--bob", args.bob), ("--glow", args.glow), ("--no-glow", args.no_glow)):
            if on:
                look_flags.append(flag)
        for name in args.fx:
            look_flags += ["--fx", name]
        if args.fx_color:
            look_flags += ["--fx-color", args.fx_color]
        if args.fx_power is not None:
            look_flags += ["--fx-power", str(args.fx_power)]
        if args.fx_emissive is not None:
            look_flags += ["--fx-emissive", str(args.fx_emissive)]
        if args.tint is not None:
            look_flags += ["--tint", args.tint]
        if args.texture:
            look_flags += ["--texture", args.texture]
        if args.model:
            cmd = [sys.executable, os.path.join(HERE, "prepare_artifact_model.py"), args.model, args.name] + look_flags
            if args.fps is not None:
                cmd += ["--fps", str(args.fps)]
            if args.anim:
                cmd += ["--anim", args.anim]
            run(cmd)
        elif look_flags:
            if args.tint is not None or args.texture:
                raise Problem("цвет и текстура меняются при конвертации модели: добавьте --model путь.glb (для Пустышки art/artifacts/prusin.glb)")
            run([sys.executable, os.path.join(HERE, "artifact_look.py"), args.name] + look_flags)
    except Problem as e:
        print("ОШИБКА:", e)
        return 1

    print()
    print("Готово. Дальше:")
    print("  1. gradlew build                      (проверка сборки и тестов)")
    print("  2. gradlew runClient и в игре:")
    print("       /dc inv give %s                   (артефакт в сетку инвентаря, для проверки значка и свойств)" % args.name)
    print("       /summon item ~ ~ ~2 {Item:{id:\"%s:%s\",Count:1b},PickupDelay:32767}   (артефакт на земле: тут видна 3D-модель)" % (MOD, args.name))
    print("       /dc artifact                      (список артефактов: свойства, редкость, где появляется)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
