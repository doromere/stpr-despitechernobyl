package ru.despitechernobyl.core.inventory;

/**
 * Базовые правила официального личного схрона игрока на базах:
 * работает как эндер-сундук (доступен с любой официальной базы, общий на игрока),
 * вмещает 9×36 клеток (324) и ограничен предельным весом 450 кг.
 * Это правила (ядро): без Minecraft.
 */
public final class StashDefaults {

    /** Ширина сетки личного схрона, клеток (как у рюкзака и остальных контейнеров: 8 колонок). */
    public static final int GRID_WIDTH = 8;
    /** Высота сетки личного схрона по умолчанию (288 клеток, чтобы главным порогом оставался вес). */
    public static final int GRID_ROWS = 36;
    /** Максимальный суммарный вес вещей в официальном схроне, кг. */
    public static final double DEFAULT_MAX_WEIGHT = 450.0;

    private StashDefaults() {
    }

    /** Создаёт пустую сетку личного схрона с заданными строками и пределом веса (кг). */
    public static InventoryGrid createGrid(int rows, double maxWeight) {
        int clampedRows = Math.max(1, Math.min(64, rows));
        double cap = maxWeight > 0.0 ? maxWeight : DEFAULT_MAX_WEIGHT;
        return new InventoryGrid(GRID_WIDTH, clampedRows, InventoryDefaults.ALLOW_ROTATION, cap);
    }

    /** Копирует содержимое существующего схрона под актуальный размер и предел веса (без потери уже лежащих вещей). */
    public static InventoryGrid resizeAndLimit(InventoryGrid current, int rows, double maxWeight) {
        InventoryGrid target = createGrid(rows, maxWeight);
        if (current == null) {
            return target;
        }
        for (PlacedItem item : current.items()) {
            if (!(item.getCount() <= item.getSpec().getMaxStack()
                    && target.placeLoaded(item.getSpec(), item.getCount(), item.getX(), item.getY(), item.isRotated(), item.getState()))) {
                target.addLoaded(item.getSpec(), item.getCount(), item.getState());
            }
        }
        return target;
    }
}
