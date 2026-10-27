package ru.despitechernobyl.core.anomaly;

import ru.despitechernobyl.core.radiation.HazardLevels;
import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Правила аномалии «Плазма» (по мотивам S.T.A.L.K.E.R.: шар, похожий на плазменный шар Теслы, внутри которого бегают молнии). В отличие от
 * «Электры» это не разовый разряд, а постоянное поражение: пока в зоне есть живое существо, шар раз в {@link #PULSE_TICKS} тиков бьёт молнией по
 * каждому, кто в зоне. Урон проходит мимо брони и режется только защитой от электричества ({@link HazardType#ELECTRIC}): рейтинг
 * {@code уровень × 100} гасит удар целиком, меньший частично (закон {@link HazardLevels}). Урон в секунду заметно выше, чем у «Электры».
 * Болты, брошенные в зону, сгорают в шаре. Здесь только числа без Minecraft (тесты {@code PlasmaRulesTest}).
 */
public final class PlasmaRules {

    /** Как часто бьёт шар, тиков (0.5 с). */
    public static final int PULSE_TICKS = 10;
    public static final double PULSE_SECONDS = PULSE_TICKS / 20.0;
    /** Зона вниз от маркера (как у других аномалий). */
    public static final double ZONE_DEPTH = 0.5;
    /** Радиус по умолчанию у нового маркера. */
    public static final int DEFAULT_RADIUS = 3;

    private PlasmaRules() {
    }

    private static double clampRadius(double radius) {
        return Math.max(1.0, Math.min(8.0, radius));
    }

    /** Радиус самого шара (видимой части) для зоны радиуса {@code radius}: у большой зоны шар крупнее, но заметно меньше зоны. */
    public static double ballRadius(double radius) {
        return 0.4 + 0.25 * clampRadius(radius);
    }

    /** Высота центра шара над землёй: шар парит чуть выше земли. */
    public static double ballCenterHeight(double radius) {
        return ballRadius(radius) + 0.3;
    }

    /** Высота зоны поражения над маркером: не ниже двух блоков и не ниже верха шара. */
    public static double zoneHeight(double radius) {
        return Math.max(2.0, 2.0 * ballRadius(radius) + 0.6);
    }

    /** Попадает ли точка в зону (цилиндр {@code radius} вокруг маркера). */
    public static boolean inZone(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= zoneHeight(radius);
    }

    /**
     * Урон одного удара после защиты.
     *
     * @param perSecond урон в секунду без защиты, единиц здоровья
     * @param rating    рейтинг защиты от электричества (0 = нет защиты)
     * @param level     уровень опасности аномалии 1..5
     */
    public static double pulseDamage(double perSecond, double rating, int level) {
        if (!(perSecond > 0.0)) {
            return 0.0;
        }
        return perSecond * PULSE_SECONDS * HazardLevels.passFraction(rating, level);
    }
}
