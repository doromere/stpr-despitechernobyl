package ru.despitechernobyl.core.anomaly;

/**
 * Плавные огибающие ударной волны гравитационных аномалий (Воронка, Трамплин): после срабатывания по воздуху идёт кольцо, искажение
 * вокруг усиливается, у Воронки вспыхивает купол дымки. Раньше всё это выключалось одним скачком в конце волны; здесь каждая величина
 * приходит к нулю сама (проверяют тесты {@code GravityWaveTest}: нет скачков на стыках). Без Minecraft: время в секундах от срабатывания.
 */
public final class GravityWave {

    /** Сколько секунд кольцо идёт от центра к краю. */
    public static final double RING_SECONDS = 1.1;
    /** Сколько секунд после ухода кольца искажение и дымка ещё затухают. */
    public static final double TAIL_SECONDS = 0.8;
    /** Полная длительность волны вместе с хвостом. */
    public static final double TOTAL_SECONDS = RING_SECONDS + TAIL_SECONDS;
    /** За сколько секунд закрутка Воронки утихает после разряда. */
    public static final double SWIRL_FADE_SECONDS = 1.6;

    private GravityWave() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        double t = clamp01(x);
        return t * t * (3.0 - 2.0 * t);
    }

    /** Положение кольца 0..1 (от центра к краю зоны) или -1, если кольца нет. */
    public static double ringPhase(double t) {
        if (t < 0.0 || t > RING_SECONDS) {
            return -1.0;
        }
        return t / RING_SECONDS;
    }

    /** Сила кольца 0..1 при положении {@code phase}: плавно появляется у центра и гаснет к 90% пути, не дойдя до края (в нуле на обоих концах). */
    public static double ringGain(double phase) {
        if (phase < 0.0) {
            return 0.0;
        }
        return smooth(phase / 0.12) * (1.0 - smooth((phase - 0.4) / 0.5));
    }

    /** Насколько искажение усилено волной, 0..1: полное, пока идёт кольцо, потом плавно до нуля за хвост. */
    public static double boost(double t) {
        if (t < 0.0 || t >= TOTAL_SECONDS) {
            return 0.0;
        }
        if (t <= RING_SECONDS) {
            return 1.0;
        }
        return 1.0 - smooth((t - RING_SECONDS) / TAIL_SECONDS);
    }

    /** Вспышка купола дымки при разряде, 0..1: сразу полная, плавно гаснет к концу волны. */
    public static double domeFlash(double t) {
        if (t < 0.0 || t >= TOTAL_SECONDS) {
            return 0.0;
        }
        double k = 1.0 - smooth(t / TOTAL_SECONDS);
        return k * k;
    }

    /** Закрутка Воронки после разряда: от уровня {@code from} (на момент разряда) плавно до нуля за {@link #SWIRL_FADE_SECONDS}. */
    public static double swirlAfterDischarge(double from, double t) {
        if (t <= 0.0) {
            return from;
        }
        return from * (1.0 - smooth(t / SWIRL_FADE_SECONDS));
    }

    /**
     * Сила «ударного импульса» купола дымки Воронки 0..1 (по записи-референсу автора): в тихом состоянии раз в две секунды вспыхивает
     * слабый короткий импульс, после срабатывания импульсы частые и сильнее. Два ритма смешиваются по заряду {@code charge} (0..1), поэтому
     * при зарядке и при утихании после разряда нет скачка; {@code flash} это вспышка разряда ({@link #domeFlash}).
     *
     * @param now    время в секундах
     * @param offset сдвиг фазы (у каждой воронки свой, чтобы соседние не мигали в такт)
     */
    public static double shock(double charge, double now, double offset, double flash) {
        double idle = beat(now, offset, 2.0, 0.85, 5.0);
        double active = beat(now, offset, 0.75, 0.8 + 0.2 * clamp01(charge), 7.0);
        double c = clamp01(charge * 4.0);
        return clamp01(Math.max(idle * (1.0 - c) + active * c, flash));
    }

    private static double beat(double now, double offset, double period, double base, double decay) {
        double u = (((now + offset) % period) + period) % period;
        double env = u < 0.06 ? u / 0.06 : Math.exp(-(u - 0.06) * decay);
        return base * env;
    }
}
