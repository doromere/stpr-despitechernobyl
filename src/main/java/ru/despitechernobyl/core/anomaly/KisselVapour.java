package ru.despitechernobyl.core.anomaly;

/**
 * Дымка над киселём: тонкие желтоватые пряди пара, которые лениво поднимаются над краем лужи и тают (как на видео-референсе, где по границе
 * плёнки поднимается лёгкий туман). Каждая прядь это мягкий клуб: рождается невидимым у плёнки, чуть вырастает, поднимается и растворяется.
 * Всё считается гладко от времени и номера пряди, без хранения состояния: новая «жизнь» пряди (новое место) начинается, когда она ещё
 * невидима, поэтому скачков нет (проверяют тесты {@code KisselVapourTest}). Рисует клиент ({@code KisselRenderer}): положения в долях
 * радиуса лужи, размеры в блоках.
 */
public final class KisselVapour {

    /** Сколько прядей может быть у самой большой лужи. */
    public static final int MAX_WISPS = 28;
    /** Сколько кадров (форм клуба) в атласе {@code kissel_mist.png}. */
    public static final int FRAMES = 4;

    private KisselVapour() {
    }

    /** Одна прядь в данный момент. */
    public static final class Wisp {
        /** Положение в долях радиуса лужи. */
        public double x;
        public double z;
        /** Высота центра над землёй, блоков. */
        public double y;
        /** Полуширина клуба, блоков (высота такая же). */
        public double halfWidth;
        /** Непрозрачность 0..1 (низкая: это лёгкая дымка). */
        public double alpha;
        /** Форма клуба в атласе 0..{@link #FRAMES}-1. */
        public int frame;
        public boolean flip;
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    /** Сколько прядей показывать у лужи радиуса {@code radius} (больше площадь, больше дымки). */
    public static int count(int radius) {
        return Math.min(MAX_WISPS, 8 + 5 * Math.max(1, radius));
    }

    /**
     * Считает прядь {@code i} в момент {@code time} (часы дымки: идут как время, чуть быстрее при кипении).
     *
     * @param level насколько сильна дымка 0..1 (для плавного появления на расстоянии и при кипении)
     * @return false, если пряди сейчас нет
     */
    public static boolean wisp(Wisp out, long seed, int i, double time, double level) {
        double life = 5.0 + 4.0 * AnomalyNoise.rand(seed, i, 601);
        double u = time / life + AnomalyNoise.rand(seed, i, 602);
        long gen = (long) Math.floor(u);
        double a = u - gen;
        long gs = seed + gen * 0x9E3779B97F4A7C15L;
        double ang = AnomalyNoise.rand(gs, i, 603) * Math.PI * 2.0;
        // дымка над плёнкой и у её границы (дальше края не уходит, иначе пряди висят отдельно от лужи)
        double rad = 0.15 + 0.78 * Math.sqrt(AnomalyNoise.rand(gs, i, 604));
        double sway = 0.05 * Math.sin(time * 0.35 + i * 1.7);
        double drift = 0.10 * a; // пряди сносит в сторону, пока поднимаются
        double dir = AnomalyNoise.rand(gs, i, 605) * Math.PI * 2.0;
        out.x = Math.cos(ang) * rad + Math.cos(dir) * drift + sway;
        out.z = Math.sin(ang) * rad + Math.sin(dir) * drift - sway;
        double rise = 0.25 + 0.40 * AnomalyNoise.rand(gs, i, 606);
        out.y = 0.06 + rise * Math.pow(a, 0.8);
        out.halfWidth = (0.30 + 0.35 * AnomalyNoise.rand(gs, i, 607)) * (0.7 + 0.5 * Math.pow(a, 0.6));
        double peak = 0.10 + 0.12 * AnomalyNoise.rand(gs, i, 608);
        out.alpha = peak * level * smooth(a / 0.22) * (1.0 - smooth((a - 0.40) / 0.60));
        out.frame = (int) (AnomalyNoise.rand(gs, i, 609) * FRAMES) % FRAMES;
        out.flip = AnomalyNoise.rand(gs, i, 610) < 0.5;
        return out.alpha > 0.002;
    }
}
