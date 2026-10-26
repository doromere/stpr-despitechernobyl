package ru.despitechernobyl.core.anomaly;

/**
 * Вид аномалии «Кисель»: цвета двух видов, огибающие оживления и положение пузырей. Числа без Minecraft, рисует клиент
 * ({@code KisselRenderer}). Лужа в покое тихо живёт: края медленно «дышат», жилки светятся неровно, со дна поднимаются пузыри
 * (растут, всплывают к поверхности, лопаются со вспышкой). Когда в луже кто-то есть, она «закипает»: пузырей больше, жилки ярче.
 * Всё считается плавно от времени, без случайных перебросов по кадрам (то же правило, что у остальных аномалий).
 */
public final class KisselLook {

    /** Сколько пузырей считается для лужи (в каждый момент видна часть из них). */
    public static final int BUBBLES = 9;
    /** За сколько секунд «кипение» нарастает, когда в луже кто-то есть, и за сколько стихает после. */
    public static final double STIR_RISE_SECONDS = 0.5;
    public static final double STIR_FALL_SECONDS = 2.5;

    private KisselLook() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    /**
     * Цвет свечения вида: зелёный {@code (0.45, 1.0, 0.12)} или бирюзовый {@code (0.12, 0.95, 1.0)}.
     *
     * @param cyan бирюзовая ли лужа
     */
    public static double[] glowColor(boolean cyan) {
        return cyan ? new double[] {0.12, 0.95, 1.0} : new double[] {0.45, 1.0, 0.12};
    }

    /**
     * «Кипение» 0..1 по времени {@code since} (секунд) с последнего касания: быстро нарастает до 1 и держится, пока касания идут, и плавно
     * стихает после. Отрицательное {@code since} значит, что касаний ещё не было.
     */
    public static double stir(double sinceTouch) {
        if (sinceTouch < 0.0) {
            return 0.0;
        }
        return 1.0 - smooth(sinceTouch / STIR_FALL_SECONDS);
    }

    /** Плавное нарастание кипения в начале: 0 в момент первого касания, 1 через {@link #STIR_RISE_SECONDS}. */
    public static double stirRise(double sinceFirstTouch) {
        return smooth(sinceFirstTouch / STIR_RISE_SECONDS);
    }

    /** Общая яркость жилок и свечения: тихое «дыхание» в покое (0.8..1.0), при кипении ярче (до 1.2). */
    public static double glow(double time, long seed, double stir) {
        double p = AnomalyNoise.rand(seed, 1, 501) * Math.PI * 2.0;
        double q = AnomalyNoise.rand(seed, 2, 502) * Math.PI * 2.0;
        double breath = 0.9 + 0.07 * Math.sin(time * 0.9 + p) + 0.03 * Math.sin(time * 2.3 + q);
        return breath * (1.0 + 0.2 * smooth(stir));
    }

    /** Во сколько раз быстрее идёт жизнь пузырей при полном кипении (клиент накапливает по этому множителю свои «часы пузырей»). */
    public static double bubbleSpeed(double stir) {
        return 1.0 + 1.1 * smooth(stir);
    }

    /** Пузырь: положение в долях радиуса лужи и размер. */
    public static final class Bubble {
        public double x;
        public double z;
        /** Радиус пузыря в долях радиуса лужи. */
        public double size;
        /** Возраст 0..1 (0 рождение, 1 лопнул). */
        public double age;
        /** Вспышка лопания 0..1 (только в конце жизни). */
        public double pop;
    }

    /**
     * Считает пузырь {@code i} в момент {@code phase} (часы пузырей: идут как время, но быстрее при кипении). У каждого пузыря своя «жизнь»
     * (период 2.2..4.6 с), которая повторяется с новым случайным местом; примерно в третьей части циклов пузыря нет (пауза), поэтому они
     * не лопаются в такт. Размер в начале и в конце жизни нулевой: пузырь вспухает, на миг раздувается и лопается со вспышкой, без скачков.
     *
     * @return false, если пузыря сейчас нет
     */
    public static boolean bubble(Bubble out, long seed, int i, double phase) {
        double life = 2.2 + 2.4 * AnomalyNoise.rand(seed, i, 511);
        double u = phase / life + AnomalyNoise.rand(seed, i, 512);
        long gen = (long) Math.floor(u);
        double a = u - gen;
        long gs = seed + gen * 0x9E3779B97F4A7C15L;
        if (AnomalyNoise.rand(gs, i, 513) > 0.7) {
            return false;
        }
        double ang = AnomalyNoise.rand(gs, i, 514) * Math.PI * 2.0;
        double rad = Math.sqrt(AnomalyNoise.rand(gs, i, 515)) * 0.78;
        double drift = 0.03 * Math.sin(phase * 0.7 + i);
        out.x = Math.cos(ang) * rad + drift;
        out.z = Math.sin(ang) * rad - drift;
        double maxSize = 0.07 + 0.09 * AnomalyNoise.rand(gs, i, 516);
        out.age = a;
        if (a < POP_START) {
            out.size = maxSize * smooth(a / POP_START);
            out.pop = 0.0;
        } else {
            double p = (a - POP_START) / (1.0 - POP_START);
            out.size = maxSize * (1.0 + 0.5 * p) * (1.0 - p * p);
            out.pop = Math.sin(Math.PI * p);
        }
        return true;
    }

    /** Возраст, с которого пузырь лопается. */
    public static final double POP_START = 0.78;
}
