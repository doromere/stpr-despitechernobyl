#!/usr/bin/env python3
"""
Удаляет блок-декорацию, созданную командами tools/glb_to_block_model.py --prop или tools/prepare_obj.py.

Запуск из корня проекта:
    python tools/remove_prop.py beton_block1            (удалить)
    python tools/remove_prop.py beton_block1 --dry-run  (только показать, что будет удалено)

Что удаляется: models/block/<имя>.obj и .mtl, textures/blocks/<имя>.png, blockstates/<имя>.json,
запись в props.json и строка названия в обоих lang-файлах. Контейнеры с лутом (ящики) так удалять нельзя:
они описаны в коде (ContainerType и ModBlocks).
Исходный .glb в art/props не трогается.
"""
import argparse
import json
import os
import sys

MOD = "despitechernobyl"
ASSETS = os.path.join("src", "main", "resources", "assets", MOD)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("name")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    name = args.name

    props_path = os.path.join(ASSETS, "props.json")
    data = json.load(open(props_path, encoding="utf-8")) if os.path.exists(props_path) else {"props": []}
    if name not in [p.get("name") for p in data.get("props", [])]:
        print("ОШИБКА: блока-декорации '%s' нет в props.json. Контейнеры с лутом и другие блоки этим скриптом не удаляются." % name)
        sys.exit(1)

    files = [os.path.join(ASSETS, "models", "block", name + ".obj"), os.path.join(ASSETS, "models", "block", name + ".mtl"),
             os.path.join(ASSETS, "textures", "blocks", name + ".png"), os.path.join(ASSETS, "blockstates", name + ".json")]
    for f in files:
        if os.path.exists(f):
            print(("[показать] " if args.dry_run else "удалён: ") + f)
            if not args.dry_run:
                os.remove(f)
    key = "tile.%s.%s.name=" % (MOD, name)
    for fname in ("en_us.lang", "ru_ru.lang"):
        path = os.path.join(ASSETS, "lang", fname)
        if not os.path.exists(path):
            continue
        lines = open(path, encoding="utf-8").read().splitlines()
        kept = [l for l in lines if not l.startswith(key)]
        if len(kept) != len(lines):
            print(("[показать] строка названия в " if args.dry_run else "убрана строка названия в ") + path)
            if not args.dry_run:
                with open(path, "w", encoding="utf-8", newline="\n") as f:
                    f.write("\n".join(kept) + "\n")
    print(("[показать] запись в " if args.dry_run else "убрана запись в ") + props_path)
    if not args.dry_run:
        data["props"] = [p for p in data["props"] if p.get("name") != name]
        with open(props_path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
            f.write("\n")
        print("ГОТОВО. Соберите игру заново: .\\gradlew build")


if __name__ == "__main__":
    main()
