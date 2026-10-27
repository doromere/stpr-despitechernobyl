package ru.despitechernobyl.core.anomaly;

/**
 * Правила аномалии «Пар» (термическая, родня «Жарки»): когда в зону входит живое существо или болт, пар коротко набирает давление (шипение, белая
 * дымка у земли), потом выбрасывает столб горячего пара. Столб бьёт в полную силу несколько секунд и потом плавно ослабевает; пока он идёт,
 * всё живое в зоне каждые 5 тиков получает ожог (при ослаблении слабее). В отличие от «Жарки» не поджигает, но бьёт заметно сильнее. Обычная броня
 * не спасает, урон режет только защита от жара ({@code HazardType.THERMAL}, закон {@code HazardLevels}). Цикл общий с «Жаркой» ({@link FryCycle}),
 * сила струи и разбивка урона по ударам считаются теми же функциями ({@link FryRules}); здесь только свои размеры зоны. Без Minecraft (тесты
 * {@code SteamRulesTest}).
 */
public final class SteamRules {

    /** Зона по высоте: струя высокая, вверх на 4 блока от маркера, вниз на пол-блока. */
    public static final double ZONE_HEIGHT = 4.0;
    public static final double ZONE_DEPTH = 0.5;
    /** Как часто бьёт пар, пока струя идёт (тиков между ударами). */
    public static final int PULSE_TICKS = FryRules.PULSE_TICKS;

    private SteamRules() {
    }

    /** Попадает ли точка со смещением от маркера в зону (цилиндр {@code radius}). */
    public static boolean inZone(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT;
    }

    /** Сила струи 0..1 через {@code t} секунд после выброса (1, пока бьёт в полную силу {@code burst} секунд, потом плавно до 0 за {@code fade}). */
    public static double strength(double t, double burst, double fade) {
        return FryRules.strength(t, burst, fade);
    }

    /** Сила струи в момент удара номер {@code pulse} (с нуля). */
    public static double pulseStrength(int pulse, int burstTicks, int fadeTicks) {
        return FryRules.pulseStrength(pulse, burstTicks, fadeTicks);
    }

    /** Сумма сил всех ударов (на неё делится общий урон, чтобы простоявший всё время получил ровно общий урон). */
    public static double weightSum(int burstTicks, int fadeTicks) {
        return FryRules.weightSum(burstTicks, fadeTicks);
    }

    /** Урон одного удара после защиты от жара ({@link FryRules#pulseDamage}). */
    public static double pulseDamage(double total, double strength, double weightSum, double rating, int level) {
        return FryRules.pulseDamage(total, strength, weightSum, rating, level);
    }
}
