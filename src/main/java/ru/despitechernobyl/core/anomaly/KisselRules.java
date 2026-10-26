package ru.despitechernobyl.core.anomaly;

import ru.despitechernobyl.core.radiation.HazardLevels;

/**
 * Правила аномалии «Кисель» (по мотивам S.T.A.L.K.E.R.): ядовитая плёнка на земле. Она не «срабатывает», а работает всё время:
 * кто стоит в луже, того разъедает ударом химии через равные промежутки (замедления нет: по просьбе автора кисель только жжёт).
 * Обычная броня не спасает, урон режет только защита от химии ({@code HazardType.CHEMICAL}, закон {@link HazardLevels}).
 * Есть два вида: жёлтый (как в референсе автора) и бирюзовый (разъедает сильнее). Здесь только числа без Minecraft (тесты
 * {@code KisselRulesTest}); вид считает {@link KisselLook}.
 */
public final class KisselRules {

    /** Лужа низкая: вверх на 1 блок от маркера (чтобы не бить стоящих на ящике) и на пол-блока вниз. */
    public static final double ZONE_HEIGHT = 1.0;
    public static final double ZONE_DEPTH = 0.5;
    /** Как часто разъедает, тиков между ударами. */
    public static final int PULSE_TICKS = 10;
    private KisselRules() {
    }

    /** Попадает ли точка со смещением от маркера в лужу (цилиндр {@code radius}). */
    public static boolean inZone(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT;
    }

    /** Урон одного удара: {@code в секунду × доля секунды между ударами × доля, что проходит через защиту}. */
    public static double pulseDamage(double perSecond, double rating, int level) {
        if (!(perSecond > 0.0)) {
            return 0.0;
        }
        return perSecond * PULSE_TICKS / 20.0 * HazardLevels.passFraction(rating, level);
    }
}
