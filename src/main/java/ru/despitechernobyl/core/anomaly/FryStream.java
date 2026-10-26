package ru.despitechernobyl.core.anomaly;

/**
 * Поток пламени «Жарки»: столб огня это десятки клубов, которые непрерывно рождаются у земли, ускоряясь поднимаются, раздуваются, рвутся на
 * волокна и тают. Каждый клуб рисуется одной картинкой из атласа {@code fry_flame.png}: кадр выбирается по возрасту клуба (0 это вспышка, 1 это
 * растворился), поэтому каждый клуб сам проигрывает «жизнь» пламени, а в сумме получается текучий поток, а не одна нарисованная струя.
 * <p>
 * Всё считается как гладкая функция времени и номера клуба (без хранения состояния и без случайных перебросов по кадрам): положение клуба
 * в любой момент можно посчитать заново, на любой частоте кадров нет «слайд-шоу». Новое «поколение» клуба (новое случайное место, высота и
 * размер) начинается, когда клуб ещё невидим (возраст 0) и заканчивается невидимым (возраст 1), поэтому скачков нет (проверяют тесты
 * {@code FryStreamTest}). Рисует клиент ({@code FryFlames}): положения здесь в долях размеров столба, клиент умножает на высоту и ширину.
 * <p>
 * Угасание: сила клуба берётся по моменту его рождения ({@link FryRules#strength}), поэтому когда горение кончается, новые клубы рождаются
 * всё меньше и слабее, внизу пламя гаснет первым, а верх столба ещё секунду летит и тает: столб «отрывается от земли», как в референсе.
 */
public final class FryStream {

    /** Сколько клубов в столбе. */
    public static final int PUFFS = 56;
    /** Сколько больших клубов вылетает при вспышке (огненный шар). */
    public static final int BURST = 8;
    /** Сколько искр одновременно летит над столбом. */
    public static final int SPARKS = 30;
    /** Сколько кадров жизни клуба в атласе. */
    public static final int FRAMES = 16;
    /** Сколько секунд в среднем живёт клуб от вспышки до растворения. */
    public static final double LIFE = 1.1;
    /** Сколько секунд длится вылет огненного шара. */
    public static final double BURST_SECONDS = 1.05;

    private FryStream() {
    }

    /** Клуб пламени в данный момент: положение и размеры в долях размеров столба (рисует клиент). */
    public static final class Puff {
        /** Смещение от оси столба, в долях полуширины столба. */
        public double x;
        public double z;
        /** Высота центра клуба, в долях высоты столба. */
        public double y;
        /** Полуширина тела клуба, в долях полуширины столба. */
        public double halfWidth;
        /** Во сколько раз клуб выше, чем шире. */
        public double stretch;
        /** Наклон: насколько верх клуба сдвинут вбок, в долях его полуширины (знак: вправо от наблюдателя). */
        public double lean;
        /** Кадр атласа 0..{@link #FRAMES}-1, дробный: целая часть выбирает кадр, дробная смешивает со следующим. */
        public double frame;
        /** Непрозрачность 0..1 (уже учтены силы пламени и затухание на краях жизни). */
        public double alpha;
        /** Жар 0..1: молодые клубы горячие (жёлтые), старые остывают к красному. */
        public double heat;
        /** Зеркалить картинку по горизонтали. */
        public boolean flip;
    }

    /** Искра: положение в блоках от центра основания столба. */
    public static final class Spark {
        public double x;
        public double y;
        public double z;
        /** Радиус свечения, блоков. */
        public double radius;
        public double alpha;
        /** Жар 0..1: от жёлто-белой к красной. */
        public double heat;
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    /** Зерно поколения: у каждого нового круга жизни клуба свои случайные число и место. */
    private static long generationSeed(long seed, long generation) {
        return seed + generation * 0x9E3779B97F4A7C15L;
    }

    /**
     * Считает клуб {@code i} потока в момент {@code time}.
     *
     * @param time  часы клиента, секунд (гладкие и непрерывные)
     * @param level уровень пламени 0..1 ({@link FryLook#level}): при разогреве маленький, после выброса 1
     * @param t     секунд от начала горения или отрицательное число, если горения ещё нет (тогда угасание не учитывается)
     * @param flame сколько секунд горит в полную силу
     * @param fade  сколько секунд потом угасает
     * @return false, если клуба сейчас не видно ({@code out} тогда не меняется)
     */
    public static boolean puff(Puff out, long seed, int i, double time, double level, double t, double flame, double fade) {
        double life = LIFE * (0.82 + 0.36 * AnomalyNoise.rand(seed, i, 401));
        double u = time / life + AnomalyNoise.rand(seed, i, 402);
        long gen = (long) Math.floor(u);
        double a = u - gen;
        double born = t - a * life; // когда клуб родился, секунд от начала горения (до начала горения клуб «уже летит»: сила 1)
        double s = level * (born < 0.0 ? 1.0 : FryRules.strength(born, flame, fade));
        if (s < 0.02) {
            return false;
        }
        long gs = generationSeed(seed, gen);
        double hmax = 0.62 + 0.38 * AnomalyNoise.rand(gs, i, 403);
        double h = Math.pow(a, 1.55) * hmax;
        double ang = AnomalyNoise.rand(gs, i, 404) * Math.PI * 2.0;
        double rad = Math.sqrt(AnomalyNoise.rand(gs, i, 405)) * 0.60;
        double cone = 1.0 - 0.50 * Math.pow(a, 1.2);
        double wf = 0.7 + 0.6 * AnomalyNoise.rand(seed, i, 408);
        double wp = AnomalyNoise.rand(seed, i, 409) * Math.PI * 2.0;
        double wob = (0.06 + 0.24 * a) * Math.sin(time * Math.PI * 2.0 * wf + wp + 2.0 * a);
        double wob2 = (0.06 + 0.24 * a) * Math.sin(time * Math.PI * 2.0 * wf * 0.83 + 1.7 * wp + 2.4 * a);
        double swayX = 0.30 * h * Math.sin(time * Math.PI * 2.0 * 0.55 + 2.2 * h);
        double swayZ = 0.30 * h * Math.sin(time * Math.PI * 2.0 * 0.43 + 2.2 * h + 1.9);
        double grow = 0.60 + 0.85 * Math.pow(a, 0.6);
        double shrink = 1.0 - 0.55 * Math.pow(a, 2.4);
        double sz = 0.85 + 0.35 * AnomalyNoise.rand(gs, i, 406);
        out.x = Math.cos(ang) * rad * cone + wob + swayX;
        out.z = Math.sin(ang) * rad * cone + wob2 + swayZ;
        out.y = 0.05 + Math.pow(s, 0.85) * h;
        out.halfWidth = 0.62 * sz * grow * shrink * Math.pow(s, 0.45);
        out.stretch = 1.30 + 0.55 * Math.sin(Math.PI * Math.min(1.0, a * 1.15)) + 0.25 * AnomalyNoise.rand(gs, i, 410);
        out.lean = 0.35 * a * Math.sin(time * Math.PI * 2.0 * 0.8 + wp);
        out.frame = a * (FRAMES - 1);
        out.alpha = smooth(a / 0.12) * (1.0 - smooth((a - 0.55) / 0.45)) * Math.pow(s, 0.65) * (0.80 + 0.20 * AnomalyNoise.rand(gs, i, 407));
        out.heat = 1.0 - 0.55 * a;
        out.flip = AnomalyNoise.rand(gs, i, 411) < 0.5;
        return true;
    }

    /**
     * Считает большой клуб вспышки {@code k} (огненный шар): рождается сразу после выброса, быстро летит вверх с торможением, сильно
     * раздувается и тает. Только пока {@code 0 < t < BURST_SECONDS}.
     *
     * @param t секунд от начала горения
     * @return false, если клуба сейчас не видно
     */
    public static boolean burst(Puff out, long seed, int k, double t) {
        double start = 0.015 * k + 0.03 * AnomalyNoise.rand(seed, k, 421);
        double life = 0.55 + 0.35 * AnomalyNoise.rand(seed, k, 422);
        double a = (t - start) / life;
        if (a <= 0.0 || a >= 1.0) {
            return false;
        }
        double hmax = 0.45 + 0.30 * AnomalyNoise.rand(seed, k, 423);
        double ang = AnomalyNoise.rand(seed, k, 424) * Math.PI * 2.0;
        double rad = Math.sqrt(AnomalyNoise.rand(seed, k, 425)) * 0.30;
        double drift = 0.20 * a;
        out.x = Math.cos(ang) * (rad + drift);
        out.z = Math.sin(ang) * (rad + drift);
        out.y = 0.10 + hmax * (1.0 - Math.pow(1.0 - a, 2.2));
        out.halfWidth = 0.8 * (0.95 + 1.10 * Math.sqrt(a)) * (0.90 + 0.30 * AnomalyNoise.rand(seed, k, 426));
        out.stretch = 1.05 + 0.35 * AnomalyNoise.rand(seed, k, 427);
        out.lean = 0.2 * Math.sin(ang + 3.0 * a);
        out.frame = a * 0.8 * (FRAMES - 1);
        out.alpha = smooth(a / 0.05) * (1.0 - smooth((a - 0.35) / 0.65)) * 0.95;
        out.heat = 1.0 - 0.30 * a;
        out.flip = AnomalyNoise.rand(seed, k, 428) < 0.5;
        return true;
    }

    /**
     * Считает искру {@code i}: вылетает из основания столба, поднимается (горячий воздух несёт её вверх), остывает от жёлтого к красному и
     * гаснет. Новые искры рождаются, пока горит, и перестают рождаться при угасании.
     *
     * @param level     множитель яркости 0..1 (вспышка за {@link FryLook#IGNITION_SECONDS})
     * @param t         секунд от начала горения (до него искр нет)
     * @param halfWidth полуширина столба, блоков (искры вылетают из этого круга)
     * @return false, если искры сейчас не видно
     */
    public static boolean spark(Spark out, long seed, int i, double time, double level, double t, double flame, double fade, double halfWidth) {
        if (t < 0.0) {
            return false;
        }
        double life = 0.55 + 0.95 * AnomalyNoise.rand(seed, i, 431);
        double u = time / life + AnomalyNoise.rand(seed, i, 432);
        long gen = (long) Math.floor(u);
        double a = u - gen;
        double born = t - a * life;
        double s = level * (born < 0.0 ? 1.0 : FryRules.strength(born, flame, fade));
        if (s < 0.02) {
            return false;
        }
        long gs = generationSeed(seed, gen);
        double age = a * life;
        double ang = AnomalyNoise.rand(gs, i, 433) * Math.PI * 2.0;
        double r0 = Math.sqrt(AnomalyNoise.rand(gs, i, 434)) * halfWidth;
        double side = 0.35 + 0.9 * AnomalyNoise.rand(gs, i, 435);
        double vy = 2.0 + 3.8 * AnomalyNoise.rand(gs, i, 436);
        double drag = 0.8 + 3.0 * AnomalyNoise.rand(gs, i, 437) * AnomalyNoise.rand(gs, i, 438);
        double y = 0.15 + vy * age - drag * age * age;
        if (y < 0.0) {
            return false;
        }
        out.x = Math.cos(ang) * (r0 + side * age);
        out.z = Math.sin(ang) * (r0 + side * age);
        out.y = y;
        out.radius = (0.05 + 0.04 * AnomalyNoise.rand(gs, i, 439)) * (1.0 - 0.5 * a);
        out.alpha = Math.pow(1.0 - a, 1.2) * Math.sqrt(s);
        out.heat = 1.0 - a;
        return true;
    }
}
