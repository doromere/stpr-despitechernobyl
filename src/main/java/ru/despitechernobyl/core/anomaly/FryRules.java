package ru.despitechernobyl.core.anomaly;

import ru.despitechernobyl.core.radiation.HazardLevels;

/**
 * Правила аномалии «Жарка» (огненная, S.T.A.L.K.E.R.): когда в зону входит живое существо или болт, аномалия коротко разогревается
 * (земля краснеет, воздух дрожит), потом выбрасывает столб пламени, который горит около секунды. Всё, что в этот момент внутри зоны,
 * получает серию ударов огня (общий урон делится на удары) и загорается. Обычная броня не спасает, урон и время горения режет только
 * защита от жара ({@code HazardType.THERMAL}): рейтинг «уровень × 100» гасит огонь целиком, меньший гасит часть (закон {@link HazardLevels}).
 * Здесь только числа без Minecraft (тесты {@code FryRulesTest}); цикл {@link FryCycle}, вид {@link FryLook}.
 */
public final class FryRules {

    /** Зона по высоте: столб пламени высокий, поэтому вверх на 3.5 блока от маркера, вниз на пол-блока (неровности). */
    public static final double ZONE_HEIGHT = 3.5;
    public static final double ZONE_DEPTH = 0.5;
    /** Как часто бьёт огонь, пока столб горит (тиков между ударами). */
    public static final int PULSE_TICKS = 5;

    private FryRules() {
    }

    /** Попадает ли точка со смещением от маркера в зону (цилиндр {@code radius}). */
    public static boolean inZone(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT;
    }

    /** Сколько ударов получит тот, кто простоял в зоне всё время горения {@code activeTicks}: первый удар в начале, потом каждые {@link #PULSE_TICKS} тиков. */
    public static int pulses(int activeTicks) {
        return Math.max(1, (activeTicks + PULSE_TICKS - 1) / PULSE_TICKS);
    }

    /**
     * Урон одного удара после защиты: {@code общий урон / число ударов × доля, которая проходит}.
     *
     * @param total  общий урон за всё горение без защиты (единицы здоровья)
     * @param pulses число ударов ({@link #pulses})
     * @param rating рейтинг защиты от жара (0 = нет защиты)
     * @param level  уровень опасности 1..5
     */
    public static double pulseDamage(double total, int pulses, double rating, int level) {
        if (!(total > 0.0) || pulses < 1) {
            return 0.0;
        }
        return total / pulses * HazardLevels.passFraction(rating, level);
    }

    /** Сколько секунд будет гореть поджёгший: доля, что проходит через защиту, от {@code burnSeconds}, округлённая; 0, если защита полная. */
    public static int burnSeconds(double burnSeconds, double rating, int level) {
        if (!(burnSeconds > 0.0)) {
            return 0;
        }
        return (int) Math.round(burnSeconds * HazardLevels.passFraction(rating, level));
    }
}
