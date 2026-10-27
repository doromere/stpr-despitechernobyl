package ru.despitechernobyl.core.anomaly;

/**
 * Струя пара «Пара»: столб горячего пара это десятки белых клубов, которые непрерывно рождаются у земли, поднимаются (медленнее, чем пламя),
 * раздуваются в стороны, закручиваются и тают. Как и у {@link FryStream}, всё считается гладкой функцией времени и номера клуба (без хранения
 * состояния), новое «поколение» клуба начинается, когда он невидим, поэтому скачков нет (тесты {@code SteamStreamTest}). Положения в долях размеров
 * столба, рисует клиент ({@code SteamPlume}). При выбросе вылетают большие клубы-«удар» по земле ({@link #burst}), при ослаблении клубы рождаются всё меньше
 * и слабее: струя «отрывается от земли».
 */
public final class SteamStream {

    public static final int PUFFS = 52;
    public static final int BURST = 10;
    /** Сколько кадров в атласе клубов (2x2). */
    public static final int FRAMES = 4;
    /** Сколько секунд в среднем живёт клуб. */
    public static final double LIFE = 2.4;
    public static final double BURST_SECONDS = 1.1;

    private SteamStream() {
    }

    /** Клуб пара в данный момент: положение и размеры в долях размеров столба. */
    public static final class Puff {
        public double x;
        public double z;
        /** Высота центра в долях высоты столба. */
        public double y;
        /** Полуширина в долях полуширины столба. */
        public double halfWidth;
        /** Кадр атласа 0..{@link #FRAMES}-1. */
        public int frame;
        public double alpha;
        /** Затенение 0..1: нижние клубы плотнее и темнее, верхние светлее. */
        public double shade;
        public boolean flip;
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        double t = clamp01(x);
        return t * t * (3.0 - 2.0 * t);
    }

    private static long generationSeed(long seed, long generation) {
        return seed + generation * 0x9E3779B97F4A7C15L;
    }

    /** Уровень струи 0..1: при наборе давления небольшой (до 0.3), после выброса быстро растёт до 1 за 0.35 с. */
    public static double level(double charge, double t) {
        if (t < 0.0) {
            return 0.3 * smooth(charge);
        }
        return 0.3 + 0.7 * smooth(t / 0.35);
    }

    /**
     * Считает клуб {@code i} струи в момент {@code time}.
     *
     * @param time  часы клиента, секунд (гладкие)
     * @param level уровень струи 0..1 ({@link #level})
     * @param t     секунд от выброса или отрицательное, если выброса ещё нет
     * @param burst сколько секунд струя бьёт в полную силу
     * @param fade  сколько секунд потом слабеет
     * @return false, если клуба сейчас не видно
     */
    public static boolean puff(Puff out, long seed, int i, double time, double level, double t, double burst, double fade) {
        double life = LIFE * (0.8 + 0.4 * AnomalyNoise.rand(seed, i, 601));
        double u = time / life + AnomalyNoise.rand(seed, i, 602);
        long gen = (long) Math.floor(u);
        double a = u - gen;
        double born = t - a * life;
        double s = level * (born < 0.0 ? 1.0 : FryRules.strength(born, burst, fade));
        if (s < 0.02) {
            return false;
        }
        long gs = generationSeed(seed, gen);
        double hmax = 0.70 + 0.30 * AnomalyNoise.rand(gs, i, 603);
        double h = Math.pow(a, 0.8) * hmax;
        double ang = AnomalyNoise.rand(gs, i, 604) * Math.PI * 2.0;
        double rad = Math.sqrt(AnomalyNoise.rand(gs, i, 605)) * 0.50 * (1.0 + 1.1 * a); // раздаётся в стороны по мере подъёма
        double wf = 0.5 + 0.7 * AnomalyNoise.rand(seed, i, 608);
        double wp = AnomalyNoise.rand(seed, i, 609) * Math.PI * 2.0;
        double curl = 0.10 + 0.28 * a;
        double wobX = curl * Math.sin(time * Math.PI * 2.0 * wf * 0.6 + wp + 2.5 * a);
        double wobZ = curl * Math.sin(time * Math.PI * 2.0 * wf * 0.5 + 1.7 * wp + 2.8 * a);
        double swayX = 0.22 * h * Math.sin(time * Math.PI * 2.0 * 0.35 + 2.0 * h);
        double swayZ = 0.22 * h * Math.sin(time * Math.PI * 2.0 * 0.28 + 2.0 * h + 1.9);
        double sz = 0.85 + 0.35 * AnomalyNoise.rand(gs, i, 606);
        out.x = Math.cos(ang) * rad + wobX + swayX;
        out.z = Math.sin(ang) * rad + wobZ + swayZ;
        out.y = 0.04 + Math.pow(s, 0.8) * h;
        out.halfWidth = 0.50 * sz * (0.55 + 1.50 * Math.pow(a, 0.55)) * Math.pow(s, 0.4);
        out.frame = (int) Math.floor(AnomalyNoise.rand(gs, i, 607) * FRAMES) % FRAMES;
        out.alpha = smooth(a / 0.16) * (1.0 - smooth((a - 0.55) / 0.45)) * Math.pow(s, 0.6) * (0.65 + 0.35 * AnomalyNoise.rand(gs, i, 610));
        out.shade = 0.78 + 0.22 * a;
        out.flip = AnomalyNoise.rand(gs, i, 611) < 0.5;
        return true;
    }

    /**
     * Большой клуб «удара» {@code k}: вылетает при выбросе, быстро расходится в стороны у земли и поднимается, раздуваясь. Только пока {@code 0 < t < BURST_SECONDS}.
     *
     * @param t секунд от выброса
     */
    public static boolean burst(Puff out, long seed, int k, double t) {
        double start = 0.02 * k + 0.04 * AnomalyNoise.rand(seed, k, 621);
        double life = 0.60 + 0.40 * AnomalyNoise.rand(seed, k, 622);
        double a = (t - start) / life;
        if (a <= 0.0 || a >= 1.0) {
            return false;
        }
        double ang = (k + AnomalyNoise.rand(seed, k, 624) * 0.8) * Math.PI * 2.0 / BURST;
        double out1 = 0.15 + 0.85 * (1.0 - Math.pow(1.0 - a, 2.0));
        double reach = 0.55 + 0.45 * AnomalyNoise.rand(seed, k, 625);
        out.x = Math.cos(ang) * out1 * reach;
        out.z = Math.sin(ang) * out1 * reach;
        out.y = 0.06 + 0.40 * (1.0 - Math.pow(1.0 - a, 1.6)) * (0.7 + 0.3 * AnomalyNoise.rand(seed, k, 623));
        out.halfWidth = 0.55 * (0.8 + 1.5 * Math.sqrt(a)) * (0.9 + 0.3 * AnomalyNoise.rand(seed, k, 626));
        out.frame = (int) Math.floor(AnomalyNoise.rand(seed, k, 627) * FRAMES) % FRAMES;
        out.alpha = smooth(a / 0.12) * (1.0 - smooth((a - 0.30) / 0.70)) * 0.9;
        out.shade = 0.85;
        out.flip = AnomalyNoise.rand(seed, k, 628) < 0.5;
        return true;
    }

    /**
     * Яркость клуба при освещённости {@code light} (0..15, с учётом времени суток): по кривой света Minecraft, как у обычных предметов, но с минимумом 0.18.
     * Самосвечения нет. (Раньше жила в облаках кислоты киселя, которые убрали по просьбе автора; пар берёт ту же кривую.)
     */
    public static double brightness(int light) {
        double f = 1.0 - Math.max(0.0, Math.min(1.0, light / 15.0));
        return Math.max(0.18, (1.0 - f) / (f * 3.0 + 1.0));
    }
}
