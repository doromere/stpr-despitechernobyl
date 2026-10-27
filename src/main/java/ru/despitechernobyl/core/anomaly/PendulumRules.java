package ru.despitechernobyl.core.anomaly;

/**
 * Правила аномалии «Маятник» (вариант «Метронома»): прямая полоса (коридор, мост), по которой туда-сюда ходит волна сжатого воздуха, как качающийся
 * маятник. Кто окажется под волной, получает удар и отбрасывание; проходить нужно, когда волна на другом конце. Волна качается по закону косинуса:
 * у концов она почти замирает, в середине движется быстрее всего, поэтому у концов есть безопасное окно. Положение волны зависит только от времени
 * мира, поэтому сервер (удары) и клиент (рисование) всегда видят её в одном месте. Здесь только числа без Minecraft (тесты {@code PendulumRulesTest}).
 * Ось 0 это полоса вдоль оси X, ось 1 вдоль оси Z; центр полосы в маркере.
 */
public final class PendulumRules {

    public static final int LENGTH_PER_RADIUS = 4;
    public static final int DEFAULT_RADIUS = 3;
    /** Доступные ширины полосы, блоков (по ним переключает правый клик по верхней грани маркера). */
    public static final int[] WIDTHS = {1, 2, 3, 4, 5, 6};
    public static final int DEFAULT_WIDTH = 3;
    /** Высота зоны над землёй (от нижней грани маркера): в рост игрока с запасом на прыжок. */
    public static final double ZONE_HEIGHT = 3.0;
    /** Ниже маркера волна тоже задевает (чтобы не пролезть по краю ступеньки). */
    public static final double ZONE_DEPTH = 0.5;
    /** Половина толщины волны вдоль полосы, блоков. */
    public static final double WAVE_HALF = 1.0;
    /** Сколько тиков одно существо не получает повторный удар от той же волны. */
    public static final int HIT_COOLDOWN_TICKS = 12;
    public static final double DEFAULT_PERIOD = 8.0;

    private PendulumRules() {
    }

    private static int clampRadius(int radius) {
        return Math.max(1, Math.min(8, radius));
    }

    /** Длина полосы в блоках для радиуса маркера 1..8 (4 блока на единицу, от 4 до 32). */
    public static double length(int radius) {
        return LENGTH_PER_RADIUS * clampRadius(radius);
    }

    /** Ближайшая допустимая ширина из {@link #WIDTHS}. */
    public static int clampWidth(int width) {
        int best = WIDTHS[0];
        for (int w : WIDTHS) {
            if (Math.abs(w - width) < Math.abs(best - width)) {
                best = w;
            }
        }
        return best;
    }

    /** Следующая ширина по кругу. */
    public static int nextWidth(int width) {
        int cur = clampWidth(width);
        for (int i = 0; i < WIDTHS.length; i++) {
            if (WIDTHS[i] == cur) {
                return WIDTHS[(i + 1) % WIDTHS.length];
            }
        }
        return DEFAULT_WIDTH;
    }

    /** Ось по взгляду строителя (градусы, 0 = смотрит на юг, +Z): полоса идёт вдоль взгляда. Смотрит на север или юг: вдоль Z (1), иначе вдоль X (0). */
    public static int axisFromYaw(double yawDegrees) {
        double s = Math.sin(Math.toRadians(yawDegrees));
        return Math.abs(s) < Math.sqrt(0.5) ? 1 : 0;
    }

    public static int rotate(int axis) {
        return axis == 0 ? 1 : 0;
    }

    /** Прямоугольник полосы на земле: {minX, minZ, maxX, maxZ} вокруг центра. */
    public static double[] footprint(int axis, double cx, double cz, int radius, int width) {
        double half = length(radius) * 0.5;
        double w = clampWidth(width) * 0.5;
        return axis == 0 ? new double[] {cx - half, cz - w, cx + half, cz + w} : new double[] {cx - w, cz - half, cx + w, cz + half};
    }

    /**
     * Где волна в момент {@code time} (секунды): расстояние от начала полосы вдоль неё, 0..длина. Начинает у начала, к середине периода у конца,
     * к концу периода снова у начала.
     *
     * @param length длина полосы, блоков
     * @param period полный период туда-обратно, секунд
     * @param phase  сдвиг во времени у этого маятника, секунд
     */
    public static double wavePosition(double length, double period, double time, double phase) {
        double p = Math.max(0.5, period);
        return 0.5 * length * (1.0 - Math.cos(2.0 * Math.PI * (time + phase) / p));
    }

    /** Скорость волны, блоков в секунду (плюс: к концу полосы, минус: назад). */
    public static double waveVelocity(double length, double period, double time, double phase) {
        double p = Math.max(0.5, period);
        return 0.5 * length * (2.0 * Math.PI / p) * Math.sin(2.0 * Math.PI * (time + phase) / p);
    }

    /** Наибольшая скорость волны (в середине полосы), блоков в секунду. */
    public static double maxSpeed(double length, double period) {
        return 0.5 * length * (2.0 * Math.PI / Math.max(0.5, period));
    }

    /**
     * Попало ли существо под волну. {@code along} и {@code across} это положение существа вдоль полосы (от её начала) и поперёк (от оси), {@code dy}
     * высота его центра над нижней гранью маркера, {@code halfWidth} половина ширины тела (тело не точка).
     */
    public static boolean hits(double along, double across, double dy, double halfWidth, double length, int width, double wavePos) {
        double w = clampWidth(width) * 0.5;
        return Math.abs(across) <= w + halfWidth && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT
                && along >= -halfWidth && along <= length + halfWidth && Math.abs(along - wavePos) <= WAVE_HALF + halfWidth;
    }
}
