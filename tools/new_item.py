#!/usr/bin/env python3
"""Добавляет в мод новый предмет одной командой: все нужные файлы создаются и правятся сами.
Подробное объяснение каждого шага: docs/17-adding-items.md.

Запуск из корня репозитория (нужен только Python 3, больше ничего ставить не надо):

  python tools/new_item.py battery --ru "Батарейка" --en "Battery" --size 1x1 --weight 0.3 --stack 8 --rarity uncommon

Что создаётся и правится:
  1. mc/init/ModItems.java                  строка с предметом и запись в списке (по маркерам [new_item.py:...])
  2. models/item/<имя>.json                 модель предмета (плоская картинка)
  3. textures/items/<имя>.png               текстура: ваш файл (--texture) или временная заглушка
  4. items.json                             названия, размер в клетках, вес, стопка и прочее
  5. названия (--ru, --en) записываются в items.json: файлы lang править не нужно
  6. loot_tables/containers/<ящик>.json     (по желанию, --loot) чтобы предмет выпадал
Лечащие предметы (--heal), еда (--food) , антирады (--cure) и антидоты (--toxic-cure) и пси-блокаторы (--psi-cure) применяются клавишей C (лечение) и в круговом меню (зажать C).

Потом: gradlew build, в игре /dc inv give <имя>. Свою текстуру можно положить позже на то же место, скрипт повторно запускать не нужно.
Параметр --dry-run показывает, что будет сделано, и ничего не меняет.
"""
import argparse
import json
import os
import re
import shutil
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "despitechernobyl")
MOD_ITEMS = os.path.join(ROOT, "src", "main", "java", "ru", "despitechernobyl", "mc", "init", "ModItems.java")
PLACEHOLDER = os.path.join(ROOT, "tools", "samples", "item_placeholder.png")
MARKER_FIELDS = "// [new_item.py:fields]"
MARKER_ALL = "// [new_item.py:all]"
RARITIES = ("common", "uncommon", "rare", "epic")
SLOTS = ("DETECTOR", "NIGHT_VISION", "KNIFE", "PRIMARY_WEAPON", "SIDEARM", "ARMOR", "BACKPACK", "ARTIFACT_CONTAINER", "GRENADE", "DEVICE", "ARTIFACT")
HAZARDS = ("RADIATION", "CHEMICAL", "PSIONIC", "THERMAL")


class Problem(Exception):
    pass


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def parse_args():
    p = argparse.ArgumentParser(description="Добавить новый предмет в мод (подробно: docs/17-adding-items.md)")
    p.add_argument("id", help="имя предмета: маленькие латинские буквы, цифры и _, например battery")
    p.add_argument("--ru", required=True, help="название по-русски, например \"Батарейка\"")
    p.add_argument("--en", required=True, help="название по-английски, например \"Battery\"")
    p.add_argument("--desc-ru", default="", help="описание в подсказке по-русски (по желанию)")
    p.add_argument("--desc-en", default="", help="описание в подсказке по-английски (по желанию)")
    p.add_argument("--size", default="1x1", help="сколько клеток занимает в инвентаре: ширинаxвысота, например 2x1 (по умолчанию 1x1)")
    p.add_argument("--weight", type=float, default=0.0, help="вес одной штуки в кг (по умолчанию 0)")
    p.add_argument("--stack", type=int, default=1, help="сколько штук помещается в одну клетку-стопку (по умолчанию 1)")
    p.add_argument("--rarity", default="common", choices=RARITIES, help="редкость: common, uncommon, rare, epic")
    p.add_argument("--texture", help="путь к вашему PNG (лучше 32x32 с прозрачным фоном); без него ставится заглушка")
    p.add_argument("--slot", choices=SLOTS, help="если предмет надевается: в какой слот экипировки")
    p.add_argument("--protection", action="append", default=[], metavar="ВИД=РЕЙТИНГ",
                   help="защита, например RADIATION=100 (можно несколько раз); виды: " + ", ".join(HAZARDS))
    p.add_argument("--capacity-bonus", type=float, help="для рюкзаков: сколько кг добавляет к переносимому весу")
    p.add_argument("--stamina-bonus", type=float, help="для рюкзаков: сколько добавляет к запасу выносливости")
    p.add_argument("--cure", type=float, help="если предмет лечит радиацию: на сколько единиц дозы снижает (как антирад)")
    p.add_argument("--toxic-cure", type=float, help="если предмет лечит отравление химией: на сколько единиц дозы снижает (как антидот)")
    p.add_argument("--psi-cure", type=float, help="если предмет лечит пси-излучение: на сколько единиц дозы снижает (как пси-блокатор)")
    p.add_argument("--heal", type=float, help="если предмет лечит здоровье (бинт, аптечка): сколько восстанавливает (20 это всё здоровье, 2 одно сердечко)")
    p.add_argument("--food", type=float, help="если предмет еда: на сколько единиц сытости (всего 20); насыщение берётся 0.6")
    p.add_argument("--personal", choices=("yes", "no"), help="остаётся ли при смерти: yes остаётся (квестовые вещи), no теряется; без параметра надеваемое остаётся, остальное теряется")
    p.add_argument("--use-seconds", type=float, default=2.0, help="сколько секунд длится применение (вместе с --cure, --heal или --food), по умолчанию 2")
    p.add_argument("--loot", default="", help="в какие ящики добавить и с каким весом, например wooden_crate=10,metal_locker=5")
    p.add_argument("--dry-run", action="store_true", help="только показать, что будет сделано")
    return p.parse_args()


def check(args):
    if not re.fullmatch(r"[a-z][a-z0-9_]*", args.id):
        raise Problem("Имя предмета должно состоять из маленьких латинских букв, цифр и _ и начинаться с буквы, например battery")
    m = re.fullmatch(r"(\d+)x(\d+)", args.size.lower())
    if not m or int(m.group(1)) < 1 or int(m.group(2)) < 1:
        raise Problem("--size надо писать так: 2x1 (ширина, потом высота, не меньше 1)")
    if args.weight < 0:
        raise Problem("--weight не может быть отрицательным")
    if args.stack < 1:
        raise Problem("--stack должен быть не меньше 1")
    if args.texture and not os.path.isfile(args.texture):
        raise Problem("Не нашёл файл текстуры: " + args.texture)
    if "\n" in args.ru + args.en or "\r" in args.ru + args.en:
        raise Problem("Названия должны быть в одну строку")
    for item in args.protection:
        kind, _, value = item.partition("=")
        if kind.upper() not in HAZARDS or not re.fullmatch(r"\d+(\.\d+)?", value):
            raise Problem("--protection пишется так: RADIATION=100 (виды: " + ", ".join(HAZARDS) + ")")


def plan(args):
    """Считает новое содержимое всех файлов в памяти. Ничего не пишет: если что-то не так, исключение до первой записи."""
    item_id = args.id
    const = item_id.upper()
    full_id = "despitechernobyl:" + item_id
    files = {}  # путь -> новое текстовое содержимое
    copies = []  # (откуда, куда)

    # 1. ModItems.java
    java = read(MOD_ITEMS)
    if MARKER_FIELDS not in java or MARKER_ALL not in java:
        raise Problem("В ModItems.java нет строк-маркеров [new_item.py:...]. Не удаляйте их: по ним скрипт находит место для вставки.")
    if re.search(r'new ItemBase\("%s"' % re.escape(item_id), java) or re.search(r"\b%s\b" % const, java):
        raise Problem("Предмет %s уже есть в ModItems.java" % item_id)
    if args.slot == "ARTIFACT":
        # артефакт: редкость из свойств в artifacts.json и без склеивания в стопки (помощник artifact в ModItems)
        field = '    public static final Item %s = artifact("%s");\n' % (const, item_id)
    else:
        field = '    public static final Item %s = new ItemBase("%s", Rarity.%s);\n' % (const, item_id, args.rarity.upper())
    java = java.replace("    " + MARKER_FIELDS, field + "    " + MARKER_FIELDS, 1)
    java = java.replace("            " + MARKER_ALL, "            %s,\n            %s" % (const, MARKER_ALL), 1)
    files[MOD_ITEMS] = java

    # 2. модель
    model = os.path.join(ASSETS, "models", "item", item_id + ".json")
    if os.path.exists(model):
        raise Problem("Уже есть файл " + os.path.relpath(model, ROOT))
    files[model] = json.dumps({"parent": "item/generated", "textures": {"layer0": "despitechernobyl:items/" + item_id}}, indent=2) + "\n"

    # 3. текстура
    texture = os.path.join(ASSETS, "textures", "items", item_id + ".png")
    if os.path.exists(texture):
        raise Problem("Уже есть файл " + os.path.relpath(texture, ROOT))
    copies.append((args.texture or PLACEHOLDER, texture))

    # 4. items.json
    items_path = os.path.join(ASSETS, "items.json")
    raw = read(items_path)
    data = json.loads(raw)
    if any(e.get("id") == full_id for e in data["items"]):
        raise Problem("Предмет %s уже есть в items.json" % full_id)
    w, h = (int(x) for x in args.size.lower().split("x"))
    entry = {"id": full_id, "nameRu": args.ru, "nameEn": args.en, "width": w, "height": h, "maxStack": args.stack, "weight": args.weight}
    if args.desc_ru:
        entry["descRu"] = args.desc_ru
    if args.desc_en:
        entry["descEn"] = args.desc_en
    if args.slot:
        entry["slot"] = args.slot
    if args.protection:
        entry["protection"] = {k.upper(): float(v) if "." in v else int(v) for k, _, v in (s.partition("=") for s in args.protection)}
    if args.capacity_bonus:
        entry["capacityBonus"] = args.capacity_bonus
    if args.stamina_bonus:
        entry["staminaBonus"] = args.stamina_bonus
    if args.cure:
        entry["radiationCure"] = args.cure
    if args.toxic_cure:
        entry["toxicCure"] = args.toxic_cure
    if args.psi_cure:
        entry["psiCure"] = args.psi_cure
    if args.heal:
        entry["heal"] = args.heal
    if args.food:
        entry["foodHunger"] = args.food
        entry["foodSaturation"] = 0.6
    if args.personal:
        entry["personal"] = args.personal == "yes"
    if args.cure or args.toxic_cure or args.psi_cure or args.heal or args.food:
        entry["useSeconds"] = args.use_seconds
    data["items"].append(entry)
    files[items_path] = json.dumps(data, indent=2, ensure_ascii=False) + ("\n" if raw.endswith("\n") else "")

    # 5. названия: пишем в items.json (nameRu/nameEn), файлы lang для нового предмета не нужны

    # 6. лут
    for part in [s for s in args.loot.split(",") if s.strip()]:
        crate, _, weight = part.strip().partition("=")
        loot_path = os.path.join(ASSETS, "loot_tables", "containers", crate + ".json")
        if not os.path.isfile(loot_path) or not re.fullmatch(r"\d+", weight or ""):
            raise Problem("--loot пишется так: wooden_crate=10 (ящик и вес выпадения); ящики: wooden_crate, metal_locker, military_crate")
        raw = read(loot_path)
        table = json.loads(raw)
        entries = table["pools"][0]["entries"]
        new_entry = {"type": "item", "name": full_id, "weight": int(weight)}
        pos = len(entries) - 1 if entries and entries[-1].get("type") == "empty" else len(entries)  # «пусто» оставляем последним
        entries.insert(pos, new_entry)
        files[loot_path] = json.dumps(table, indent=2, ensure_ascii=False) + ("\n" if raw.endswith("\n") else "")
    return files, copies


def main():
    args = parse_args()
    try:
        check(args)
        files, copies = plan(args)
    except Problem as e:
        print("ОШИБКА:", e)
        return 1
    rel = lambda p: os.path.relpath(p, ROOT)
    print("Предмет %s%s:" % (args.id, " (пробный запуск, ничего не меняется)" if args.dry_run else ""))
    for path in files:
        print("  правлю/создаю", rel(path))
    for src, dst in copies:
        print("  копирую %s -> %s" % (rel(src) if src.startswith(ROOT) else src, rel(dst)))
    if args.dry_run:
        return 0
    for path, text in files.items():
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(text)
    for src, dst in copies:
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copyfile(src, dst)
    print()
    print("Готово. Дальше:")
    print("  1. gradlew build            (проверка сборки)")
    print("  2. в игре: /dc inv give %s   (выдаст предмет в инвентарь-сетку)" % args.id)
    if not args.texture:
        print("  3. нарисуйте свою текстуру и положите вместо заглушки: src/main/resources/assets/despitechernobyl/textures/items/%s.png" % args.id)
    print("  Размер, вес и стопку можно менять потом прямо в items.json, это без пересборки кода.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
