# Заметки для Claude Code (читаются в начале каждого сеанса)

## Проект
Despite Chernobyl: мод Minecraft 1.12.2 (Forge 14.23.5.2860, JDK 8) в духе S.T.A.L.K.E.R., цель: отдельная игра уровня STALCRAFT
на движке Minecraft (линия A: прототип на Minecraft с разделённым кодом, решение о смене движка после «вертикального среза»).
Подробности: `README.md`, `docs/` (особенно `01-decisions.md`, `02-roadmap.md`, `07-open-questions.md`).

## Автор и как с ним работать
- Автор пишет по-русски, **новичок в программировании**, делает Blender-модели и анимации, карту и музыку. Отвечать по-русски, просто.
- Окружение автора: Windows, IntelliJ IDEA Community, терминал PowerShell. Команды git давать **по одной**, как отдельные блоки
  (двойная вставка ломала команды). Перед `git push` почти всегда нужен `git pull --no-rebase --no-edit origin <ветка>`.
- Разработка идёт в ветке `claude/ecstatic-rubin-vxwvit` (не создавать PR без просьбы). Автор сам запускает `gradlew build` и `runClient`.
- Обучать попутно: объяснять, как устроен код и почему. Не писать код, когда автор просит «пока ничего не делай».
- Честно разделять: что проверено автоматически, а что только автором в игре. Не заявлять про вид в игре без проверки.

## Решение автора про модели из X-Ray (S.T.A.L.K.E.R.)
Автор решил использовать модели оружия и другие модели с движка X-Ray (экспорт в .glb): это экономит время, модели общедоступны и широко
используются в модах. Риски автор принимает сам. Не уговаривать отказаться и не напоминать об этом в каждом ответе; один раз в серьёзный
момент (публичный запуск, монетизация, раздача сборки) можно коротко напомнить, что общедоступность не равна лицензии.
Рабочее правило: данные таких моделей и текстуры не коммитим в публичный репозиторий (они тяжёлые и чужие), а хранятся локально и
подключаются скриптами (`tools/prepare_weapon_test.py`, папки `weapon_test` в `.gitignore`); если автор скажет иначе, делаем иначе.
Подробности: `docs/19-weapon-test.md`.

## Архитектура (правило границы)
- `src/main/java/ru/despitechernobyl/core/` правила игры **без Minecraft** (тест `CoreIsolationTest` падает при импорте Minecraft/Forge/LWJGL).
- `.../mc/` адаптер Minecraft и Forge (блоки, предметы, GUI, рендер, клиентский код в `mc/client`, настройки в `mc/config`).
- Всё, что можно выразить без блоков и игроков, класть в `core` и покрывать тестами (JUnit 4, `gradlew test`).

## Что уже есть
Контейнеры с лутом и респавном, команда `/dc`, камера от первого лица (F7), 3D-блоки из OBJ (`tools/prepare_obj.py`),
анимация ПДА по P (`tools/prepare_glb.py`, камера из Blender, `/dcpda`), текстуры 32×32 (`tools/gen_placeholder_textures.py`).
Дорожная карта и статус: `docs/02-roadmap.md`. Инвентарь-сетка M1.9 (`docs/14-inventory-ui-design.md`): дизайн утверждён; готовы core (сетка 10×6, экипировка, вес/перегруз),
хранение и сеть (capability, пакеты, `/dc inv`), экран на клавише I по макету автора (`art/ui/`, холст 1920×1080), подбор, выбрасывание,
радиация с уровнями опасности 1..5 и рейтингами защиты (`core/radiation/`, `/dc rad`), эффекты высоких доз (`core/radiation/RadiationEffects`, рендер `RadiationEffectsRenderer`), антирад (применяется из кругового меню, `core/inventory/ItemUse`, `mc/inventory/ItemUseHandler`; модель и анимация применения позже). Панель здоровья и выносливости (`mc/client/hud/StatusHud`, макет `art/ui/hud-status-mockup-v1.png`; патроны пока заглушка), выносливость (`core/stamina/`, `mc/stamina/StaminaHandler`, баланс в `config/despitechernobyl-gameplay.cfg`), урон от заражения с первого уровня (`RadiationDamageHandler`), новые предметы командой `tools/new_item.py` (`docs/17-adding-items.md`, смена текстуры/иконки/описания `docs/25-item-appearance-guide.md`; названия предметов в `items.json`, поля `nameRu`/`nameEn`, `lang` не правим). Окна контейнеров на сетке (`mc/client/container/GuiContainerGrid`, макет `art/ui/container-mockup-v1.png`, хранение сеткой, `mc/container/ContainerSessions`). Быстрое применение: клавиша C и круговое меню (`core/inventory/QuickUse`, `mc/client/quickuse/`, `PacketQuickUse`). Правило смерти (`core/inventory/DeathRule`, `mc/inventory/DeathHandler`, флаг `personal` в items.json, раздел `death` в gameplay.cfg): расходуемое выпадает, личное и надетое остаётся; проверено на выделенном сервере. Поворот предметов (R), половина стопки (ПКМ или Ctrl+ЛКМ), сортировка кнопкой, плавная прокрутка, цвета редкости, описания предметов, выброс на Q. Химия (второе заражение, `core/radiation/ToxicEffects`, `mc/toxic/`, `mc/client/toxic/`, вид зоны `chem`, защита `CHEMICAL`, `/dc tox`, предмет «Антидот»): окно по макету автора, зелёное «таяние» и виньетка, звуки bio_level_*; подробно в `docs/14`. Пси-излучение (третье заражение, `core/radiation/PsiEffects`, `mc/psi/`, `mc/client/psi/`, вид зоны `psi`, защита `PSIONIC`, `/dc psi`, предмет «Пси-блокатор», выносливость до 45%): подробно в `docs/14`. Контейнеры с лутом это 3D-модели из glb (`tools/glb_to_block_model.py`, три ящика), редактор объектов (предмет `model_editor`, `core/props/ObjectTransform`, `TileEntityLootContainer`, `TesrLootContainer`, `GuiModelEditor`, `PacketModelEdit`): размер, поворот в любой угол, наклон, смещение; только творческий режим и операторы; гайд `docs/20-model-editor-and-import.md`. Редактор для декора (`BlockProp`) ещё не подключён. Аномалии: «Воронка» (`core/anomaly/VortexRules`/`VortexCycle`, `mc/anomaly/TileEntityVortex`, втягивание 2.5 с, разряд: игрок 16 урона, мобы гибнут; купол дымки с периодическими импульсами в шейдере (референс-видео автора «Карусель idle/shock»); болты `EntityBolt`, бросок на B; `docs/21-anomalies.md`), а также «Трамплин» (отдельный блок `anomaly_springboard`, `core/anomaly/SpringboardRules`, `mc/anomaly/`, `mc/client/anomaly/`, шейдер искажения воздуха `AnomalyShader`, `docs/21-anomalies.md`): подбрасывает вверх, пыль и листья при срабатывании; звука и артефактов пока нет. Электра (`core/anomaly/ElectraRules`, `mc/anomaly/TileEntityElectra`, `mc/client/anomaly/ElectraArcs`; новый вид защиты `ELECTRIC`, гермокостюм 150; вид по видео-референсу автора «Электра idle/blast»; `docs/21-anomalies.md`). Крафт: ядро (`core/crafting/`: рецепты, чертежи, таймер, списание) и верстак (двойной блок `workbench`, модель из glb на 7 текстур, `docs/22-crafting-design.md`); окно верстака (`mc/client/crafting/GuiWorkbench`, правый клик по верстаку; сервер `mc/crafting/CraftingService`, пакеты 18/19), рецепты в `recipes.json` (правятся без кода, гайд `docs/23-recipes-guide.md`), чертежи изучаются и расходуются (`PlayerRecipes`), простой крафт без верстака на клавише K; сырьё cloth/reagent/electronics и 4 чертежа падают в ящиках; состояние предметов в процентах у брони (`core/inventory/Condition`, `ArmorWear`, `mc/inventory/ArmorWearHandler`, `ItemCondition`; защита пропорциональна состоянию, износ от урона, раздел `wear` в gameplay.cfg, `docs/22`); ремонт на верстаке ремнаборами по классам (`core/crafting/Repair`, 7 предметов `repair_kit_*`: лёгкие/средние/тяжёлые костюмы, пистолеты/автоматы/пулемёты/винтовки; 4 использования по 25%, таймер, вкладка «Ремонт» в `GuiWorkbench`, поля `repairClass`/`repairUses`/`repairSeconds` в items.json); состояние показывается белым текстом в углу ячейки (`drawConditionLabel`); рецепты ремнаборов из 12 материалов-заглушек (брезент, ткани, клеи, швейный набор; обезжириватель, масло, смазка, вишеры, шомпол; таблица в `docs/22`); улучшение брони (вкладки «Улучшение» и «Модификации», `core/crafting/Upgrade`, `core/upgrade/` (правила `UpgradeRules`, расчёты `ArmorStats`), состояние предмета `core/inventory/ItemState` = износ + ступень +0…+10 + модификации, на предметах в мире NBT `DcCondition`/`DcGrade`/`DcMods`; пулестойкость режет урон от стрел и снарядов (`mc/inventory/ArmorUpgradeHandler`), числа в `upgrades.json`, гайд `docs/24-upgrades-guide.md`; наборы улучшения по классам и 7 модификаций с рецептами, шанс срыва до 70% на +10, срыв: ступень −1 и потеря материалов). Дальше: оружие (клавиши 1/2), когда автор доучит анимации.

## Как проверять (в облачной среде)
- Сборка: JDK 8 (в этой среде скачивался Zulu 8), `./gradlew --no-daemon build`, тесты `./gradlew test`.
- Клиент без экрана: Xvfb плюс Mesa; скрипты были в папке scratchpad (не в репозитории), при необходимости пересоздать.
  Полезная ловушка: при потере фокуса окна Minecraft ставит паузу (`pauseOnLostFocus=false`), при `hideGUI` рука не рисуется.
- Не использовать `pkill -f` с текстом, который есть в самой команде: убивает собственную оболочку.

## Известные факты о файле ПДА
В `art/pda/` лежат экспорты glb, PBR-карты (тяжёлые, больше в репозиторий не добавлять) и эталонные кадры Blender в `reference/`.
Руки в glb анимированы на объектах (по стандарту это игнорируется), поза подобрана по эталонам. Подробно: `docs/15-pda-animation-notes.md`.
