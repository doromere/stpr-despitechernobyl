package ru.despitechernobyl.core.inventory;

/**
 * Что игрок может нести: базовые значения тела плюс бонусы рюкзака.
 * Рюкзак не меняет размер сетки, а повышает переносимый вес и запас выносливости.
 */
public final class CarryProfile {

    private final double capacity;
    private final double maxStamina;

    public CarryProfile(double capacity, double maxStamina) {
        if (!(capacity > 0.0) || Double.isInfinite(capacity)) {
            throw new IllegalArgumentException("capacity must be positive: " + capacity);
        }
        if (!(maxStamina >= 0.0) || Double.isInfinite(maxStamina)) {
            throw new IllegalArgumentException("maxStamina must be >= 0: " + maxStamina);
        }
        this.capacity = capacity;
        this.maxStamina = maxStamina;
    }

    /** Тело игрока + рюкзак (бонусы могут быть нулевыми, если рюкзака нет). */
    public static CarryProfile of(double baseCapacity, double baseStamina, double backpackCapacityBonus, double backpackStaminaBonus) {
        return new CarryProfile(baseCapacity + Math.max(0.0, backpackCapacityBonus),
                baseStamina + Math.max(0.0, backpackStaminaBonus));
    }

    /** Вес, при котором перегруза ещё нет. */
    public double getCapacity() {
        return capacity;
    }

    public double getMaxStamina() {
        return maxStamina;
    }
}
