package ru.despitechernobyl.core.artifact;

/**
 * Сколько живёт неподобранный артефакт (просьба автора: «исчезают тогда, когда до следующего выброса остаётся примерно один час»).
 * Время считается в тиках мира (20 в секунду). Это правила (ядро): без Minecraft.
 */
public final class ArtifactLifetime {

    private static final double TICKS_PER_SECOND = 20.0;

    private ArtifactLifetime() {
    }

    /**
     * Тик, в который неподобранные артефакты исчезнут: {@code secondsToWarning} это сколько осталось до предупреждения о следующем выбросе,
     * {@code vanishBeforeSeconds} за сколько до него артефакты должны исчезнуть. Если до выброса осталось меньше, чем нужно, артефакты живут
     * совсем недолго (результат не меньше {@code nowTick + 1}, чтобы это не выглядело как «живут вечно», см. {@link #expired}).
     */
    public static long expireTick(long nowTick, double secondsToWarning, double vanishBeforeSeconds) {
        double alive = Math.max(0.0, secondsToWarning - Math.max(0.0, vanishBeforeSeconds));
        return nowTick + Math.max(1L, Math.round(alive * TICKS_PER_SECOND));
    }

    /** Истёк ли срок. Срок 0 значит «без срока» (артефакт создан командой вне выброса). */
    public static boolean expired(long expireTick, long nowTick) {
        return expireTick > 0L && nowTick >= expireTick;
    }
}
