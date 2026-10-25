# Как добавить контент

## Новый предмет
Самый простой путь: одна команда `python tools/new_item.py ...`, подробности и все поля в [17-adding-items.md](17-adding-items.md). Рецепты верстака: [23-recipes-guide.md](23-recipes-guide.md). Внешний вид, название и описание предмета: [25-item-appearance-guide.md](25-item-appearance-guide.md). Ниже то же самое руками.

1. `mc/init/ModItems.java`: добавьте поле, например
   `public static final Item BATTERY = new ItemBase("battery", Rarity.UNCOMMON);`
   и добавьте его в массив `ALL`.
2. Модель: `assets/despitechernobyl/models/item/battery.json`
   ```json
   { "parent": "item/generated", "textures": { "layer0": "despitechernobyl:items/battery" } }
   ```
3. Текстура 16×16: `assets/despitechernobyl/textures/items/battery.png`
4. Переводы: в `ru_ru.lang` и `en_us.lang`
   `item.despitechernobyl.battery.name=Батарейка`
5. Чтобы он выпадал, добавьте его в нужную таблицу лута (ниже).

## Новый контейнер
1. `core/ContainerType.java`: новая строка (имя, число строк сетки 1..8 при ширине 9, секунды респавна, редкость).
2. `mc/init/ModBlocks.java`: поле блока + добавить в массив `ALL`.
3. Файлы: `blockstates/<имя>.json`, `models/block/<имя>.json`, `models/item/<имя>.json`,
   `textures/blocks/<имя>_top.png`, `<имя>_side.png`, `<имя>_front.png` (по образцу `wooden_crate`; в blockstate скопируйте
   четыре варианта `facing=...`, они разворачивают лицо блока).
4. Переводы: `tile.despitechernobyl.<имя>.name` и `container.despitechernobyl.<имя>`.
5. Таблица лута: `loot_tables/containers/<имя>.json`.

## Таблица лута
```json
{
  "pools": [{
    "rolls": { "min": 1, "max": 3 },
    "entries": [
      { "type": "item", "name": "despitechernobyl:bandage", "weight": 30,
        "functions": [{ "function": "set_count", "count": { "min": 1, "max": 2 } }] },
      { "type": "empty", "weight": 20 }
    ]
  }]
}
```
- `rolls`: сколько раз бросается жребий.
- `weight`: относительный шанс. Шанс = вес / сумма всех весов.
- `empty`: «ничего не выпало».
