package ru.despitechernobyl.core.anomaly;

/**
 * Вид аномалии «Жгучий пух»: параметры прядей и хлопьев, качание и реакция на касание. Числа без Minecraft, рисует клиент ({@code FuzzRenderer}).
 * <p>
 * Референс автора (кадр из S.T.A.L.K.E.R.): высокий бледно-серый полупрозрачный столб из вертикальных прядей, сквозь который видны деревья, он
 * свисает с балки; в оригинале пух похож на мох или лианы, свисающие занавесом. Поэтому столб здесь это несколько десятков длинных прядей
 * (спрайты с волокнистой текстурой), каждая закреплена вверху и качается свободным концом; много тонких полупрозрачных прядей поверх друг друга
 * дают мягкий объём. Вокруг медленно падают хлопья пуха. Когда существо касается пуха, пряди дрожат сильнее и чуть светлеют с тёплым оттенком.
 * <p>
 * Всё считается плавно от времени и номера пряди (без случайных перебросов по кадрам): положение пряди закреплено вверху (качание там ноль),
 * новая «жизнь» хлопьев начинается, когда они ещё невидимы (проверяют тесты {@code FuzzLookTest}).
 */
public final class FuzzLook {

    /** Сколько прядей самое большее у столба (больше радиус, больше прядей). */
    public static final int MAX_STRANDS = 64;
    public static final int MAX_FLAKES = 40;
    /** Сколько разных текстур прядей в атласе {@code fuzz_strands.png} (четыре колонки). */
    public static final int VARIANTS = 4;
    /** На сколько отрезков по длине рисуется прядь (прозрачность и качание плавно меняются от отрезка к отрезку). */
    public static final int SEGMENTS = 8;

    private FuzzLook() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    /** Сколько прядей рисовать у столба радиуса {@code radius}. */
    public static int strandCount(int radius) {
        return Math.min(MAX_STRANDS, 14 + 16 * Math.max(1, radius));
    }

    /** Сколько хлопьев рисовать у столба радиуса {@code radius}. */
    public static int flakeCount(int radius) {
        return Math.min(MAX_FLAKES, 8 + 8 * Math.max(1, radius));
    }

    /** Прядь: закреплена вверху, свободный конец качается. Положение в блоках от оси столба. */
    public static final class Strand {
        public double x;
        public double z;
        /** Ширина пряди, блоков. */
        public double width;
        /** Длина пряди в долях длины столба (0.8..1: рваный нижний край, но столб доходит почти до пола). */
        public double length;
        /** Базовая непрозрачность 0.20..0.34 (прядей много, друг на друге они дают плотность). */
        public double alpha;
        /** Множитель серости 0.72..1: часть прядей темнее, поэтому видна глубина. */
        public double tint;
        /** Номер текстуры пряди в атласе 0..{@link #VARIANTS}-1. */
        public int variant;
        public boolean flip;
        public double phase;
        /** Размах качания свободного конца, блоков. */
        public double amplitude;
        /** Скорость качания, радиан в секунду. */
        public double speed;
        /** Фаза и скорость медленного «дыхания» непрозрачности. */
        public double breathPhase;
        public double breathSpeed;
    }

    /** Считает неизменные параметры пряди {@code i} (положение, размер, цвет, ритм качания). */
    public static void strand(Strand out, long seed, int i, int radius) {
        double ang = AnomalyNoise.rand(seed, i, 701) * Math.PI * 2.0;
        double rho = radius * 0.95 * Math.sqrt(AnomalyNoise.rand(seed, i, 702));
        out.x = Math.cos(ang) * rho;
        out.z = Math.sin(ang) * rho;
        out.width = (0.6 + 0.7 * AnomalyNoise.rand(seed, i, 703)) * (0.85 + 0.15 * Math.min(Math.max(1, radius), 3));
        out.length = 0.8 + 0.2 * Math.sqrt(AnomalyNoise.rand(seed, i, 704));
        out.alpha = 0.20 + 0.14 * AnomalyNoise.rand(seed, i, 705);
        out.tint = 0.72 + 0.28 * AnomalyNoise.rand(seed, i, 706);
        out.variant = (int) (AnomalyNoise.rand(seed, i, 707) * VARIANTS) % VARIANTS;
        out.flip = AnomalyNoise.rand(seed, i, 708) < 0.5;
        out.phase = AnomalyNoise.rand(seed, i, 709) * Math.PI * 2.0;
        out.amplitude = 0.06 + 0.16 * AnomalyNoise.rand(seed, i, 710);
        out.speed = 0.35 + 0.50 * AnomalyNoise.rand(seed, i, 711);
        out.breathPhase = AnomalyNoise.rand(seed, i, 712) * Math.PI * 2.0;
        out.breathSpeed = 0.25 + 0.20 * AnomalyNoise.rand(seed, i, 713);
    }

    /**
     * Смещение точки пряди на доле длины {@code h} (0 вверху, 1 на свободном конце) от прямой вертикали, блоков: {@code out[0]} по x, {@code out[1]} по z.
     * Вверху всегда ноль (прядь закреплена), к концу размах растёт. {@code time} это часы качания (при касании идут быстрее, см. {@link #shiver}).
     */
    public static void sway(double[] out, Strand s, double time, double h) {
        double a = s.amplitude * Math.pow(clamp01(h), 1.4);
        out[0] = a * Math.sin(s.speed * time + s.phase + 1.7 * h) + 0.35 * a * Math.sin(0.61 * s.speed * time + 2.0 * s.phase + 3.1 * h);
        out[1] = a * Math.sin(0.83 * s.speed * time + 1.7 * s.phase + 1.1 * h + 1.0) + 0.35 * a * Math.sin(0.47 * s.speed * time + 2.6 * s.phase + 2.3 * h);
    }

    /** Множитель непрозрачности пряди: медленное «дыхание» 0.76..1. */
    public static double breath(Strand s, double time) {
        return 0.88 + 0.12 * Math.sin(time * s.breathSpeed + s.breathPhase);
    }

    /**
     * Непрозрачность вдоль пряди ({@code h} от 0 у потолка до 1 на свободном конце): у самого потолка слабая (0.25, чтобы не торчал прямой край
     * спрайта), за первую восьмую длины нарастает до полной, держится до семи десятых длины и плавно сходит на нет к свободному концу.
     */
    public static double lengthAlpha(double h) {
        return (0.25 + 0.75 * smooth(h / 0.12)) * (1.0 - smooth((h - 0.70) / 0.30));
    }

    /** Ширина пряди на доле длины {@code h} в долях её ширины: чуть сужается к концу. */
    public static double widthAt(double h) {
        return 1.0 - 0.45 * clamp01(h);
    }

    /** Насколько прядь видна с расстояния {@code distance} (блоков, по горизонтали до оси пряди): вплотную к камере она тает (пропадает ближе 0.3 блока, полная с 1.2), чтобы не закрывать экран. */
    public static double cameraFade(double distance) {
        return smooth((distance - 0.3) / 0.9);
    }

    /**
     * Во сколько раз уже рисовать прядь, когда она близко к камере (0.3..1): вблизи пряди тонкие, как свисающие нити, а не плоские полотнища
     * (когда стоишь внутри столба, видно много нитей вокруг, а не большие прямоугольники). С расстояния 2.5 блока и дальше обычная ширина.
     */
    public static double closeWidth(double distance) {
        return 0.30 + 0.70 * smooth((distance - 0.3) / 2.2);
    }

    // ---------- хлопья пуха

    /** Хлопок: положение в блоках от оси столба по горизонтали, глубина ниже верха столба в блоках. */
    public static final class Flake {
        public double x;
        public double z;
        /** Сколько блоков ниже верха столба (0 это потолок). */
        public double depth;
        /** Полуразмер, блоков. */
        public double size;
        public double alpha;
        /** Поворот картинки, градусов. */
        public double rotation;
    }

    /**
     * Считает хлопок {@code i}: рождается невидимым наверху у потолка, медленно падает вдоль столба, чуть кружит и тает. Новая «жизнь» хлопка (новое место)
     * начинается, когда он невидим.
     *
     * @param time   часы (идут как время)
     * @param radius радиус столба, блоков
     * @param length длина столба, блоков
     * @param level  насколько заметны хлопья 0..1 (издалека и ночью меньше)
     * @return false, если хлопка сейчас нет
     */
    public static boolean flake(Flake out, long seed, int i, double time, int radius, double length, double level) {
        double life = 7.0 + 6.0 * AnomalyNoise.rand(seed, i, 721);
        double u = time / life + AnomalyNoise.rand(seed, i, 722);
        long gen = (long) Math.floor(u);
        double a = u - gen;
        long gs = seed + gen * 0x9E3779B97F4A7C15L;
        double ang = AnomalyNoise.rand(gs, i, 723) * Math.PI * 2.0;
        double rad = radius * (0.15 + 1.10 * Math.sqrt(AnomalyNoise.rand(gs, i, 724)));
        double spin = a * (0.8 + 0.6 * AnomalyNoise.rand(gs, i, 725));
        out.x = Math.cos(ang + spin) * rad + 0.10 * Math.sin(time * 0.9 + i * 1.3);
        out.z = Math.sin(ang + spin) * rad + 0.10 * Math.sin(time * 0.7 + i * 2.1);
        out.depth = 0.1 + a * (length + 0.2);
        out.size = 0.045 + 0.06 * AnomalyNoise.rand(gs, i, 726);
        double peak = 0.20 + 0.25 * AnomalyNoise.rand(gs, i, 727);
        out.alpha = peak * level * smooth(a / 0.10) * (1.0 - smooth((a - 0.80) / 0.20));
        out.rotation = (time * (10.0 + 20.0 * AnomalyNoise.rand(seed, i, 728)) + 360.0 * AnomalyNoise.rand(gs, i, 729)) % 360.0;
        return out.alpha > 0.005;
    }

    // ---------- реакция на касание

    /** Куда стремится вспышка касания, если последнее касание было {@code sinceTouch} секунд назад (касания идут каждые 0.25 с): 1 пока касаются, потом 0. */
    public static double flareTarget(double sinceTouch) {
        return sinceTouch >= 0.0 && sinceTouch < 0.6 ? 1.0 : 0.0;
    }

    /** Плавно ведёт вспышку к цели за кадр: быстро растёт (8 в секунду) и медленно гаснет (1 в секунду), без скачков. */
    public static double approach(double level, double target, double dtSeconds) {
        double rate = target > level ? 8.0 : 1.0;
        double step = rate * Math.max(0.0, dtSeconds);
        return target > level ? Math.min(target, level + step) : Math.max(target, level - step);
    }

    /** Во сколько раз быстрее идут часы качания при вспышке (пряди дрожат, 1..2.2). */
    public static double shiver(double flare) {
        return 1.0 + 1.2 * clamp01(flare);
    }

    /**
     * Общая яркость пуха: в тёмном помещении тусклый (0.42), на свету 1; при вспышке чуть ярче. Свет это уровень освещённости места 0..15
     * (с учётом времени суток).
     */
    public static double brightness(int light, double flare) {
        double b = 0.42 + 0.58 * clamp01(light / 15.0);
        return b * (1.0 + 0.2 * clamp01(flare));
    }

    /**
     * Яркость модели пуха (она и сама тёмно-серая и полупрозрачная, поэтому в тёмном месте гасим её слабее, чем пряди): от 0.7 в темноте до 1 на свету;
     * при касании чуть ярче.
     */
    public static double modelBrightness(int light, double flare) {
        double b = 0.70 + 0.30 * clamp01(light / 15.0);
        return b * (1.0 + 0.1 * clamp01(flare));
    }

    /** Цвет пуха (красный, зелёный, синий в 0..1): бледно-серый с едва заметным тёплым оттенком, при вспышке едва теплеет. */
    public static void tint(double[] out, double flare) {
        double f = 0.12 * clamp01(flare);
        out[0] = 0.90 + (1.00 - 0.90) * f;
        out[1] = 0.90 + (0.70 - 0.90) * f;
        out[2] = 0.86 + (0.45 - 0.86) * f;
    }
}
