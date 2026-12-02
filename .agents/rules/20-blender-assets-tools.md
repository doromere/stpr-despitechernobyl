---
trigger: glob
globs: "tools/**/*.py, art/**/*.json, art/**/*.anim.json"
---

# Blender → GLB и Python-инструменты

## Пайплайн ассетов

| Скрипт | Назначение |
|---|---|
| `tools/blend_to_glb.py` | Конвертация .blend → .glb (модификаторы, UV) |
| `tools/prepare_item_anim.py` | Анимации предметов из `.anim.json` → `item_anims/` |
| `tools/prepare_weapon.py` | Оружейный пайплайн |
| `tools/prepare_artifact_model.py` | Артефакты |
| `tools/check_glb.py` | Валидация .glb (кости, материалы) |
| `tools/new_artifact.py` | Новый артефакт с нуля |
| `tools/new_item.py` | Новый предмет |

## Уроки Blender → GLB (выстраданные)

1. **Модификаторы Build и Auto Smooth** — применять перед экспортом; если забыть, кости/форма поедут.
2. **Скрытые объекты** — Blender экспортирует скрытые объекты если не выставить галочку. Перед экспортом проверять через `tools/check_glb.py --info`.
3. **dcReveal** — маска видимости аномалии; не удалять из `.blend`.
4. **НЕ импортировать .glb обратно в Blender для проверки костей** — лучше `check_glb.py --info`.
5. **`--base-color-only`** — флаг для экспорта без PBR-карт (быстро, для тестов в игре).
6. **Большие .blend > 50 МБ** — никогда не класть в `git add`. Скрипты запускаются автором локально.

## Python-тесты

```powershell
uv run python -m unittest discover -s tools -p "test_*.py"
```

Тест `test_blocky_hands.py` проверяет `blocky_hands.py` на синтетической модели. На реальном .glb автора не запускался.

## Git-защита для ассетов

- В `git add` — только конкретные файлы из спеки задачи.
- Никогда: `*.blend`, `*.blend1`, `*.glb > 10 МБ`, `*.ogg`, `*.dds`.
