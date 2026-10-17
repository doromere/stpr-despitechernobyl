package ru.despitechernobyl.core.inventory;

/**
 * Настройки перегруза (баланс меняется здесь, а не в правилах).
 * Вес до вместимости: всё нормально. От вместимости до {@code вместимость × (1 + overloadMargin)}: скорость плавно падает
 * до {@code minSpeed}, бег запрещён. Дальше: идти нельзя.
 */
public final class EncumbranceSettings {

    private final double overloadMargin;
    private final double minSpeed;

    public EncumbranceSettings(double overloadMargin, double minSpeed) {
        if (!(overloadMargin > 0.0) || Double.isInfinite(overloadMargin)) {
            throw new IllegalArgumentException("overloadMargin must be positive: " + overloadMargin);
        }
        if (!(minSpeed > 0.0 && minSpeed <= 1.0)) {
            throw new IllegalArgumentException("minSpeed must be in (0, 1]: " + minSpeed);
        }
        this.overloadMargin = overloadMargin;
        this.minSpeed = minSpeed;
    }

    /** Запас 25% сверх вместимости, на пределе скорость 40%. */
    public static EncumbranceSettings defaults() {
        return new EncumbranceSettings(0.25, 0.4);
    }

    public double getOverloadMargin() {
        return overloadMargin;
    }

    public double getMinSpeed() {
        return minSpeed;
    }
}
