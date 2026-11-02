package ru.despitechernobyl.core.emission;

/**
 * Сколько здоровья отнимает один удар выброса у игрока, который не в укрытии. Это правила (ядро): без Minecraft.
 * Стадии 1 и 2 отнимают процент от полного здоровья ({@link EmissionSettings}). Стадия 3 смертельная: удар доводит здоровье до
 * {@code lethalLeavePercent} от полного (у здорового это 5-10 по просьбе автора), а если здоровья уже не больше, чем осталось бы, убивает.
 */
public final class EmissionDamage {

    private EmissionDamage() {
    }

    /** Сколько здоровья отнимает удар стадии {@code stage} (1..3) у игрока со здоровьем {@code health} из {@code maxHealth}. */
    public static double pulseDamage(EmissionSettings settings, int stage, double health, double maxHealth) {
        return pulseDamage(settings, stage, health, maxHealth, false);
    }

    /**
     * То же, но с учётом того, что игрока в этой волне уже било смертельным ударом третьей стадии ({@code lethalHitBefore}):
     * тогда такой удар убивает наверняка. Без этого игрок успевал бы восстановить здоровье между ударами (кусок здоровья возвращается
     * за секунды) и выживал бы бесконечно.
     */
    public static double pulseDamage(EmissionSettings settings, int stage, double health, double maxHealth, boolean lethalHitBefore) {
        double max = Math.max(1.0, maxHealth);
        double now = Math.max(0.0, Math.min(max, Double.isNaN(health) ? 0.0 : health));
        if (stage <= 1) {
            return Math.min(now, max * settings.getStage1DamagePercent() / 100.0);
        }
        if (stage == 2) {
            return Math.min(now, max * settings.getStage2DamagePercent() / 100.0);
        }
        if (lethalHitBefore) {
            return now;
        }
        double leave = max * settings.getLethalLeavePercent() / 100.0;
        // небольшой запас: после первого удара здоровье может оказаться на волосок выше порога (дробные числа), второй удар всё равно убивает
        return now > leave + max * 0.0025 ? now - leave : now;
    }

    /** Убьёт ли такой удар игрока: отнимает всё оставшееся здоровье. */
    public static boolean kills(EmissionSettings settings, int stage, double health, double maxHealth) {
        return kills(settings, stage, health, maxHealth, false);
    }

    /** Убьёт ли такой удар игрока, учитывая, что в этой волне его уже било смертельным ударом. */
    public static boolean kills(EmissionSettings settings, int stage, double health, double maxHealth, boolean lethalHitBefore) {
        double now = Math.max(0.0, Double.isNaN(health) ? 0.0 : health);
        return pulseDamage(settings, stage, health, maxHealth, lethalHitBefore) >= now - 1.0e-9;
    }
}
