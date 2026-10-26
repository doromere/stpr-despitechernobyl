package ru.despitechernobyl.core.anomaly;

/**
 * Вид аномалии «Кисель»: цвета, огибающие оживления и положение мелких пузырей. Числа без Минекрафта, рисует клиент ({@code KisselRenderer}).
 * <p>
 * Референс автора (видео из S.T.A.L.K.E.R. 2): кисель это не гель с неоновыми жилками, а матовая серно-жёлтая плёнка на земле: рваные пятна
 * разной толщины, тёмные проплешины, сквозь которые видна грязь, по краю лёгкая дымка. Плёнка очень насыщенная (почти нет синего), но тёмная:
 * самые яркие места около 65% яркости, типичные 40%, проплешины совсем тёмные. Поэтому здесь нет белых бликов и «неона».
 * Плёнка медленно «кипит»: рисунок пятен течёт (шейдер), изредка вздуваются и лопаются мелкие пузыри. Когда в луже кто-то есть, течение и
 * пузыри ускоряются (кипение), яркость почти не меняется. Всё считается плавно от времени, без случайных перебросов по кадрам.
 */
public final class KisselLook {

    /** Сколько пузырей считается для лужи (в каждый момент видна часть из них). */
    public static final int BUBBLES = 12;
    /** За сколько секунд «кипение» нарастает, когда в луже кто-то есть, и за сколько стихает после. */
    public static final double STIR_RISE_SECONDS = 0.5;
    public static final double STIR_FALL_SECONDS = 2.5;
    /** Возраст, до которого пузырь вспухает; потом лопается (быстро) и расходится кольцо ряби. */
    public static final double BURST_START = 0.70;
    public static final double BURST_END = 0.78;
    public static final double RING_START = 0.72;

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
     * Цвета плёнки (обычные, не предумноженные): {@code [0]} яркие места (самая толстая плёнка), {@code [1]} средние, {@code [2]} тёмные
     * (тонкая плёнка, смешанная с грязью). Жёлтый снят с кадров референса (красный и зелёный почти поровну, синего почти нет, оттенок
     * 50..56 градусов); бирюзовый того же построения, но по цвету холодный.
     *
     * @param cyan бирюзовый ли вид
     */
    public static double[][] palette(boolean cyan) {
        if (cyan) {
            return new double[][] {{0.03, 0.60, 0.58}, {0.03, 0.37, 0.38}, {0.015, 0.18, 0.19}};
        }
        return new double[][] {{0.655, 0.615, 0.027}, {0.41, 0.35, 0.027}, {0.23, 0.18, 0.016}};
    }

    /**
     * «Кипение» 0..1 по времени {@code sinceTouch} (секунд) с последнего касания: сразу 1 и плавно стихает после. Отрицательное значение
     * значит, что касаний ещё не было.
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

    /** Множитель яркости плёнки: едва заметное «дыхание» (0.93..1.0), при кипении чуть ярче (до 1.06). */
    public static double glow(double time, long seed, double stir) {
        double p = AnomalyNoise.rand(seed, 1, 501) * Math.PI * 2.0;
        double q = AnomalyNoise.rand(seed, 2, 502) * Math.PI * 2.0;
        double breath = 0.965 + 0.03 * Math.sin(time * 0.7 + p) + 0.015 * Math.sin(time * 1.9 + q);
        return breath * (1.0 + 0.06 * smooth(stir));
    }

    /** Во сколько раз быстрее идёт течение и жизнь пузырей при полном кипении (клиент накапливает по этому множителю свои «часы»). */
    public static double bubbleSpeed(double stir) {
        return 1.0 + 1.0 * smooth(stir);
    }

    /** Пузырь: положение в долях радиуса лужи, размеры в блоках (вздутие 6..13 см). */
    public static final class Bubble {
        public double x;
        public double z;
        /** Радиус вздувшегося пузыря, блоков (после лопания 0). */
        public double size;
        /** Возраст 0..1 (0 рождение, 1 конец ряби). */
        public double age;
        /** Радиус кольца ряби после лопания, блоков (0, пока пузырь цел). */
        public double ring;
        /** Заметность кольца 0..1. */
        public double ringAlpha;
    }

    /**
     * Считает пузырь {@code i} в момент {@code phase} (часы пузырей: идут как время, но быстрее при кипении). У каждого пузыря своя «жизнь»
     * (период 3..6.5 с), которая повторяется с новым случайным местом; больше чем в трети циклов пузыря нет (пауза), поэтому они редкие.
     * Пузырь медленно вздувается (70% жизни), быстро раздувается и лопается (8%), после этого расходится слабое кольцо ряби. Размер в
     * начале и в конце жизни нулевой, без скачков.
     *
     * @return false, если пузыря сейчас нет
     */
    public static boolean bubble(Bubble out, long seed, int i, double phase) {
        double life = 3.0 + 3.5 * AnomalyNoise.rand(seed, i, 511);
        double u = phase / life + AnomalyNoise.rand(seed, i, 512);
        long gen = (long) Math.floor(u);
        double a = u - gen;
        long gs = seed + gen * 0x9E3779B97F4A7C15L;
        if (AnomalyNoise.rand(gs, i, 513) > 0.62) {
            return false;
        }
        double ang = AnomalyNoise.rand(gs, i, 514) * Math.PI * 2.0;
        double rad = Math.sqrt(AnomalyNoise.rand(gs, i, 515)) * 0.80;
        out.x = Math.cos(ang) * rad;
        out.z = Math.sin(ang) * rad;
        double max = 0.06 + 0.07 * AnomalyNoise.rand(gs, i, 516);
        out.age = a;
        if (a < BURST_START) {
            out.size = max * smooth(a / BURST_START);
        } else if (a < BURST_END) {
            double p = (a - BURST_START) / (BURST_END - BURST_START);
            out.size = max * (1.0 + 0.25 * p) * (1.0 - p * p);
        } else {
            out.size = 0.0;
        }
        if (a >= RING_START) {
            double p = (a - RING_START) / (1.0 - RING_START);
            out.ring = max * 1.1 + p * (0.30 + max);
            out.ringAlpha = smooth(p / 0.12) * Math.pow(1.0 - p, 1.5);
        } else {
            out.ring = 0.0;
            out.ringAlpha = 0.0;
        }
        return true;
    }
}
