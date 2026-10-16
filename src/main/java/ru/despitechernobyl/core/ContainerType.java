package ru.despitechernobyl.core;

/**
 * Виды контейнеров с лутом. Каждый вид = имя блока + таблица лута + размер + время респавна.
 * Чтобы добавить новый контейнер, добавь строку сюда, потом блок в mc/init/ModBlocks (см. docs/05).
 * Это правила (ядро): без Minecraft, поэтому покрыто обычными тестами.
 */
public enum ContainerType {
    //            имя блока        размер  респавн (сек)  редкость контейнера
    WOODEN_CRATE("wooden_crate",    9,     600,           Rarity.COMMON),
    METAL_LOCKER("metal_locker",   18,     900,           Rarity.UNCOMMON),
    MILITARY_CRATE("military_crate", 27,  1800,           Rarity.RARE);

    private final String name;
    private final int size;
    private final int respawnSeconds;
    private final Rarity rarity;

    ContainerType(String name, int size, int respawnSeconds, Rarity rarity) {
        this.name = name;
        this.size = size;
        this.respawnSeconds = respawnSeconds;
        this.rarity = rarity;
    }

    public String getName() {
        return name;
    }

    /** Кол-во слотов, кратно 9 (так работает ванильный интерфейс сундука). */
    public int getSize() {
        return size;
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
