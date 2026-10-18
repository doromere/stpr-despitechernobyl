package ru.despitechernobyl.core.inventory;

/**
 * Настройки перегруза (баланс меняется здесь, а не в правилах).
 * Вес до вместимости: всё нормально. От вместимости до {@code вместимость + overloadBuffer}: скорость плавно падает
 * до {@code minSpeed}, бег запрещён. Дальше (предел веса): идти нельзя.
 * Буфер задан в килограммах, поэтому костюм или рюкзак, повышающие вместимость, поднимают и предел на столько же.
 */
public final class EncumbranceSettings {

    private final double overloadBuffer;
    private final double minSpeed;

    public EncumbranceSettings(double overloadBuffer, double minSpeed) {
        if (!(overloadBuffer > 0.0) || Double.isInfinite(overloadBuffer)) {
            throw new IllegalArgumentException("overloadBuffer must be positive: " + overloadBuffer);
        }
        if (!(minSpeed > 0.0 && minSpeed <= 1.0)) {
            throw new IllegalArgumentException("minSpeed must be in (0, 1]: " + minSpeed);
        }
        this.overloadBuffer = overloadBuffer;
        this.minSpeed = minSpeed;
    }

    /** Буфер 20 кг сверх вместимости (при вместимости 60 предел 80), на пределе скорость 40%. */
    public static EncumbranceSettings defaults() {
        return new EncumbranceSettings(20.0, 0.4);
    }

    public double getOverloadBuffer() {
        return overloadBuffer;
    }

    public double getMinSpeed() {
        return minSpeed;
    }

    /** Предел веса, при котором идти уже нельзя. */
    public double hardLimit(double capacity) {
        return capacity + overloadBuffer;
    }
}
