package ru.despitechernobyl.core.artifact;

import java.util.Map;
import ru.despitechernobyl.core.Rarity;

/**
 * Редкость артефакта по его свойствам (просьба автора: «редкость зависит от свойств»):
 * <ul>
 * <li>каждое свойство даёт очки по силе ({@link ArtifactStat#benefit}): плюсы складываются, минусы вычитаются вполовину (минусы удешевляют артефакт,
 *     но не обнуляют плюсы);</li>
 * <li>меньше 0.8 очка это обычный, меньше 1.5 необычный, меньше 2.5 редкий, дальше эпический;</li>
 * <li>артефакт <b>только с положительными свойствами</b>, и их хотя бы два, всегда эпический («очень редкие и дорогие»).</li>
 * </ul>
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactRarity {

    static final double UNCOMMON_AT = 0.8;
    static final double RARE_AT = 1.5;
    static final double EPIC_AT = 2.5;
    static final double MINUS_WEIGHT = 0.5;

    private ArtifactRarity() {
    }

    /** Очки полезности: плюсы минус полцены минусов (может быть отрицательным). */
    public static double score(Map<ArtifactStat, Double> effects) {
        double plus = 0.0;
        double minus = 0.0;
        for (Map.Entry<ArtifactStat, Double> e : effects.entrySet()) {
            double b = e.getKey().benefit(e.getValue());
            if (b > 0.0) {
                plus += b;
            } else {
                minus -= b;
            }
        }
        return plus - MINUS_WEIGHT * minus;
    }

    public static Rarity of(Map<ArtifactStat, Double> effects) {
        int plusCount = 0;
        int minusCount = 0;
        for (Map.Entry<ArtifactStat, Double> e : effects.entrySet()) {
            double b = e.getKey().benefit(e.getValue());
            if (b > 0.0) {
                plusCount++;
            } else if (b < 0.0) {
                minusCount++;
            }
        }
        if (minusCount == 0 && plusCount >= 2) {
            return Rarity.EPIC;
        }
        double score = score(effects);
        if (score >= EPIC_AT) {
            return Rarity.EPIC;
        }
        if (score >= RARE_AT) {
            return Rarity.RARE;
        }
        if (score >= UNCOMMON_AT) {
            return Rarity.UNCOMMON;
        }
        return Rarity.COMMON;
    }
}
