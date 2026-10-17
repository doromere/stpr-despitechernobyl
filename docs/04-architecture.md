# Карта кода

Корень: `src/main/java/ru/despitechernobyl/`

Код разделён на две части (линия A, см. [10](10-engine-and-graphics-strategy.md)):

| Часть | Пакет | Что содержит | Зависит от Minecraft |
|---|---|---|---|
| **Ядро** | `core/` | Правила игры: редкости, виды контейнеров, правила респавна | **Нет** |
| **Адаптер** | `mc/` | Блоки, предметы, интерфейсы, рендер, команды, события Forge | Да |

| Путь | Роль |
|---|---|
| `DespiteChernobyl.java` | Точка входа мода |
| `Reference.java` | Константы: modid, версия |
| `core/Rarity.java` | Редкости (без цветов) |
| `core/ContainerType.java` | **Настройки контейнеров**: размер, время респавна |
| `core/RespawnClock.java` | Правила времени респавна (пора ли обновлять) |
| `mc/proxy/` | Разделение клиентского и общего кода. Сюда позже придут HUD и рендер |
| `mc/init/ModItems.java` | Список предметов и их регистрация |
| `mc/init/ModBlocks.java` | Список блоков и предметов-блоков |
| `mc/init/ModCreativeTab.java` | Вкладка в творческом инвентаре |
| `mc/item/` | Классы предметов (`ItemBase`, `ItemFoodBase`) |
| `mc/block/BlockLootContainer.java` | Блок-контейнер (ПКМ открывает лут) |
| `mc/tile/TileEntityLootContainer.java` | Хранилище предметов; вызывает правила из `core` |
| `mc/command/CommandDc.java` | Админская команда `/dc` (info, refill) |
| `core/camera/` | Модель движений головы от первого лица (математика, без Minecraft) |
| `mc/client/camera/CameraHandler.java` | Применяет модель к камере игрока (события Forge, клавиша F7) |
| `mc/config/ModConfig.java`, `mc/client/ClientConfigSync.java` | Клиентские настройки (config/despitechernobyl-client.cfg) |
| `core/inventory/` | **Инвентарь-сетка**: `ItemSpec` (размер, стопка, вес), `InventoryGrid` (размещение, перенос, поворот, слияние) |
| `core/PropDefinition.java` | Правила описания блока-декорации (имя, границы) |
| `mc/block/BlockProp.java` | Блок-декорация с 3D-моделью (OBJ), список в `props.json` |
| `mc/util/RarityTooltip.java` | Цвет и перевод редкости в подсказке |
| `mc/client/ModelHandler.java` | Привязка json-моделей (только клиент) |

Тесты: `src/test/java/ru/despitechernobyl/core/`. Запуск: `gradlew test` (Minecraft не нужен).
Тест `CoreIsolationTest` падает, если в `core` появится импорт Minecraft или Forge.

**Правило границы:** `mc` может использовать `core`, `core` никогда не использует `mc` и Minecraft.
Всё, что можно записать как правило игры без блоков и игроков, кладём в `core` и покрываем тестом.

Ресурсы: `src/main/resources/assets/despitechernobyl/`

| Путь | Что |
|---|---|
| `lang/` | Переводы `ru_ru.lang`, `en_us.lang` |
| `models/item`, `models/block` | Модели |
| `blockstates/` | Какая модель у блока |
| `textures/items`, `textures/blocks` | Текстуры |
| `loot_tables/containers/` | **Таблицы лута** |

## Как работает респавн
Постоянных таймеров нет (это экономит сервер). При открытии контейнера проверяется время:
1. Если контейнер ещё не заполнялся или прошло время респавна, старое содержимое стирается
   и заново бросается таблица лута.
2. Следующий респавн = текущее время мира + время из `ContainerType`.
3. Время хранится в сохранении мира (NBT), перезапуск сервера его не сбрасывает.

Следствие: невзятый лут при респавне пропадает. Это защита от «копилок».
Изменить правило можно в `core/RespawnClock.java` (когда пора обновлять) и в `mc/tile/TileEntityLootContainer.prepareForOpen()` (что делать при обновлении).

## Как работают редкости
Редкость предмета (`Rarity`) задаёт только цвет подписи в подсказке.
Шанс выпадения задаётся **весами в таблицах лута**: чем больше `weight`, тем чаще.

