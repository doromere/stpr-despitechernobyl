package ru.despitechernobyl.core.radiation;

/**
 * Защита от радиации: доля, на которую снижается получаемая доза (0.0 = нет защиты, 0.9 = пропускает 10%).
 * Защиты от нескольких предметов (броня, костюм, фильтр) складываются как независимые «слои»: каждый слой
 * срезает свою долю от того, что осталось. Поэтому двумя слоями по 0.5 можно получить 0.75, но никогда не 1.0.
 */
public final class Protection {

    /** Выше этого значения защита не поднимается: полностью неуязвимых не бывает. */
    public static final double MAX = 0.95;

    private Protection() {
    }

    public static double combine(double... layers) {
        double passes = 1.0; // какая доля излучения доходит до игрока
        for (double layer : layers) {
            double clamped = Math.max(0.0, Math.min(1.0, layer));
            passes *= 1.0 - clamped;
        }
        return Math.min(MAX, 1.0 - passes);
    }
}
