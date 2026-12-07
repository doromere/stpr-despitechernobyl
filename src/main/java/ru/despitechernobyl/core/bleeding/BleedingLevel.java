package ru.despitechernobyl.core.bleeding;

/**
 * Уровень кровотечения игрока (шкала 0..100%).
 * Чистая логика ядра: без зависимостей от Minecraft.
 */
public enum BleedingLevel {
    NONE,
    LIGHT,
    MEDIUM,
    HEAVY
}
