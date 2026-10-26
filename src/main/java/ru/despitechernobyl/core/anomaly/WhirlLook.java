package ru.despitechernobyl.core.anomaly;

/**
 * Вид «Карусели» по видео-референсу автора (Stalker: Shadow of Chernobyl): ритм и форма как числа, без Minecraft; рисует клиент
 * ({@code WhirlDome}). Что в референсе:
 * <ul>
 * <li><b>Покой:</b> над землёй полупрозрачный купол: серая дымка в середине, тонкий светло-серый светящийся край, у земли яркая
 * линия, в центре маленькая яркая точка; картинка внутри купола слегка закручена и размазана по горизонтали.</li>
 * <li><b>Кручение:</b> купол ярче, закрутка сильнее, вокруг летят пыль и листья.</li>
 * <li><b>Бросок:</b> плавно проявляется серый светящийся шар (повёрнут к игроку), расширяется, сужается, снова расширяется и плавно гаснет и тёмными обломками, за долю секунды раздувается и гаснет; купол
 * пропадает почти совсем, остаётся лёгкая серая дымка с пылью, и за несколько секунд купол возвращается.</li>
 * </ul>
 * Всё считается гладко от времени, поэтому на любой частоте кадров нет «слайд-шоу» (плавность проверяют тесты {@code WhirlLookTest}).
 * Время: {@code s} секунд от начала кручения (или отрицательное, если не крутит), {@code t} секунд от броска (или отрицательное).
 */
public final class WhirlLook {

    /** За сколько секунд после броска купол возвращается к покою. */
    public static final double RECOVER_SECONDS = 4.0;
    /** Сколько секунд длится вспышка. */
    public static final double FLASH_SECONDS = 1.6;
    /** Сколько обломков вылетает при броске. */
    public static final int SPECKS = 30;
    /** Сколько секунд обломки видны. */
    public static final double SPECK_SECONDS = 1.7;

    private WhirlLook() {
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

    /** Сила купола 0..1: в покое дышит (0.77..0.93), при кручении ярче, после броска почти исчезает и за {@link #RECOVER_SECONDS} возвращается. */
    public static double dome(double s, double t, double time) {
        double base = 0.85 + 0.08 * Math.sin(time * 0.9);
        double excited = Math.min(1.0, base * 1.18);
        if (t >= 0.0) {
            double drop = smooth(t / 0.15);
            double rec = smooth((t - 0.6) / RECOVER_SECONDS);
            return lerp(excited, base, rec) * (1.0 - 0.86 * drop * (1.0 - rec));
        }
        if (s >= 0.0) {
            return Math.min(1.0, base * (1.0 + 0.18 * smooth(s / 1.0)));
        }
        return base;
    }

    /** Яркость оранжевого края 0..1: следует за куполом, при кручении быстро пульсирует, в покое мерцает медленно. */
    public static double rim(double s, double t, double time) {
        double mix = t >= 0.0 ? 1.0 - smooth(t / 0.3) : s >= 0.0 ? smooth(s / 1.0) : 0.0; // быстрая пульсация включается и выключается плавно
        double pulse = (1.0 - 0.5 * mix) * Math.sin(time * 1.3) + 0.5 * mix * Math.sin(time * 5.0);
        return clamp01(dome(s, t, time) * (0.8 + 0.2 * pulse));
    }

    /** Сила закрутки картинки внутри купола: в покое 0.35, с началом «пробуждения» растёт до 0.9 (за 2.5 с), после броска за полсекунды возвращается. */
    public static double swirl(double s, double t, double time) {
        double idle = 0.35 + 0.05 * Math.sin(time * 0.7);
        if (t >= 0.0) {
            return lerp(0.9, idle, smooth(t / 0.6));
        }
        if (s >= 0.0) {
            return lerp(idle, 0.9, smooth(s / 3.5));
        }
        return idle;
    }

    /**
     * Радиус шара в долях полного: сфера «дышит»: расширяется до полного за полсекунды, сужается до 45% к 1.05 с и снова расширяется (к
     * концу уже почти погасла). Начинается с нуля, без скачков.
     */
    public static double flashRadius(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        double breath = 0.5 - 0.5 * Math.cos(2.0 * Math.PI * t / 1.05);
        return smooth(t / 0.2) * (0.45 + 0.55 * breath);
    }

    /** Яркость шара 0..1: плавно проявляется за 0.3 с, держится и плавно угасает к {@link #FLASH_SECONDS}. */
    public static double flashAlpha(double t) {
        if (t <= 0.0 || t >= FLASH_SECONDS) {
            return 0.0;
        }
        return smooth(t / 0.3) * (1.0 - smooth((t - 0.4) / (FLASH_SECONDS - 0.4)));
    }

    /** Свет шара на земле и предметах 0..1: проявляется и гаснет вместе с шаром, но короче. */
    public static double flashLight(double t) {
        if (t <= 0.0 || t >= 1.1) {
            return 0.0;
        }
        return smooth(t / 0.25) * (1.0 - smooth((t - 0.25) / 0.85));
    }

    /** Как часто в покое появляется мягкий шар, секунд. */
    public static final double IDLE_BALL_PERIOD = 8.0;

    /**
     * Мягкий шар в покое: раз в {@link #IDLE_BALL_PERIOD} секунд проигрывается та же сфера, что и после срабатывания (но меньше и бледнее).
     * Возвращает «время шара» в секундах (как {@code t} после броска) или -1, если сейчас шара нет. У каждой аномалии своя фаза по {@code seed}.
     */
    public static double idleBall(double time, long seed) {
        double phase = AnomalyNoise.rand(seed, 0, 511) * IDLE_BALL_PERIOD;
        double u = ((time + phase) % IDLE_BALL_PERIOD + IDLE_BALL_PERIOD) % IDLE_BALL_PERIOD;
        return u < FLASH_SECONDS ? u : -1.0;
    }

    /** Тёмный обломок: положение в блоках от центра основания, размер и непрозрачность. */
    public static final class Speck {
        public double x;
        public double y;
        public double z;
        public double size;
        public double alpha;
    }

    /**
     * Обломок {@code i} в момент {@code t} секунд после броска: летит от центра по дуге (воздух тормозит его по горизонтали, тяжесть тянет вниз),
     * у земли лежит и гаснет. false, если обломка сейчас не видно.
     */
    public static boolean speck(Speck out, long seed, int i, double t) {
        double tau = t - 0.03 * AnomalyNoise.rand(seed, i, 501);
        if (tau <= 0.0 || t >= SPECK_SECONDS) {
            return false;
        }
        double ang = AnomalyNoise.rand(seed, i, 502) * Math.PI * 2.0;
        double sp = 2.5 + 6.0 * AnomalyNoise.rand(seed, i, 503);
        double vy = 2.0 + 5.5 * AnomalyNoise.rand(seed, i, 504);
        double reach = sp * (1.0 - Math.exp(-1.6 * tau)) / 1.6;
        out.x = Math.cos(ang) * reach;
        out.z = Math.sin(ang) * reach;
        out.y = Math.max(0.03, 0.4 + vy * tau - 7.0 * tau * tau);
        out.size = 0.02 + 0.02 * AnomalyNoise.rand(seed, i, 505);
        out.alpha = 1.0 - smooth((t - 1.0) / 0.7);
        return true;
    }
}
