package ru.despitechernobyl.core.anomaly;

/**
 * Внешний вид «Жарки» по видео-референсу автора (геймплей Stalker 2): ритм и форма пламени как числа, без Minecraft; рисует клиент ({@code FryFlames}).
 * <p>
 * Что видно в референсе после срабатывания (время {@code t} в секундах от начала горения):
 * <ul>
 * <li>0..0.15: у земли вспыхивает искра, и столб огня за долю секунды вырастает почти на полную высоту;</li>
 * <li>0.1..0.7: вверху яркий огненный шар (бело-жёлтое ядро, рваные оранжевые края);</li>
 * <li>0.5..1.1: шар оседает, остаётся тонкая струя («копьё»: узкая у земли, шире в верхней трети, рваный кончик);</li>
 * <li>1.1..1.5: струя отрывается от земли (низ поднимается) и гаснет;</li>
 * <li>дальше несколько секунд тлеют угольки на земле.</li>
 * </ul>
 * Перед горением короткий разогрев (земля краснеет, воздух дрожит), в покое почти тихо: угольки тлеют, изредка вспыхивают маленькие язычки.
 * Всё, что движется (мерцание, раскачка, угольки, язычки), считается гладко от времени, а не от номера кадра, поэтому на любой частоте кадров
 * нет «слайд-шоу» (то же правило, что у покоя «Электры»; плавность проверяют тесты {@code FryLookTest}).
 */
public final class FryLook {

    /** Сколько секунд после начала горения видно пламя (потом остаются только угольки). */
    public static final double ERUPT_SECONDS = 1.5;
    /** Сколько секунд после пламени тлеют угольки и затухает свет. */
    public static final double AFTERGLOW_SECONDS = 4.0;
    /** За сколько секунд клиент разогревает картинку перед горением (не обязано совпадать с настройкой сервера). */
    public static final double CHARGE_SECONDS = 0.6;
    /** Сколько язычков живёт в покое одновременно (по одному на дорожку). */
    public static final int LANES = 2;

    private FryLook() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * clamp01(t);
    }

    // ---------- горение: огибающие по времени t от начала горения

    /** Высота столба в долях полной: быстрый рывок вверх, потом медленный рост до полной, в конце верх чуть опускается. */
    public static double height(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        if (t < 0.14) {
            double x = t / 0.14;
            return 0.70 * (1.0 - (1.0 - x) * (1.0 - x));
        }
        if (t < 0.5) {
            return lerp(0.70, 0.92, smooth((t - 0.14) / 0.36));
        }
        if (t < 1.1) {
            return lerp(0.92, 1.0, (t - 0.5) / 0.6);
        }
        return lerp(1.0, 0.75, smooth((t - 1.1) / 0.4));
    }

    /** Насколько оторвался от земли низ струи (доля длины): 0 пока горит ровно, к концу поднимается до 1, и струя исчезает. */
    public static double lift(double t) {
        if (t <= 1.1) {
            return 0.0;
        }
        return smooth((t - 1.1) / 0.4);
    }

    /** Сила огненного шара: мгновенно вспыхивает, держится и оседает к 0.75 с. */
    public static double fireball(double t) {
        if (t <= 0.0 || t >= 0.75) {
            return 0.0;
        }
        if (t < 0.06) {
            return smooth(t / 0.06);
        }
        if (t < 0.3) {
            return 1.0;
        }
        return 1.0 - smooth((t - 0.3) / 0.45);
    }

    /** Сила тонкой струи: нарастает за 0.1 с, горит ровно, гаснет вместе с отрывом от земли. */
    public static double jet(double t) {
        if (t <= 0.0 || t >= ERUPT_SECONDS) {
            return 0.0;
        }
        if (t < 0.1) {
            return smooth(t / 0.1);
        }
        if (t < 1.1) {
            return 1.0;
        }
        return 1.0 - smooth((t - 1.1) / 0.4);
    }

    /** Ширина пламени в долях базовой: шар широкий, струя узкая. */
    public static double widthFactor(double t) {
        if (t < 0.3) {
            return lerp(0.8, 1.35, smooth(t / 0.3));
        }
        if (t < 0.8) {
            return lerp(1.35, 0.55, smooth((t - 0.3) / 0.5));
        }
        if (t < ERUPT_SECONDS) {
            return lerp(0.55, 0.45, (t - 0.8) / (ERUPT_SECONDS - 0.8));
        }
        return 0.45;
    }

    /** Тёплый свет вокруг пламени: вспышка, плавный спад и послесвечение угольков. */
    public static double light(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        if (t < 0.05) {
            return smooth(t / 0.05);
        }
        if (t < 0.3) {
            return 1.0;
        }
        if (t < 1.1) {
            return lerp(1.0, 0.55, (t - 0.3) / 0.8);
        }
        if (t < ERUPT_SECONDS) {
            return lerp(0.55, 0.25, (t - 1.1) / (ERUPT_SECONDS - 1.1));
        }
        if (t < ERUPT_SECONDS + AFTERGLOW_SECONDS) {
            return lerp(0.25, 0.0, smooth((t - ERUPT_SECONDS) / AFTERGLOW_SECONDS));
        }
        return 0.0;
    }

    /** Насколько ярко тлеют угольки на земле: разгораются за полсекунды, держатся и медленно остывают. */
    public static double embers(double t) {
        if (t <= 0.1) {
            return 0.0;
        }
        if (t < 0.6) {
            return smooth((t - 0.1) / 0.5);
        }
        if (t < ERUPT_SECONDS) {
            return 1.0;
        }
        if (t < ERUPT_SECONDS + AFTERGLOW_SECONDS) {
            return 1.0 - smooth((t - ERUPT_SECONDS) / AFTERGLOW_SECONDS);
        }
        return 0.0;
    }

    /**
     * Сила марева (дрожание воздуха): в покое 0.35, при разогреве растёт до 1.4, при горении 1.4..2.2..1.8, после горения за три секунды
     * возвращается к 0.35. Без скачков на стыках (в конце разогрева и в начале горения оба равны 1.4).
     *
     * @param charge доля разогрева 0..1 (0, если не греется)
     * @param t      секунд от начала горения или отрицательное, если горения нет
     */
    public static double heat(double charge, double t) {
        if (t < 0.0) {
            return 0.35 + 1.05 * smooth(charge);
        }
        if (t < 0.3) {
            return lerp(1.4, 2.2, t / 0.3);
        }
        if (t < ERUPT_SECONDS) {
            return lerp(2.2, 1.8, (t - 0.3) / (ERUPT_SECONDS - 0.3));
        }
        if (t < ERUPT_SECONDS + 3.0) {
            return lerp(1.8, 0.35, smooth((t - ERUPT_SECONDS) / 3.0));
        }
        return 0.35;
    }

    // ---------- форма и движение пламени (гладкие функции времени)

    /**
     * Ширина языка пламени вдоль высоты {@code h} (0 у земли, 1 на кончике), 0..1: у земли почти ноль (струя узкая), максимум около 55% высоты,
     * к кончику снова сходит на нет. Так выглядит «копьё» в референсе.
     */
    public static double tongueShape(double h) {
        h = clamp01(h);
        return Math.pow(Math.sin(Math.PI * Math.pow(h, 1.16)), 0.9);
    }

    /** Мерцание яркости, множитель около 0.87..1.05: два гладких колебания (6 и 9.5 раз в секунду), у каждого языка своя фаза по {@code seed}. */
    public static double flicker(double time, long seed) {
        double p1 = AnomalyNoise.rand(seed, 1, 301) * Math.PI * 2.0;
        double p2 = AnomalyNoise.rand(seed, 2, 302) * Math.PI * 2.0;
        return 0.96 + 0.06 * Math.sin(time * Math.PI * 2.0 * 6.0 + p1) + 0.04 * Math.sin(time * Math.PI * 2.0 * 9.5 + p2);
    }

    /** Боковое смещение языка пламени на высоте {@code h} (в блоках, до 0.35): растёт к кончику, гладко колышется (около 1.5 раза в секунду). */
    public static double sway(double h, double time, long seed, int tongue) {
        double p = AnomalyNoise.rand(seed, tongue, 303) * Math.PI * 2.0;
        double w = 1.2 + 0.8 * AnomalyNoise.rand(seed, tongue, 304);
        return 0.35 * Math.pow(clamp01(h), 1.3) * Math.sin(time * Math.PI * 2.0 * w * 0.8 + 2.4 * h + p);
    }

    /** Рваность края: множитель ширины около 0.8..1.2 вдоль высоты, гладко меняется во времени. */
    public static double edge(double h, double time, long seed, int tongue) {
        double p = AnomalyNoise.rand(seed, tongue, 305) * Math.PI * 2.0;
        return 1.0 + 0.12 * Math.sin(time * 7.0 + h * 9.0 + p) + 0.08 * Math.sin(time * 11.0 - h * 17.0 + 1.7 * p);
    }

    // ---------- покой

    /** Период одного язычка на дорожке {@code lane}, секунд (2.6..4.4). */
    public static double lickPeriod(long seed, int lane) {
        return 2.6 + 1.8 * AnomalyNoise.rand(seed, lane, 201);
    }

    /** Сдвиг дорожки, секунд. */
    public static double lickOffset(long seed, int lane) {
        return lickPeriod(seed, lane) * AnomalyNoise.rand(seed, lane, 202);
    }

    /** Номер язычка на дорожке в момент {@code time}. */
    public static long lickCycle(long seed, int lane, double time) {
        return (long) Math.floor((time + lickOffset(seed, lane)) / lickPeriod(seed, lane));
    }

    /** Доля жизни текущего язычка 0..1. */
    public static double lickPhase(long seed, int lane, double time) {
        double x = (time + lickOffset(seed, lane)) / lickPeriod(seed, lane);
        return x - Math.floor(x);
    }

    /** Будет ли в этом цикле язычок (примерно в трёх из четырёх; в остальных дорожка отдыхает). */
    public static boolean lickActive(long seed, int lane, long cycle) {
        return AnomalyNoise.rand(seed + lane * 7919L, cycle, 203) < 0.75;
    }

    /** Размер язычка 0..1: плавно вырастает, держится и плавно опадает; в начале и в конце ноль. */
    public static double lickEnvelope(double u) {
        return smooth(u / 0.3) * (1.0 - smooth((u - 0.55) / 0.45));
    }

    /** Яркость уголька {@code i} в покое 0.03..0.33: медленно и гладко «дышит». */
    public static double emberGlow(double time, long seed, int i) {
        double f1 = 0.7 + 0.5 * AnomalyNoise.rand(seed, i, 211);
        double p1 = AnomalyNoise.rand(seed, i, 212) * Math.PI * 2.0;
        return 0.18 + 0.10 * Math.sin(time * f1 + p1) + 0.05 * Math.sin(time * 2.1 + i);
    }

    /**
     * Насколько виден покой (язычки и тихие угольки) 0..1: при разогреве быстро гаснет, на время горения скрыт, после пламени плавно возвращается
     * за секунду. Нет скачков на стыках состояний.
     */
    public static double idleFade(double charge, double t) {
        if (t >= 0.0) {
            return smooth((t - (ERUPT_SECONDS + 0.3)) / 1.0);
        }
        return 1.0 - smooth(charge * 3.0);
    }
}
