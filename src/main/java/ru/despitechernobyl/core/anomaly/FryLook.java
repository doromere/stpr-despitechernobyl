package ru.despitechernobyl.core.anomaly;

/**
 * Огибающие вида «Жарки»: как со временем меняются сила пламени, тёплый свет, угольки и дрожание воздуха. Числа без Minecraft, рисует клиент
 * ({@code FryFlames}), форму самого пламени (поток клубов) считает {@link FryStream}.
 * <p>
 * Ход событий (время {@code t} в секундах от начала горения; до него идёт разогрев):
 * <ul>
 * <li>разогрев (около 0.6 с): земля краснеет, угольки разгораются, у земли встают маленькие язычки, воздух дрожит сильнее;</li>
 * <li>вспышка: за 0.14 с столб вырастает до полной высоты, вверху вспыхивает огненный шар;</li>
 * <li>горение {@code flame} секунд: столб горит в полную силу, свет мерцает, летят искры;</li>
 * <li>угасание {@code fade} секунд: пламя становится ниже и слабее (внизу гаснет раньше, верх ещё какое-то время летит и тает);</li>
 * <li>потом несколько секунд тлеют угольки, свет и дрожание воздуха плавно возвращаются к покою.</li>
 * </ul>
 * В покое почти тихо: угольки тлеют, изредка вспыхивает маленький язычок. Всё, что движется, считается гладко от времени, а не от номера
 * кадра, поэтому на любой частоте кадров нет «слайд-шоу» (то же правило, что у покоя «Электры»; плавность проверяют тесты {@code FryLookTest}).
 */
public final class FryLook {

    /** Сколько секунд после пламени тлеют угольки и затухает свет. */
    public static final double AFTERGLOW_SECONDS = 4.0;
    /** За сколько секунд клиент разогревает картинку перед горением (не обязано совпадать с настройкой сервера). */
    public static final double CHARGE_SECONDS = 0.6;
    /** За сколько секунд после выброса столб вырастает до полной силы. */
    public static final double IGNITION_SECONDS = 0.14;
    /** Сила пламени в конце разогрева (маленькие язычки у земли). */
    public static final double CHARGE_LEVEL = 0.20;
    /** Сколько секунд горит и угасает, если клиент не знает настроек сервера (значения по умолчанию). */
    public static final double DEFAULT_FLAME_SECONDS = 4.0;
    public static final double DEFAULT_FADE_SECONDS = 2.5;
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

    // ---------- горение: огибающие по времени t от начала горения

    /**
     * Уровень пламени для рисования 0..1: при разогреве растёт от 0 до {@link #CHARGE_LEVEL}, после выброса за {@link #IGNITION_SECONDS}
     * вырастает до 1. Угасание сюда не входит: его считает поток по времени рождения каждого клуба ({@link FryStream}).
     *
     * @param charge доля разогрева 0..1 (0, если не греется)
     * @param t      секунд от начала горения или отрицательное, если горения нет
     */
    public static double level(double charge, double t) {
        if (t < 0.0) {
            return CHARGE_LEVEL * smooth(charge);
        }
        return CHARGE_LEVEL + (1.0 - CHARGE_LEVEL) * smooth(t / IGNITION_SECONDS);
    }

    /** Сила столба в целом 0..1: вспышка, горение в полную силу, угасание (для света, свечения и марева). */
    public static double body(double t, double flame, double fade) {
        if (t <= 0.0) {
            return 0.0;
        }
        return smooth(t / IGNITION_SECONDS) * FryRules.strength(t, flame, fade);
    }

    /** Когда погаснет пламя (секунд от начала горения): горение плюс угасание. */
    public static double endSeconds(double flame, double fade) {
        return flame + Math.max(0.0, fade);
    }

    /** Тёплый свет вокруг пламени: вспышка, ровное горение, спад вместе с пламенем и послесвечение угольков. */
    public static double light(double t, double flame, double fade) {
        if (t <= 0.0) {
            return 0.0;
        }
        double flash = 0.12 * (1.0 - smooth(t / 0.6));
        double flameLight = FryRules.strength(t, flame, fade) * (0.88 + flash);
        double tail = 0.25 * (1.0 - smooth((t - flame) / (Math.max(0.0, fade) + AFTERGLOW_SECONDS)));
        return smooth(t / 0.05) * Math.max(flameLight, tail);
    }

    /** Насколько ярко тлеют угольки на земле: разгораются за полсекунды, держатся всё горение и медленно остывают после него. */
    public static double embers(double t, double flame, double fade) {
        if (t <= 0.1) {
            return 0.0;
        }
        double rise = smooth((t - 0.1) / 0.5);
        double decay = 1.0 - smooth((t - endSeconds(flame, fade)) / AFTERGLOW_SECONDS);
        return rise * decay;
    }

    /**
     * Сила марева (дрожание воздуха): в покое 0.35, при разогреве растёт до 1.4, при горении поднимается до 2.2 и держится вместе с пламенем,
     * потом за три секунды возвращается к 0.35. Без скачков на стыках (в конце разогрева и в начале горения оба равны 1.4).
     *
     * @param charge доля разогрева 0..1 (0, если не греется)
     * @param t      секунд от начала горения или отрицательное, если горения нет
     */
    public static double heat(double charge, double t, double flame, double fade) {
        if (t < 0.0) {
            return 0.35 + 1.05 * smooth(charge);
        }
        double calm = 1.0 - smooth((t - endSeconds(flame, fade)) / 3.0);
        return 0.35 + 1.05 * calm + 0.80 * body(t, flame, fade);
    }

    /**
     * Насколько виден покой (язычки и тихие угольки) 0..1: при разогреве быстро гаснет, на время горения скрыт, после пламени плавно
     * возвращается за секунду. Нет скачков на стыках состояний.
     */
    public static double idleFade(double charge, double t, double flame, double fade) {
        if (t >= 0.0) {
            return smooth((t - (endSeconds(flame, fade) + 0.5)) / 1.0);
        }
        return 1.0 - smooth(charge * 3.0);
    }

    // ---------- мерцание

    /** Мерцание яркости, множитель около 0.87..1.05: два гладких колебания (6 и 9.5 раз в секунду), у каждой жарки своя фаза по {@code seed}. */
    public static double flicker(double time, long seed) {
        double p1 = AnomalyNoise.rand(seed, 1, 301) * Math.PI * 2.0;
        double p2 = AnomalyNoise.rand(seed, 2, 302) * Math.PI * 2.0;
        return 0.96 + 0.06 * Math.sin(time * Math.PI * 2.0 * 6.0 + p1) + 0.04 * Math.sin(time * Math.PI * 2.0 * 9.5 + p2);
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
}
