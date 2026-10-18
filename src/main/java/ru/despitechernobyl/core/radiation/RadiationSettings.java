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

    public RadiationSettings(double maxDose, double lowAt, double mediumAt, double highAt, double lethalAt, double decayPerSecond) {
        if (!(maxDose > 0.0) || Double.isInfinite(maxDose)) {
            throw new IllegalArgumentException("maxDose must be positive: " + maxDose);
        }
        if (!(0.0 < lowAt && lowAt < mediumAt && mediumAt < highAt && highAt < lethalAt && lethalAt <= 1.0)) {
            throw new IllegalArgumentException("thresholds must increase within (0, 1]");
        }
        if (!(decayPerSecond >= 0.0) || Double.isInfinite(decayPerSecond)) {
            throw new IllegalArgumentException("decayPerSecond must be >= 0: " + decayPerSecond);
        }
        this.maxDose = maxDose;
        this.lowAt = lowAt;
        this.mediumAt = mediumAt;
        this.highAt = highAt;
        this.lethalAt = lethalAt;
        this.decayPerSecond = decayPerSecond;
    }

    /** Предел 100, пороги 10% / 30% / 60% / 90%, организм выводит 0.02 единицы в секунду. */
    public static RadiationSettings defaults() {
        return new RadiationSettings(100.0, 0.10, 0.30, 0.60, 0.90, 0.02);
    }

    public double getMaxDose() {
        return maxDose;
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
