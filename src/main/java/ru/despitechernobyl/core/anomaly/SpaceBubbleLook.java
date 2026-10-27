package ru.despitechernobyl.core.anomaly;

/**
 * Числа вида «Пространственного пузыря» без Minecraft: сглаживание заряда, вспышка при переносе, «дыхание» шара. Рисует клиент
 * ({@code SpaceBubbleRenderer}); всё гладкое по времени (тесты {@code SpaceBubbleLookTest}).
 */
public final class SpaceBubbleLook {

    /** Сколько секунд длится вспышка шара при уходе вошедшего. */
    public static final double FLASH_SECONDS = 0.7;
    /** Сколько секунд держится вспышка в точке выхода. */
    public static final double ARRIVE_SECONDS = 0.9;
    /** Как быстро растёт заряд на экране (доля в секунду) и как быстро спадает, когда события заряда перестали приходить. */
    public static final double CHARGE_RISE = 5.0;
    public static final double CHARGE_FALL = 2.2;
    /** Через сколько секунд без сообщений сервера считаем, что внутри никого нет. */
    public static final double CHARGE_TIMEOUT = 0.25;

    private SpaceBubbleLook() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        double t = clamp01(x);
        return t * t * (3.0 - 2.0 * t);
    }

    /**
     * Один шаг сглаживания заряда: {@code current} движется к {@code target} со скоростью {@link #CHARGE_RISE} или {@link #CHARGE_FALL} (доля в
     * секунду), поэтому заряд не прыгает, даже если сообщения сервера приходят редко.
     */
    public static double approach(double current, double target, double dt) {
        if (target > current) {
            return Math.min(target, current + CHARGE_RISE * dt);
        }
        return Math.max(target, current - CHARGE_FALL * dt);
    }

    /** Вспышка шара {@code t} секунд после ухода вошедшего: быстро вспыхивает (0.08 с), потом гаснет к {@link #FLASH_SECONDS}. */
    public static double flash(double t) {
        if (t < 0.0 || t >= FLASH_SECONDS) {
            return 0.0;
        }
        if (t < 0.08) {
            return smooth(t / 0.08);
        }
        double k = 1.0 - smooth((t - 0.08) / (FLASH_SECONDS - 0.08));
        return k * k;
    }

    /** Вспышка в точке выхода {@code t} секунд после прибытия. */
    public static double arrive(double t) {
        if (t < 0.0 || t >= ARRIVE_SECONDS) {
            return 0.0;
        }
        if (t < 0.05) {
            return smooth(t / 0.05);
        }
        double k = 1.0 - smooth((t - 0.05) / (ARRIVE_SECONDS - 0.05));
        return k * k;
    }

    /** Белая вспышка экрана у телепортируемого игрока: нарастает за 0.12 с до полной (пока он «в пути»), потом гаснет за 0.6 с после прибытия. */
    public static double screenFlash(double sinceDepart, double sinceArrive) {
        if (sinceDepart < 0.0) {
            return 0.0;
        }
        double rise = smooth(sinceDepart / 0.12);
        if (sinceArrive < 0.0) {
            return rise;
        }
        return rise * (1.0 - smooth(sinceArrive / 0.6));
    }

    /** Белая пелена экрана у того, кто заряжается внутри шара: растёт с зарядом (до 0.4). */
    public static double screenCharge(double charge) {
        double c = clamp01(charge);
        return 0.4 * c * c;
    }

    /** «Дыхание» радиуса шара: ±1.5% медленно, у каждого шара своя фаза. */
    public static double breath(double time, long seed) {
        double ph = AnomalyNoise.rand(seed, 0, 501) * 6.2832;
        return 1.0 + 0.015 * Math.sin(time * 1.3 + ph) + 0.006 * Math.sin(time * 3.1 + ph * 2.0);
    }

    /** Как заряд сжимает шар: к концу задержки шар сжимается на 6% и дрожит чуть сильнее. */
    public static double chargeScale(double charge) {
        double c = clamp01(charge);
        return 1.0 - 0.06 * c * c;
    }
}
