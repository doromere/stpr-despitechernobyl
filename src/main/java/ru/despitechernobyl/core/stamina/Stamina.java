package ru.despitechernobyl.core.stamina;

/**
 * Выносливость игрока: бег тратит её, в покое она возвращается. Когда запас кончился, игрок «выдохся»:
 * бежать нельзя, пока запас не вернётся до порога ({@link StaminaSettings#getRecoverShare()}).
 * Лучевая болезнь меняет два числа, которые передаёт вызывающий код: предел запаса и скорость восстановления.
 *
 * Это правила (ядро): без Minecraft.
 */
public final class Stamina {

    private StaminaSettings settings;
    private double value;
    private double regenDelay;
    private boolean exhausted;

    /** Новая выносливость с полным запасом {@code startValue}. */
    public Stamina(StaminaSettings settings, double startValue) {
        this.settings = settings;
        this.value = Math.max(0.0, startValue);
    }

    /** Подставить новые числа баланса (например, после изменения настроек); текущий запас не меняется. */
    public void setSettings(StaminaSettings settings) {
        this.settings = settings;
    }

    public double getValue() {
        return value;
    }

    /** Выдохся: бежать нельзя. */
    public boolean isExhausted() {
        return exhausted;
    }

    /** Можно ли сейчас начинать или продолжать бег. */
    public boolean canSprint() {
        return !exhausted && value > 0.0;
    }

    /**
     * Проходит время {@code dt} секунд.
     * @param sprinting игрок бежит
     * @param max предел запаса сейчас (запас тела и рюкзака, уменьшенный болезнью)
     * @param regenMultiplier во сколько раз восстановление быстрее (меньше 1 при болезни)
     */
    public void tick(double dt, boolean sprinting, double max, double regenMultiplier) {
        if (!(dt > 0.0)) {
            return;
        }
        double limit = Math.max(0.0, max);
        if (sprinting && canSprint()) {
            value -= settings.getDrainPerSecond() * dt;
            regenDelay = settings.getRegenDelaySeconds();
            if (value <= 0.0) {
                value = 0.0;
                exhausted = true;
            }
        } else if (regenDelay > 0.0) {
            regenDelay -= dt;
        } else {
            value += settings.getRegenPerSecond() * Math.max(0.0, regenMultiplier) * dt;
        }
        // предел может упасть (болезнь, снят рюкзак): запас не может быть больше
        if (value > limit) {
            value = limit;
        }
        if (exhausted && value >= settings.getRecoverShare() * limit && value > 0.0) {
            exhausted = false;
        }
    }

    /** Разовая трата (прыжок). Запас не уходит ниже нуля; если он кончился, игрок выдыхается. */
    public void spend(double amount) {
        if (!(amount > 0.0)) {
            return;
        }
        value = Math.max(0.0, value - amount);
        regenDelay = settings.getRegenDelaySeconds();
        if (value <= 0.0) {
            exhausted = true;
        }
    }

    /** Полное восстановление (респавн). */
    public void refill(double max) {
        value = Math.max(0.0, max);
        regenDelay = 0.0;
        exhausted = false;
    }
}
