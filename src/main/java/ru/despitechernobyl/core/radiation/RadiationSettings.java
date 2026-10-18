package ru.despitechernobyl.core.radiation;

/**
 * Настройки радиации: предел дозы, пороги уровней и естественное выведение.
 * Неизменяемый класс: после создания поля не меняются, поэтому его безопасно передавать куда угодно.
 *
 * Доза измеряется в условных единицах от 0 до {@code maxDose}. Пороги заданы долей от предела (0.0..1.0).
 */
public final class RadiationSettings {

    private final double maxDose;
    private final double lowAt;
    private final double mediumAt;
    private final double highAt;
    private final double lethalAt;
    private final double decayPerSecond;
    private final double[] ratesPerLevel; // доза в секунду для уровней 1..5

    public RadiationSettings(double maxDose, double lowAt, double mediumAt, double highAt, double lethalAt, double decayPerSecond,
                             double[] ratesPerLevel) {
        if (!(maxDose > 0.0) || Double.isInfinite(maxDose)) {
            throw new IllegalArgumentException("maxDose must be positive: " + maxDose);
        }
        if (!(0.0 < lowAt && lowAt < mediumAt && mediumAt < highAt && highAt < lethalAt && lethalAt <= 1.0)) {
            throw new IllegalArgumentException("thresholds must increase within (0, 1]");
        }
        if (!(decayPerSecond >= 0.0) || Double.isInfinite(decayPerSecond)) {
            throw new IllegalArgumentException("decayPerSecond must be >= 0: " + decayPerSecond);
        }
        if (ratesPerLevel == null || ratesPerLevel.length != HazardLevels.MAX_LEVEL) {
            throw new IllegalArgumentException("ratesPerLevel must have " + HazardLevels.MAX_LEVEL + " values");
        }
        for (int i = 0; i < ratesPerLevel.length; i++) {
            if (!(ratesPerLevel[i] >= 0.0) || Double.isInfinite(ratesPerLevel[i]) || (i > 0 && ratesPerLevel[i] < ratesPerLevel[i - 1])) {
                throw new IllegalArgumentException("rates must be >= 0 and must not decrease with level");
            }
        }
        this.ratesPerLevel = ratesPerLevel.clone();
        this.maxDose = maxDose;
        this.lowAt = lowAt;
        this.mediumAt = mediumAt;
        this.highAt = highAt;
        this.lethalAt = lethalAt;
        this.decayPerSecond = decayPerSecond;
    }

    /**
     * Предел 100, пороги 10% / 30% / 60% / 90%, организм выводит 0.02 единицы в секунду.
     * Скорость набора дозы без защиты по уровням 1..5: 0.1 / 0.4 / 1.0 / 2.5 / 6.0 в секунду
     * (от уровня 1 до смертельной дозы примерно 15 минут, от уровня 5 меньше 20 секунд).
     */
    public static RadiationSettings defaults() {
        return new RadiationSettings(100.0, 0.10, 0.30, 0.60, 0.90, 0.02, new double[] {0.1, 0.4, 1.0, 2.5, 6.0});
    }

    /**
     * Сколько дозы в секунду получает игрок в зоне данного уровня (1..5) с учётом спада к краю зоны ({@code falloff} 0..1)
     * и рейтинга защиты от радиации.
     */
    public double dosePerSecond(int hazardLevel, double falloff, double protectionRating) {
        int level = HazardLevels.clamp(hazardLevel);
        double edge = Math.max(0.0, Math.min(1.0, falloff));
        return ratesPerLevel[level - 1] * edge * HazardLevels.passFraction(protectionRating, level);
    }

    /** Сила излучения зоны уровня 1..5 в точке со спадом {@code falloff} без учёта защиты (доза в секунду). */
    public double rawRate(int hazardLevel, double falloff) {
        return dosePerSecond(hazardLevel, falloff, 0.0);
    }

    /** Самая большая сила излучения (уровень 5 в ядре). */
    public double maxRate() {
        return ratesPerLevel[ratesPerLevel.length - 1];
    }

    /** С какой доли предела игрок считается заражённым (0.5%): мелкие дозы от касания края зоны не в счёт. */
    public static final double CONTAMINATION_SHARE = 0.005;

    /** Заражён ли игрок: доза выше порога (индикатор и напоминание счётчика держатся, пока доза не выведется). */
    public boolean isContaminated(double dose) {
        return dose >= CONTAMINATION_SHARE * maxDose;
    }

    public double getMaxDose() {
        return maxDose;
    }

    /** Порог лёгкой болезни (доля предела, 0..1). */
    public double getLowAt() {
        return lowAt;
    }

    public double getMediumAt() {
        return mediumAt;
    }

    public double getHighAt() {
        return highAt;
    }

    public double getLethalAt() {
        return lethalAt;
    }

    public double getDecayPerSecond() {
        return decayPerSecond;
    }

    /** Какой уровень соответствует дозе. */
    public RadiationLevel levelFor(double dose) {
        double share = dose / maxDose;
        if (share >= lethalAt) {
            return RadiationLevel.LETHAL;
        }
        if (share >= highAt) {
            return RadiationLevel.HIGH;
        }
        if (share >= mediumAt) {
            return RadiationLevel.MEDIUM;
        }
        if (share >= lowAt) {
            return RadiationLevel.LOW;
        }
        return RadiationLevel.NONE;
    }
}
