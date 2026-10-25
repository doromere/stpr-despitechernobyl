package ru.despitechernobyl.core.anomaly;

import ru.despitechernobyl.core.radiation.HazardLevels;
import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Правила аномалии «Электра» (электрическая, S.T.A.L.K.E.R.): когда в зону входит живое существо или болт, аномалия коротко заряжается
 * (потрескивают искры), потом бьёт разрядом молний по всем в зоне. Урон проходит мимо обычной брони и режется только защитой от
 * электричества ({@link HazardType#ELECTRIC}): рейтинг {@code уровень × 100} гасит разряд целиком, меньший рейтинг гасит его частично
 * (как у остальных опасностей, см. {@link HazardLevels}). Здесь только числа и математика без Minecraft (тесты {@code ElectraRulesTest}).
 * Цикл заряда и перезарядки общий с воронкой: {@link VortexCycle}.
 */
public final class ElectraRules {

    /** Зона срабатывания и поражения по высоте (как у других аномалий): от полблока под маркером до 2 блоков над ним. */
    public static final double ZONE_HEIGHT = 2.0;
    public static final double ZONE_DEPTH = 0.5;

    private ElectraRules() {
    }

    /** Попадает ли точка в зону (цилиндр {@code radius} вокруг маркера). */
    public static boolean inZone(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT;
    }

    /**
     * Урон разряда после защиты: {@code base × доля, которая проходит}. Рейтинг {@code уровень × 100} и выше гасит всё.
     *
     * @param base   урон без защиты в единицах здоровья
     * @param rating рейтинг защиты от электричества (0 = нет защиты)
     * @param level  уровень опасности аномалии 1..5
     */
    public static double damage(double base, double rating, int level) {
        if (!(base > 0.0)) {
            return 0.0;
        }
        return base * HazardLevels.passFraction(rating, level);
    }

    /** Сколько молний рисует разряд для зоны данного радиуса (чем больше зона, тем больше молний; от 4 до 12). */
    public static int arcCount(int radius) {
        return Math.max(4, Math.min(12, 3 + radius));
    }
}
