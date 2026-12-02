---
trigger: glob
globs: "src/**/*.java"
---

# Java — разделение core/ и mc/

## Граница пакетов

- `core/` — чистая Java 8, нет `net.minecraft.*`, нет `net.minecraftforge.*`, нет `org.lwjgl.*`, нет `ru.despitechernobyl.mc.*`.
- `mc/` — тонкий Forge-адаптер; бизнес-логику в `mc/` не дублировать.
- Граница проверяется `CoreIsolationTest` при каждом `.\gradlew.bat --no-daemon test`.

## Кодировка

- Все `.java`-файлы — UTF-8. Настроено в `build.gradle` (`options.encoding = 'UTF-8'`).
- Комментарии в коде — на русском (стиль проекта).

## OpenGL / Forge 1.12.2 — железные правила

1. **glClearColor:** никогда не вызывать `GL11.glClearColor` напрямую. Использовать `GlStateManager`, после использования восстанавливать состояние видеокарты.
2. **HUD-видимость:** в любом новом окне HUD проверять `HudVisibility.isHidden()`, **не** `gameSettings.hideGUI` — последний сбрасывается каждый тик.
3. **Рендер эффектов:** `RenderGameOverlayEvent.Pre` с типом `ALL`.
4. **Рендер рук/ПДА/оружия:** `RenderHandEvent`.
5. **Canvas-экраны:** не копировать шаблон `GuiCanvasScreen` вслепую; спрашивать автора перед изменением геометрии.

## Запуск тестов

```powershell
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-8.0.504.1-hotspot"
.\gradlew.bat --no-daemon test
```
