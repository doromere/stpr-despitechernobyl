package ru.despitechernobyl.core.inventory;

/** Значения по умолчанию (баланс подбирается в игре; позже уйдут в настройки). */
public final class InventoryDefaults {

    public static final int GRID_WIDTH = 9;
    public static final int GRID_HEIGHT = 12; // всего строк (на экране видно 8, остальное прокручивается)
    public static final boolean ALLOW_ROTATION = false;
    /** Переносимый вес и выносливость «голого» игрока, без рюкзака. */
    public static final double BASE_CAPACITY = 60.0;
    public static final double BASE_STAMINA = 100.0;

    private InventoryDefaults() {
    }
}
