package ru.despitechernobyl.core.anomaly;

/** Числа вида «Маятника» без Минекрафта: вспышка волны при ударе, сила «передней кромки» по скорости (тесты {@code PendulumLookTest}). */
public final class PendulumLook {

    /** Сколько секунд волна ярче обычного после удара по кому-то. */
    public static final double HIT_SECONDS = 0.45;

    private PendulumLook() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        double t = clamp01(x);
        return t * t * (3.0 - 2.0 * t);
    }

    /** Вспышка волны через {@code t} секунд после удара: быстро вспыхивает и плавно гаснет к нулю. */
    public static double hitFlare(double t) {
        if (t < 0.0 || t >= HIT_SECONDS) {
            return 0.0;
        }
        if (t < 0.05) {
            return smooth(t / 0.05);
        }
        double k = 1.0 - smooth((t - 0.05) / (HIT_SECONDS - 0.05));
        return k * k;
    }

    /** Насколько ярко и вытянуто идёт волна: 0.25 у концов (почти стоит), 1 в середине, где она быстрее всего. */
    public static double speedFactor(double velocity, double maxSpeed) {
        if (maxSpeed <= 1.0e-9) {
            return 0.25;
        }
        return 0.25 + 0.75 * smooth(Math.abs(velocity) / maxSpeed);
    }

    /** Полупрозрачность следа на земле под волной 0..1: заметнее в середине, у концов слабее. */
    public static double groundGlow(double speedFactor) {
        return 0.04 + 0.10 * clamp01(speedFactor);
    }
}
