package ru.despitechernobyl.util;

import net.minecraft.util.text.TextFormatting;

/**
 * Редкость предмета. Влияет на цвет подписи в подсказке.
 * Шансы выпадения задаются не здесь, а в таблицах лута (assets/despitechernobyl/loot_tables).
 */
public enum Rarity {
    COMMON("common", TextFormatting.GRAY),
    UNCOMMON("uncommon", TextFormatting.GREEN),
    RARE("rare", TextFormatting.AQUA),
    EPIC("epic", TextFormatting.LIGHT_PURPLE);

    private final String key;
    private final TextFormatting color;

    Rarity(String key, TextFormatting color) {
        this.key = key;
        this.color = color;
    }

    /** Ключ перевода, например rarity.despitechernobyl.common. */
    public String getTranslationKey() {
        return "rarity.despitechernobyl." + key;
    }

    public TextFormatting getColor() {
        return color;
    }
}
