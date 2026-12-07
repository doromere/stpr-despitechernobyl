# Despite Chernobyl — правила для агентов Antigravity

## Проект
Мод `Despite Chernobyl` (v0.3.0), Minecraft 1.12.2, Forge 14.23.5.2860.  
Цель — S.T.A.L.K.E.R.-атмосфера в Minecraft; ядро `core/` написано так, чтобы его можно было перенести на другой движок (Стратегия A, `docs/10-engine-and-graphics-strategy.md`).  
Ветка разработки: `claude/ecstatic-rubin-vxwvit`.

---

## Автор и стиль общения
- Автор — художник (Blender, карты, музыка), **новичок в программировании**.
- Отвечать **по-русски, просто**, объяснять устройство кода и «зачем» по ходу работы.
- Команды `git` давать **по одной** в отдельном блоке — двойная вставка ломала PowerShell.
- Когда автор говорит «пока ничего не делай» — только анализ, никаких правок.

---

## Сборка на этом ПК (Windows, PowerShell)

Всегда использовать **JDK 8** (не JDK 17 — она для Stream-Tube-Android!):

```powershell
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-8.0.504.1-hotspot"
.\gradlew.bat --no-daemon test
.\gradlew.bat --no-daemon build
```

Python-тесты инструментов:
```powershell
uv run python -m unittest discover -s tools -p "test_*.py"
```

---

## Архитектурный закон (строгий)

| Пакет | Что живёт | Что ЗАПРЕЩЕНО |
|---|---|---|
| `src/.../core/` | Вся логика: аномалии, ПДА, инвентарь, арtefакты, анимации, тайминги, математика | `net.minecraft.*`, `net.minecraftforge.*`, `org.lwjgl.*`, `ru.despitechernobyl.mc.*` |
| `src/.../mc/` | Forge-адаптер: блоки, предметы, capabilities, пакеты, рендер OpenGL, HUD, команды | Бизнес-логика без Forge |

Граница проверяется автоматически: `CoreIsolationTest` → `.\gradlew.bat --no-daemon test`.  
Всё, что можно выразить без блоков/игроков/GL — в `core/` с JUnit 4-тестами.

---

## Правила OpenGL / Forge 1.12.2 (выстраданные)

- **Никогда** не вызывать `GL11.glClearColor` напрямую — только через `GlStateManager`, после использования восстанавливать состояние видеокарты.
- Новые окна HUD проверяют `HudVisibility.isHidden()`, **не** `gameSettings.hideGUI` (он сбрасывается каждый тик).
- Эффекты рисовать в `RenderGameOverlayEvent.Pre` (`ALL`).
- Руку, оружие и ПДА рисовать через `RenderHandEvent`.
- Новые canvas-экраны: **не копировать** макет `GuiCanvasScreen` вслепую — спросить автора. Все экраны HUD v3 используют общую палитру `HudV3Draw` (`C_BG = 0xE01E1E1E`, `C_EDGE = 0xE1727272`, `UI_SCALE = 1.22`) и иконки предметов из `textures/gui/icons/`.
- После `gradlew build` напоминать автору **перезапустить `runClient`**, если игра была открыта во время сборки (иначе `LaunchClassLoader` может словить `NoClassDefFoundError` на незагруженных классах).

---

## Защита Git (критично!)

**СТРОГО ЗАПРЕЩЕНО:**
- `git add -A` или `git add .` — никогда
- Коммитить файлы `*.blend`, `*.blend1`, `*.glb > 10 МБ`, `*.jar` из `run/mods/`
- `git push` без явной просьбы автора

**Правило коммита:** добавлять в `git add` только явно перечисленные в спеке файлы.  
Перед `git push` почти всегда нужен `git pull --no-rebase --no-edit origin <ветка>`.

---

## Что проверено автоматически, что — только автором в игре

| Автоматически (`gradlew test`, `gradlew build`) | Только автор (`runClient`, в игре) |
|---|---|
| Логика `core/`, JUnit-тесты | FPS, визуальный полиш, ощущение |
| Python-тесты `tools/test_*.py` | Анимации в движении, звук |
| Компиляция и сборка `.jar` | Шейдеры, блики, нормали |

Команды проверки в игре: `/dchud preview [on|off|crit]`, `/dchud scale <число>`, `/dc quest editor`, `/dc npc edit`, `/dc scene editor`, `/dc bleed`, `/dcanim`, `/dcwpn`, `/dcrad`, **`Alt + F3`** для FPS (чистые `F1–F5` заняты быстрыми слотами, ваниль работает с `Alt`).

---

## Paused / On Hold (не трогать без явного решения автора)

- **M5 — оружие:** основы оружия пока не делаем (решение 2026-11-09).
- **M1.14 — pixelation fix:** в очереди, зависит от шейдера.
- **Эмиссия (emission):** рефакторинг запланирован позже.
- Команда «заполни область» исключена из дорожной карты.

---

## Обязательное интервью перед новой механикой

Перед проектированием или кодированием **любой новой механики** (или крупного рефакторинга) — провести опрос с автором: правила, баланс, ожидания по UI. Дождаться явного «ок» перед написанием кода.

---

## Где искать детали

| Тема | Файл |
|---|---|
| Хроника решений, специфика рендера, память проекта | `CLAUDE.md` |
| Дорожная карта M0–M10 | `docs/02-roadmap.md` |
| Карта пакетов | `docs/04-architecture.md` |
| Открытые вопросы | `docs/07-open-questions.md` |
| Git-гайд для автора | `docs/35-git-guide.md` |
| Гайд по редактору диалогов, квестов и сцен | `docs/42-quests-and-dialog-editor-guide.md` |
| Анимации предметов | `docs/41-item-animations.md` |
| Оружейный пайплайн | `docs/40-weapon-workflow-guide.md` |
| Blender → GLB | `docs/27-glb-check-and-blender-export.md` |
| План и разбор Gunslinger → плавные 60 FPS анимации ПДА и оружия в Blender MCP | `docs/43-animation-study-gunslinger.md` |
