package ru.despitechernobyl.core;

/**
 * Редкость предмета. Это правила игры (ядро), здесь нет ничего от Minecraft.
 * Цвет подписи и перевод находятся в адаптере: mc/util/RarityTooltip.
 * Шансы выпадения задаются весами в таблицах лута (assets/despitechernobyl/loot_tables).
 */
public enum Rarity {
    COMMON("common"),
    UNCOMMON("uncommon"),
    RARE("rare"),
    EPIC("epic");

    private final String key;

    Rarity(String key) {
        this.key = key;
    }

    public String getKey() {
        return key;
    }
}
