package ru.despitechernobyl.core.radiation;

/**
 * Уровни опасности 1..5 и рейтинг защиты. Один и тот же закон для радиации, химии, пси и жара.
 *
 * Чтобы полностью отсечь опасность уровня N, нужен рейтинг защиты не меньше {@code N × 100}:
 * 100 закрывает уровень 1, 200 закрывает уровни 1 и 2 и так далее. Если рейтинга не хватает, часть опасности проходит:
 * доля, которая проходит, равна {@code 1 − рейтинг / (N × 100)}.
 */
public final class HazardLevels {

    public static final int MIN_LEVEL = 1;
    public static final int MAX_LEVEL = 5;
    public static final double RATING_PER_LEVEL = 100.0;

    private HazardLevels() {
    }

    /** Приводит уровень к допустимому диапазону 1..5. */
    public static int clamp(int level) {
        return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
    }

    /** Какая доля опасности проходит через защиту (0.0 = ничего, 1.0 = всё). */
    public static double passFraction(double rating, int level) {
        if (!(rating > 0.0)) {
            return 1.0; // нет защиты (в том числе NaN и отрицательные значения)
        }
        double required = clamp(level) * RATING_PER_LEVEL;
        if (rating >= required) {
            return 0.0;
        }
        return 1.0 - rating / required;
    }
}
