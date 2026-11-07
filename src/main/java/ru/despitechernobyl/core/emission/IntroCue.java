package ru.despitechernobyl.core.emission;

/**
 * Когда включать вступление выброса (нарастание, которое должно закончиться ровно на начале волны, где звучит первый удар).
 * Решение принимается по оставшемуся до волны времени в предупреждении 2 и длине файла вступления. Это правила (ядро): без Minecraft.
 */
public final class IntroCue {

    /** Что делать на этом шаге. */
    public enum Decision {
        /** Ещё рано: до волны больше, чем длится вступление. */
        WAIT,
        /** Пора включать. */
        PLAY,
        /** Не включать совсем: файла нет или игрок зашёл слишком поздно, вступление не успеет закончиться к волне. */
        SKIP
    }

    /** Запас на то, что проверка идёт раз в тик (0.05 с): вступление включается чуть раньше расчёта, а не позже. */
    static final double EARLY_SECONDS = 0.05;
    /** Насколько можно опоздать (зашли посреди предупреждения), чтобы вступление ещё имело смысл; дальше пропускаем. */
    static final double LATE_SECONDS = 3.0;

    private IntroCue() {
    }

    /**
     * @param secondsLeft  сколько секунд осталось до начала волны
     * @param introSeconds длина файла вступления (меньше или равно нулю: файла нет)
     */
    public static Decision decide(double secondsLeft, double introSeconds) {
        if (!(introSeconds > 0.0)) {
            return Decision.SKIP;
        }
        if (secondsLeft > introSeconds + EARLY_SECONDS) {
            return Decision.WAIT;
        }
        if (secondsLeft >= introSeconds - LATE_SECONDS) {
            return Decision.PLAY;
        }
        return Decision.SKIP;
    }
}
