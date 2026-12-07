package ru.despitechernobyl.core.inventory;

/** Значения по умолчанию (баланс подбирается в игре; позже уйдут в настройки). */
public final class InventoryDefaults {

    /** Сетка рюкзака HUD v3 (art/ui/new_invent.png): 8 колонок × 10 строк = 80 клеток, с поддержкой размеров предметов и поворота R. */
    public static final int GRID_WIDTH = 8;
    public static final int GRID_HEIGHT = 10;
    public static final boolean ALLOW_ROTATION = true;
    /** Переносимый вес и выносливость «голого» игрока, без рюкзака. */
    public static final double BASE_CAPACITY = 60.0;
    public static final double BASE_STAMINA = 100.0;

    private InventoryDefaults() {
    }
}
