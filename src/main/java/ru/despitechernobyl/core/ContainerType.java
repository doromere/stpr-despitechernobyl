package ru.despitechernobyl.core;

/**
 * Виды контейнеров с лутом. Каждый вид = имя блока + таблица лута + размер сетки + время респавна.
 * Чтобы добавить новый контейнер, добавь строку сюда, потом блок в mc/init/ModBlocks (см. docs/05).
 * Это правила (ядро): без Minecraft, поэтому покрыто обычными тестами.
 */
public enum ContainerType {
    //            имя блока        строк  респавн (сек)  редкость контейнера
    WOODEN_CRATE("wooden_crate",    3,     600,           Rarity.COMMON),
    METAL_LOCKER("metal_locker",    5,     900,           Rarity.UNCOMMON),
    MILITARY_CRATE("military_crate", 8,   1800,           Rarity.RARE);

    /** Ширина сетки у всех контейнеров одинаковая (как у рюкзака): отличается только высота. */
    public static final int GRID_WIDTH = 9;

    private final String name;
    private final int rows;
    private final int respawnSeconds;
    private final Rarity rarity;

    ContainerType(String name, int rows, int respawnSeconds, Rarity rarity) {
        this.name = name;
        this.rows = rows;
        this.respawnSeconds = respawnSeconds;
        this.rarity = rarity;
    }

    public String getName() {
        return name;
    }

    /** Высота сетки контейнера в клетках. */
    public int getGridHeight() {
        return rows;
    }

    /** Ширина сетки контейнера в клетках (у всех одинаковая). */
    public int getGridWidth() {
        return GRID_WIDTH;
    }

    /** Сколько всего клеток. */
    public int getSize() {
        return GRID_WIDTH * rows;
    }

    public int getRespawnTicks() {
        return respawnSeconds * 20;
    }

    public Rarity getRarity() {
        return rarity;
    }

    /** Путь таблицы лута: assets/despitechernobyl/loot_tables/containers/<name>.json */
    public String getLootTablePath() {
        return "containers/" + name;
    }
}
