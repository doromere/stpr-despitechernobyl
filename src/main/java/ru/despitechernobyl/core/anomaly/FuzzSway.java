package ru.despitechernobyl.core.anomaly;

/**
 * Колыхание модели «Жгучего пуха»: пух висит на потолке, и его свободный конец очень медленно и едва заметно качается туда-сюда (как занавес на сквозняке).
 * Числа без Minecraft, считает и рисует клиент ({@code FuzzRenderer}).
 * <p>
 * Верх (у потолка) стоит на месте, чем ниже, тем сильнее смещение ({@code h^1.5}, где {@code h} это доля длины от потолка вниз). Главное качание идёт по
 * одной горизонтальной линии (период 6.5 с), к нему добавлено слабое поперечное с другим периодом (4.1 с), поэтому движение не механическое. Размах на
 * свободном конце около 3% длины (у столба в 5 блоков это 15 см). Отдельно есть мелкое дрожание волокон: у каждой вершины своя фаза от её места,
 * поэтому соседние полосы движутся не в такт. Всё считается плавно от времени (проверяют тесты {@code FuzzSwayTest}).
 */
public final class FuzzSway {

    /** Период главного качания, секунд. */
    public static final double PERIOD = 6.5;
    /** Период слабого поперечного качания, секунд. */
    public static final double PERIOD2 = 4.1;
    /** Насколько сильно поперечное качание относительно главного. */
    public static final double CROSS = 0.35;
    /** Размах свободного конца в блоках на каждый блок длины столба (длина 5 даёт 15 см). */
    public static final double AMPLITUDE_PER_BLOCK = 0.03;
    /** Размах дрожания волокон в блоках на каждый блок длины у свободного конца. */
    public static final double FLUTTER_PER_BLOCK = 0.003;

    private FuzzSway() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    /** Размах свободного конца для столба длины {@code length} блоков. */
    public static double amplitude(double length) {
        return AMPLITUDE_PER_BLOCK * length;
    }

    /**
     * «Ведущее» качание в момент {@code time}: {@code out[0]} и {@code out[1]} это направление и величина по x и по z в долях размаха (от -1.35 до 1.35). Считается
     * один раз за кадр, а смещение каждой вершины это число, умноженное на размах и {@link #bend}.
     *
     * @param seed зерно столба (у каждого своё направление качания и своя фаза)
     * @param time часы качания, секунд (при касании идут быстрее)
     */
    public static void drive(double[] out, long seed, double time) {
        double theta = AnomalyNoise.rand(seed, 1, 801) * Math.PI;
        double p1 = AnomalyNoise.rand(seed, 2, 802) * Math.PI * 2.0;
        double p2 = AnomalyNoise.rand(seed, 3, 803) * Math.PI * 2.0;
        double main = Math.sin(Math.PI * 2.0 * time / PERIOD + p1);
        double cross = CROSS * Math.sin(Math.PI * 2.0 * time / PERIOD2 + p2);
        double c = Math.cos(theta);
        double s = Math.sin(theta);
        out[0] = main * c - cross * s;
        out[1] = main * s + cross * c;
    }

    /** Доля размаха на доле длины {@code h} (0 у потолка, 1 на свободном конце): 0 вверху, растёт плавно. */
    public static double bend(double h) {
        return Math.pow(clamp01(h), 1.5);
    }

    /** Смещение точки на доле длины {@code h} (блоков): {@code out[0]} по x, {@code out[1]} по z. */
    public static void offset(double[] out, long seed, double time, double h, double length) {
        drive(out, seed, time);
        double k = amplitude(length) * bend(h);
        out[0] *= k;
        out[1] *= k;
    }

    /**
     * Мелкое дрожание волокон в точке модели {@code (x, z)} на доле длины {@code h}: у каждого места своя фаза, поэтому полосы дрожат не в такт.
     * {@code out[0]} по x, {@code out[1]} по z, блоков; наверху ноль.
     */
    public static void flutter(double[] out, double time, double x, double z, double h, double length) {
        double a = FLUTTER_PER_BLOCK * length * clamp01(h);
        double psi = 2.1 * time + 6.1 * x + 4.7 * z;
        out[0] = a * Math.cos(psi);
        out[1] = a * Math.sin(0.9 * psi + 1.0);
    }
}
