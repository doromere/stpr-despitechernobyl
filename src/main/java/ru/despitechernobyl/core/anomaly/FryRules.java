package ru.despitechernobyl.core.anomaly;

import ru.despitechernobyl.core.radiation.HazardLevels;

/**
 * Правила аномалии «Жарка» (огненная, S.T.A.L.K.E.R.): когда в зону входит живое существо или болт, аномалия коротко разогревается
 * (земля краснеет, воздух дрожит), потом выбрасывает столб пламени. Столб горит в полную силу несколько секунд, потом плавно угасает.
 * Пока он горит, всё живое в зоне получает серию ударов огня (каждый слабее, когда пламя угасает) и загорается. Обычная броня не спасает,
 * урон и время горения режет только защита от жара ({@code HazardType.THERMAL}): рейтинг «уровень × 100» гасит огонь целиком, меньший
 * гасит часть (закон {@link HazardLevels}).
 * Здесь только числа без Minecraft (тесты {@code FryRulesTest}); цикл {@link FryCycle}, вид {@link FryLook}.
 */
public final class FryRules {

    /** Зона по высоте: столб пламени высокий, поэтому вверх на 3.5 блока от маркера, вниз на пол-блока (неровности). */
    public static final double ZONE_HEIGHT = 3.5;
    public static final double ZONE_DEPTH = 0.5;
    /** Как часто бьёт огонь, пока столб горит (тиков между ударами). */
    public static final int PULSE_TICKS = 5;
    /** Пока сила пламени не упала ниже этого, удар ещё поджигает; слабое догорающее пламя только жжёт. */
    public static final double IGNITE_STRENGTH = 0.3;

    private FryRules() {
    }

    /** Попадает ли точка со смещением от маркера в зону (цилиндр {@code radius}). */
    public static boolean inZone(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT;
    }

    /**
     * Сила пламени 0..1 в момент {@code t} секунд от начала горения: 1, пока горит в полную силу ({@code flame} секунд), потом плавно падает
     * до 0 за {@code fade} секунд (гладкий спуск без излома), после этого 0. До начала горения тоже 0.
     */
    public static double strength(double t, double flame, double fade) {
        if (t < 0.0) {
            return 0.0;
        }
        if (t <= flame) {
            return 1.0;
        }
        if (!(fade > 0.0) || t >= flame + fade) {
            return 0.0;
        }
        double x = (t - flame) / fade;
        return 1.0 - x * x * (3.0 - 2.0 * x);
    }

    /** Сколько ударов получит тот, кто простоял в зоне всё время горения {@code activeTicks} (горение плюс угасание): первый удар в начале, потом каждые {@link #PULSE_TICKS} тиков. */
    public static int pulses(int activeTicks) {
        return Math.max(1, (activeTicks + PULSE_TICKS - 1) / PULSE_TICKS);
    }

    /** Сила пламени в момент удара номер {@code pulse} (с нуля): первый удар в начале горения, дальше каждые {@link #PULSE_TICKS} тиков. */
    public static double pulseStrength(int pulse, int flameTicks, int fadeTicks) {
        return strength(pulse * PULSE_TICKS / 20.0, flameTicks / 20.0, fadeTicks / 20.0);
    }

    /** Сумма сил всех ударов: на неё делится общий урон, чтобы тот, кто простоял всё горение, получил ровно общий урон. */
    public static double weightSum(int flameTicks, int fadeTicks) {
        int n = pulses(flameTicks + fadeTicks);
        double sum = 0.0;
        for (int k = 0; k < n; k++) {
            sum += pulseStrength(k, flameTicks, fadeTicks);
        }
        return sum;
    }

    /**
     * Урон одного удара после защиты: {@code общий урон × сила этого удара / сумма сил × доля, которая проходит}. Пока пламя горит в
     * полную силу, все удары равны, при угасании слабеют.
     *
     * @param total     общий урон за всё горение без защиты (единицы здоровья)
     * @param strength  сила пламени в момент удара 0..1 ({@link #pulseStrength})
     * @param weightSum сумма сил всех ударов ({@link #weightSum})
     * @param rating    рейтинг защиты от жара (0 = нет защиты)
     * @param level     уровень опасности 1..5
     */
    public static double pulseDamage(double total, double strength, double weightSum, double rating, int level) {
        if (!(total > 0.0) || !(strength > 0.0) || !(weightSum > 0.0)) {
            return 0.0;
        }
        return total * strength / weightSum * HazardLevels.passFraction(rating, level);
    }

    /** Сколько секунд будет гореть поджёгший: доля, что проходит через защиту, от {@code burnSeconds}, округлённая; 0, если защита полная. */
    public static int burnSeconds(double burnSeconds, double rating, int level) {
        if (!(burnSeconds > 0.0)) {
            return 0;
        }
        return (int) Math.round(burnSeconds * HazardLevels.passFraction(rating, level));
    }
}
