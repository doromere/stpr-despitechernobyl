package ru.despitechernobyl.core.anomaly;

import ru.despitechernobyl.core.radiation.HazardLevels;

/**
 * Правила аномалии «Кисель» (по мотивам S.T.A.L.K.E.R.): светящаяся густая лужа на земле. Она не «срабатывает», а работает всё время:
 * кто вошёл в лужу, того вязкая масса тормозит (чем дольше стоишь внутри, тем сильнее вязнешь) и разъедает: удар химией через равные
 * промежутки. Обычная броня не спасает, урон режет только защита от химии ({@code HazardType.CHEMICAL}, закон {@link HazardLevels}).
 * Есть два вида: зелёный и бирюзовый (бирюзовый разъедает сильнее и держит крепче). Здесь только числа без Minecraft (тесты
 * {@code KisselRulesTest}); вид считает {@link KisselLook}.
 */
public final class KisselRules {

    /** Лужа низкая: вверх на 1 блок от маркера (чтобы не бить стоящих на ящике) и на пол-блока вниз. */
    public static final double ZONE_HEIGHT = 1.0;
    public static final double ZONE_DEPTH = 0.5;
    /** Как часто разъедает, тиков между ударами. */
    public static final int PULSE_TICKS = 10;
    /** Сколько тиков вязкость действует после последнего касания (зелье обновляется на каждом ударе и на каждом обновлении состояния). */
    public static final int SLOW_TICKS = 25;
    /** За сколько секунд в луже вязкость вырастает от базовой до наибольшей. */
    public static final double STICK_SECONDS = 3.0;
    /** Насколько уровней вязкости можно добавить сверх базового. */
    public static final int STICK_EXTRA_LEVELS = 2;

    private KisselRules() {
    }

    /** Попадает ли точка со смещением от маркера в лужу (цилиндр {@code radius}). */
    public static boolean inZone(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT;
    }

    /**
     * Уровень замедления (число для зелья «замедление», 0 это первый уровень) для того, кто стоит в луже {@code ticksInside} тиков: от
     * {@code base} растёт на {@link #STICK_EXTRA_LEVELS} за {@link #STICK_SECONDS} секунд. Не больше 4 (замедление 5 это почти полная остановка).
     */
    public static int slowAmplifier(int base, int ticksInside) {
        double k = Math.max(0.0, Math.min(1.0, ticksInside / (STICK_SECONDS * 20.0)));
        int amp = base + (int) Math.round(STICK_EXTRA_LEVELS * k);
        return Math.max(0, Math.min(4, amp));
    }

    /** Урон одного удара: {@code в секунду × доля секунды между ударами × доля, что проходит через защиту}. */
    public static double pulseDamage(double perSecond, double rating, int level) {
        if (!(perSecond > 0.0)) {
            return 0.0;
        }
        return perSecond * PULSE_TICKS / 20.0 * HazardLevels.passFraction(rating, level);
    }
}
