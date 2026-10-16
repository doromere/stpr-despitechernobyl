package ru.despitechernobyl.core;

/**
 * Правила респавна лута. Время считается в тиках мира (20 тиков = 1 секунда).
 * Значение {@code nextRefillTick < 0} означает «контейнер ещё ни разу не заполнялся».
 */
public final class RespawnClock {

    public static final long NEVER_FILLED = -1L;

    /** Пора ли заново бросать лут при открытии контейнера. */
    public static boolean isDue(long now, long nextRefillTick) {
        return nextRefillTick < 0L || now >= nextRefillTick;
    }

    /** Когда в следующий раз можно обновить лут, если заполнили сейчас. */
    public static long nextRefillAfter(long now, int respawnTicks) {
        return now + respawnTicks;
    }

    /** Сколько тиков осталось до обновления (0, если уже можно). */
    public static long ticksUntil(long now, long nextRefillTick) {
        if (nextRefillTick < 0L) {
            return 0L;
        }
        return Math.max(0L, nextRefillTick - now);
    }

    private RespawnClock() {
    }
}
