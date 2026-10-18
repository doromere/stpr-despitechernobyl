#!/usr/bin/env python3
"""Делает из вашей большой картинки две готовые текстуры предмета: маленькую для игры и гладкую иконку для инвентаря.

Запуск из корня репозитория (нужен Pillow один раз: pip install pillow):

  python tools/item_texture.py ballon C:\\art\\bidon_text.png

Что получится (предмет ballon уже должен быть создан командой tools/new_item.py):
  textures/items/ballon.png        32x32     предмет в руке и на земле (заменяет заглушку с «?»)
  textures/gui/icons/ballon.png    256x256   иконка в экране инвентаря (гладкая, заменяет текстуру в инвентаре)

Картинка может быть любого размера (хоть 1024x1024). Прямоугольную скрипт дополнит прозрачными полями до квадрата.
Фон должен быть прозрачным: если у картинки сплошной фон (например, белый), он останется в игре белым квадратом.

Параметры: --icon-size (по умолчанию 256), --item-size (по умолчанию 32), --trim (обрезать пустые прозрачные поля,
чтобы предмет заполнял картинку), --no-icon (сделать только маленькую текстуру), --dry-run (только показать).
"""
import argparse
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "despitechernobyl")


def main():
    p = argparse.ArgumentParser(description="Сделать текстуру и иконку предмета из вашей картинки")
    p.add_argument("id", help="имя предмета (как в new_item.py), например ballon")
    p.add_argument("source", help="путь к вашей картинке PNG")
    p.add_argument("--icon-size", type=int, default=256, help="размер иконки для инвентаря, пикселей (по умолчанию 256)")
    p.add_argument("--item-size", type=int, default=32, help="размер текстуры предмета, пикселей (по умолчанию 32)")
    p.add_argument("--trim", action="store_true", help="обрезать пустые прозрачные поля по краям")
    p.add_argument("--no-icon", action="store_true", help="не делать иконку для инвентаря")
    p.add_argument("--dry-run", action="store_true", help="только показать, что будет сделано")
    args = p.parse_args()

    try:
        from PIL import Image
    except ImportError:
        print("ОШИБКА: не установлен Pillow. Выполните один раз:  pip install pillow")
        return 1
    if not os.path.isfile(args.source):
        print("ОШИБКА: не нашёл файл " + args.source)
        return 1
    with open(os.path.join(ASSETS, "items.json"), encoding="utf-8") as f:
        known = [e.get("id") for e in json.load(f)["items"]]
    if "despitechernobyl:" + args.id not in known:
        print("ОШИБКА: предмета %s нет в items.json. Сначала создайте его командой tools/new_item.py." % args.id)
        return 1
    if not (8 <= args.item_size <= 128 and 32 <= args.icon_size <= 1024):
        print("ОШИБКА: размеры вне разумных пределов (текстура предмета 8..128, иконка 32..1024)")
        return 1

    img = Image.open(args.source).convert("RGBA")
    alpha = img.split()[3]
    notes = []
    if alpha.getextrema() == (255, 255):
        notes.append("У картинки нет прозрачности: фон останется сплошным квадратом. Лучше сохранить PNG с прозрачным фоном.")
    if args.trim:
        box = alpha.getbbox()
        if box:
            img = img.crop(box)
    if img.width != img.height:
        side = max(img.size)
        square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
        square.paste(img, ((side - img.width) // 2, (side - img.height) // 2))
        img = square
        notes.append("Картинка была не квадратной: добавил прозрачные поля до квадрата %dx%d." % (side, side))

    item_path = os.path.join(ASSETS, "textures", "items", args.id + ".png")
    icon_path = os.path.join(ASSETS, "textures", "gui", "icons", args.id + ".png")
    jobs = [(item_path, args.item_size)]
    if not args.no_icon:
        jobs.append((icon_path, args.icon_size))

    print("Источник: %s (%dx%d после подготовки)" % (args.source, img.width, img.height))
    for path, size in jobs:
        print("  %s -> %s (%dx%d)" % ("создаю" if not os.path.exists(path) else "заменяю", os.path.relpath(path, ROOT), size, size))
    for n in notes:
        print("  Внимание:", n)
    if args.dry_run:
        return 0
    for path, size in jobs:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        # сначала уменьшаем в 2 раза шагами не нужно: LANCZOS даёт хороший результат и для сильного уменьшения
        img.resize((size, size), Image.LANCZOS).save(path, optimize=True)
    print("Готово. Перезапустите игру (gradlew runClient) и посмотрите предмет: /dc inv give %s" % args.id)
    return 0


if __name__ == "__main__":
    sys.exit(main())
