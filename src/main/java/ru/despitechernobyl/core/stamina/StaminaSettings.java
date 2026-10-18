package ru.despitechernobyl.core.stamina;

/**
 * Баланс выносливости. Числа в единицах выносливости (запас по умолчанию 100) и секундах.
 * Неизменяемый класс: после создания поля не меняются.
 */
public final class StaminaSettings {

    private final double drainPerSecond;
    private final double regenPerSecond;
    private final double regenDelaySeconds;
    private final double recoverShare;
    private final double jumpCost;

    public StaminaSettings(double drainPerSecond, double regenPerSecond, double regenDelaySeconds, double recoverShare, double jumpCost) {
        if (!(drainPerSecond >= 0.0) || !(regenPerSecond >= 0.0) || !(regenDelaySeconds >= 0.0) || !(jumpCost >= 0.0)
                || !(recoverShare >= 0.0 && recoverShare <= 1.0)
                || Double.isInfinite(drainPerSecond) || Double.isInfinite(regenPerSecond) || Double.isInfinite(regenDelaySeconds)
                || Double.isInfinite(jumpCost)) {
            throw new IllegalArgumentException("bad stamina settings");
        }
        this.drainPerSecond = drainPerSecond;
        this.regenPerSecond = regenPerSecond;
        this.regenDelaySeconds = regenDelaySeconds;
        this.recoverShare = recoverShare;
        this.jumpCost = jumpCost;
    }

    /**
     * Бег тратит 12 в секунду (около 8 секунд бега с полного запаса), через 1.2 секунды после остановки выносливость
     * возвращается по 10 в секунду (около 10 секунд до полной). Если запас кончился, бежать нельзя, пока он не вернётся до 25%.
     * Прыжок стоит 4.
     */
    public static StaminaSettings defaults() {
        return new StaminaSettings(12.0, 10.0, 1.2, 0.25, 4.0);
    }

    public double getDrainPerSecond() {
        return drainPerSecond;
    }

    public double getRegenPerSecond() {
        return regenPerSecond;
    }

    public double getRegenDelaySeconds() {
        return regenDelaySeconds;
    }

    /** Доля запаса, до которой нужно восстановиться, чтобы снова можно было бежать после полного истощения. */
    public double getRecoverShare() {
        return recoverShare;
    }

    public double getJumpCost() {
        return jumpCost;
    }
}
