# Despite Chernobyl (stpr-despitechernobyl)

Мод для Minecraft **1.12.2** (Forge) в духе S.T.A.L.K.E.R.: Чернобыльская Зона Отчуждения,
survival-horror, PvE и PvP, открытый мир. Основной геймплей: поиск лута, крафт, поиск артефактов.

> **Лор.** Масштабный выброс накрыл левый берег ЧЗО. Люди переходят на правый берег,
> где появились новые территории с новыми артефактами и аномалиями.

## Статус

Это **проект в разработке (v0.3.0)**. Он собирается и содержит рабочую основу (MVP), NPC (торговцы, скупщик, техник, учёный, медик), Студию NPC v2, скриптовые сцены, квесты с ветвящимися диалогами и редактором схем, систему кровотечения, полный HUD v3 с автомасштабированием и 60 FPS 3D-ПДА с 6 вкладками, шейдерами и звуками:

| Что есть | Где |
|---|---|
| Сборка Forge 1.12.2 (Gradle) | `build.gradle` |
| 4 редкости (обычный / необычный / редкий / эпический) | `core/Rarity.java` |
| 7 предметов-заглушек для лута | `mc/init/ModItems.java` |
| 3 блока-контейнера (ящик, шкафчик, военный ящик) | `mc/init/ModBlocks.java`, `core/ContainerType.java` |
| Таблицы лута по контейнерам | `src/main/resources/assets/despitechernobyl/loot_tables/containers/` |
| Респавн лута по таймеру | `mc/tile/TileEntityLootContainer.java` |
| Тексты RU + EN | `assets/despitechernobyl/lang/` |

Артефакты, аномалии, крафт, оружие, выброс, радиация, мутанты и NPC в скелет **не входят**:
они идут после MVP (см. [дорожную карту](docs/02-roadmap.md)).

## Документация

| Файл | Про что |
|---|---|
| [docs/00-vision.md](docs/00-vision.md) | Концепт, лор, столпы геймплея |
| [docs/01-decisions.md](docs/01-decisions.md) | Принятые технические решения и почему |
| [docs/02-roadmap.md](docs/02-roadmap.md) | Этапы разработки от MVP до релиза |
| [docs/03-setup-guide.md](docs/03-setup-guide.md) | **Начни отсюда**: установка и первый запуск (пошагово) |
| [docs/35-git-guide.md](docs/35-git-guide.md) | **Как сохранить свои изменения в репозиторий** (git для начинающих, пять команд) |
| [docs/36-blocky-hands.md](docs/36-blocky-hands.md) | Блочные руки: заменить реалистичные руки в .glb на кубики (скрипт) |
| [docs/41-item-animations.md](docs/41-item-animations.md) | Анимации предметов: антирад, аптечка, бинт и антидот готовы (как устроено, как проверено, намотка бинта), порядок для следующих предметов, вопросы автору |
| [docs/40-weapon-workflow-guide.md](docs/40-weapon-workflow-guide.md) | **Как добавить новое оружие: порядок действий** (Blender, экспорт, отправка, что написать, проверка) |
| [docs/42-quests-and-dialog-editor-guide.md](docs/42-quests-and-dialog-editor-guide.md) | **Гайд по схеме диалогов и квестов в игре** (редактор графов `/dc quest editor`, флаги, развилки, экспорт JSON) |
| [docs/43-npc-studio-and-control-panel-guide.md](docs/43-npc-studio-and-control-panel-guide.md) | **Гайд по панели управления NPC (Студия NPC v2)** (внешность, смерть/респавн, броня и 3D-слоты, пресеты, видимость, торговля) |
| [docs/39-blender-in-the-cloud-and-weapon-quality.md](docs/39-blender-in-the-cloud-and-weapon-quality.md) | Blender в облаке (bpy, `tools/blender_preview.py`) и что можно улучшить в качестве оружия |
| [docs/38-weapon-animation-hk416.md](docs/38-weapon-animation-hk416.md) | Как подключали оружие с анимациями (HK416, модель удалена 2026-11-10): что в файле, границы действий, обвесы, как устроено, таблица настроек |
| [docs/17-adding-items.md](docs/17-adding-items.md) | Как создать свой предмет |
| [docs/25-item-appearance-guide.md](docs/25-item-appearance-guide.md) | Как сменить текстуру, иконку и описание предмета |
| [docs/23-recipes-guide.md](docs/23-recipes-guide.md) | Как добавлять крафты (рецепты) |
| [docs/34-artifact-models-guide.md](docs/34-artifact-models-guide.md) | Как добавить свой артефакт (модель, анимация, эффекты) |
| [docs/04-architecture.md](docs/04-architecture.md) | Карта кода: что где лежит |
| [docs/05-how-to-add-content.md](docs/05-how-to-add-content.md) | Как добавить предмет, контейнер, таблицу лута |
| [docs/06-assets-pipeline.md](docs/06-assets-pipeline.md) | Blender, модели, текстуры, заглушки |
| [docs/07-open-questions.md](docs/07-open-questions.md) | Решённое и открытые вопросы |
| [docs/08-hosting-and-scaling.md](docs/08-hosting-and-scaling.md) | Хостинг и рост до 1000+ онлайна |
| [docs/09-gameplay-rules.md](docs/09-gameplay-rules.md) | Смерть, экономика, карта |
| [docs/10-engine-and-graphics-strategy.md](docs/10-engine-and-graphics-strategy.md) | Амбиция «отдельная игра», движок и графика |
| [docs/18-art-production-plan.md](docs/18-art-production-plan.md) | План анимаций оружия, моделей, брони и персонажа, оценка времени |
| [docs/15-pda-animation-notes.md](docs/15-pda-animation-notes.md) | Анимация ПДА: разбор файла и что доработать |
| [docs/14-inventory-ui-design.md](docs/14-inventory-ui-design.md) | Дизайн: инвентарь-сетка и свой интерфейс (черновик) |
| [docs/13-3d-models-guide.md](docs/13-3d-models-guide.md) | 3D-модели из Blender (OBJ) в игру |
| [docs/12-textures-guide.md](docs/12-textures-guide.md) | Текстуры: как делать и менять |
| [docs/11-camera-module.md](docs/11-camera-module.md) | Экспериментальный модуль: реалистичная камера от первого лица |

## Быстрый старт

Нужны JDK 8 и Gradle (идёт в проекте). Подробно: [docs/03-setup-guide.md](docs/03-setup-guide.md).

```
gradlew test         # тесты ядра (без Minecraft)
gradlew build        # собрать мод -> build/libs/despitechernobyl-0.3.0.jar
gradlew runClient    # запустить Minecraft с модом
gradlew runServer    # запустить тестовый сервер
```
