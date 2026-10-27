package ru.despitechernobyl.core.anomaly;

/**
 * Облака кислоты над «Киселём»: изредка (раз в 20-40 секунд) над лужей поднимается клубящееся облако, медленно растёт, плывёт по ветру и тает за 9-11 секунд.
 * Только вид: урона облако не наносит. Числа без Minecraft, рисует клиент ({@code KisselRenderer}), цвет берётся у лужи (жёлтый или бирюзовый).
 * <p>
 * Время делится на отрезки по {@link #SLOT} секунд; в каждом отрезке облако начинается в случайный момент первых {@link #MAX_DELAY} секунд, поэтому между
 * началами проходит от {@code SLOT - MAX_DELAY} до {@code SLOT + MAX_DELAY} секунд (20..40), а облака не накладываются (жизнь короче
 * {@code SLOT - MAX_DELAY}). Облако это {@link #PUFFS} клубов: каждый начинает чуть позже других (облако «вскипает» снизу), поднимается, раздувается, сносится ветром
 * и растворяется. Всё считается плавно от времени (проверяют тесты {@code KisselCloudTest}): клуб рождается и умирает невидимым.
 */
public final class KisselCloud {

    /** Длина отрезка времени, секунд. */
    public static final double SLOT = 30.0;
    /** Наибольшая задержка начала облака внутри отрезка, секунд. */
    public static final double MAX_DELAY = 10.0;
    /** Сколько клубов в облаке. */
    public static final int PUFFS = 16;
    /** Сколько форм клуба в атласе {@code kissel_cloud.png} (2×2). */
    public static final int FRAMES = 4;

    private KisselCloud() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    /** Одно облако в данный момент: его общие параметры. */
    public static final class Cloud {
        /** Доля жизни 0..1. */
        public double progress;
        /** Секунд с начала облака. */
        public double age;
        /** Длительность жизни, секунд (9..11). */
        public double life;
        /** Где началось над лужей, в долях радиуса. */
        public double x;
        public double z;
        /** Куда сносит ветром: блоков в секунду по x и z. */
        public double windX;
        public double windZ;
        /** Номер отрезка (для зерна клубов). */
        public long slot;
    }

    /**
     * Есть ли облако в момент {@code time} (секунд, общие часы клиента). Облако смотрит и на соседние отрезки, чтобы начало внутри отрезка могло закончиться
     * уже в следующем.
     *
     * @return false, если облака сейчас нет
     */
    public static boolean cloud(Cloud out, long seed, double time) {
        long k = (long) Math.floor(time / SLOT);
        for (long s = k - 1; s <= k; s++) {
            double start = s * SLOT + MAX_DELAY * AnomalyNoise.rand(seed, s, 901);
            double life = 9.0 + 2.0 * AnomalyNoise.rand(seed, s, 902);
            double age = time - start;
            if (age >= 0.0 && age < life) {
                double ang = AnomalyNoise.rand(seed, s, 903) * Math.PI * 2.0;
                double rad = Math.sqrt(AnomalyNoise.rand(seed, s, 904)) * 0.55;
                out.progress = age / life;
                out.age = age;
                out.life = life;
                out.x = Math.cos(ang) * rad;
                out.z = Math.sin(ang) * rad;
                double wind = AnomalyNoise.rand(seed, s, 905) * Math.PI * 2.0;
                double speed = 0.10 + 0.12 * AnomalyNoise.rand(seed, s, 906);
                out.windX = Math.cos(wind) * speed;
                out.windZ = Math.sin(wind) * speed;
                out.slot = s;
                return true;
            }
        }
        return false;
    }

    /** Клуб облака: положение в долях радиуса лужи по горизонтали, высота над плёнкой и размер в блоках. */
    public static final class Puff {
        public double x;
        public double z;
        public double y;
        /** Полуширина клуба, блоков. */
        public double half;
        /** Непрозрачность 0..1 (низкая: это слоистое облако, клубы складываются). */
        public double alpha;
        /** Форма клуба в атласе 0..{@link #FRAMES}-1. */
        public int frame;
        public boolean flip;
        /** Яркость затенения 0.75..1 (верхние клубы светлее). */
        public double shade;
    }

    /**
     * Считает клуб {@code i} облака {@code c}. Клуб рождается невидимым у плёнки через {@code 0..2.5} секунды после начала облака, поднимается (быстро в
     * начале, потом медленнее), раздувается и тает. Облако растёт вместе с радиусом лужи.
     *
     * @param radius радиус лужи, блоков
     * @return false, если этого клуба сейчас нет
     */
    public static boolean puff(Puff out, Cloud c, int i, int radius) {
        long seed = c.slot * 7919L + 17;
        double delay = 2.5 * AnomalyNoise.rand(seed, i, 911);
        double life = (c.life - delay) * (0.80 + 0.20 * AnomalyNoise.rand(seed, i, 912)); // каждый клуб растворяется не позже конца облака
        double a = (c.age - delay) / life;
        if (a <= 0.0 || a >= 1.0) {
            return false;
        }
        double scale = 0.7 + 0.25 * Math.max(1, radius);
        double ox = (AnomalyNoise.rand(seed, i, 913) - 0.5) * 1.6 * scale;
        double oz = (AnomalyNoise.rand(seed, i, 914) - 0.5) * 1.6 * scale;
        double lift = 1.0 - Math.pow(1.0 - a, 1.6);
        double top = 0.9 + 0.9 * AnomalyNoise.rand(seed, i, 915);
        out.y = 0.25 + lift * top * scale;
        double drift = c.age;
        out.x = c.x * radius + ox * (0.6 + 0.8 * a) + c.windX * drift;
        out.z = c.z * radius + oz * (0.6 + 0.8 * a) + c.windZ * drift;
        out.half = scale * (0.35 + 0.85 * Math.pow(a, 0.55)) * (0.75 + 0.5 * AnomalyNoise.rand(seed, i, 916));
        double peak = 0.20 + 0.12 * AnomalyNoise.rand(seed, i, 917);
        out.alpha = peak * smooth(a / 0.18) * (1.0 - smooth((a - 0.45) / 0.55));
        out.frame = (int) (AnomalyNoise.rand(seed, i, 918) * FRAMES) % FRAMES;
        out.flip = AnomalyNoise.rand(seed, i, 919) < 0.5;
        out.shade = 0.75 + 0.25 * clamp01(lift) * (0.6 + 0.4 * AnomalyNoise.rand(seed, i, 920));
        return out.alpha > 0.002;
    }

    /**
     * Яркость облака при освещённости {@code light} (0..15, с учётом времени суток): по кривой света Minecraft, как у обычных предметов, но с минимумом 0.18
     * (облако поднимается от лужи, и та немного подсвечивает его снизу). Самосвечения нет.
     */
    public static double brightness(int light) {
        double f = 1.0 - clamp01(light / 15.0);
        return Math.max(0.18, (1.0 - f) / (f * 3.0 + 1.0));
    }
}
