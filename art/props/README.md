# Исходные модели (glb) для блоков и ящиков

Сюда кладём `.glb` с моделью и текстурой, которые превращаем в блоки командой:

    python tools/glb_to_block_model.py art/props/имя_файла.glb имя_блока --blockstate

Подробно: `docs/20-model-editor-and-import.md`. Файлы отсюда в игру напрямую не попадают: игра берёт только результат конвертации
(`src/main/resources/assets/despitechernobyl/models/block/` и `textures/blocks/`).
Папка может лежать где угодно: путь к `.glb` в команде указывается любой.
