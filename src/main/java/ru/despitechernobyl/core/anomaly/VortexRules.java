package ru.despitechernobyl.core.anomaly;

/**
 * Правила аномалии «Воронка» (гравитационная, S.T.A.L.K.E.R.): когда в зону входит живое существо, предмет или болт, воронка
 * запускается и несколько секунд (в игре около 2.5) втягивает всё в радиусе вокруг себя к центру, потом «разряжается»: то, что попало в ядро,
 * сжимается и разрывается. Игрок упрощённо может выжить (получает большой урон), мобы погибают сразу. Здесь только числа и математика
 * без Minecraft (тесты {@code VortexRulesTest}).
 */
public final class VortexRules {

    /** Зона срабатывания по высоте (как у трамплина): от полблока под маркером до 2 блоков над ним. */
    public static final double TRIGGER_HEIGHT = 2.0;
    public static final double TRIGGER_DEPTH = 0.5;
    /** Втягивание действует чуть выше и ниже зоны срабатывания. */
    public static final double PULL_HEIGHT = 3.0;
    public static final double PULL_DEPTH = 1.0;
    public static final double MAX_PULL_RADIUS = 16.0;

    private VortexRules() {
    }

    /** Радиус, в котором воронка тянет к центру, в блоках: радиус зоны, умноженный на {@code scale} (не больше {@link #MAX_PULL_RADIUS}). */
    public static double pullRadius(int radius, double scale) {
        return Math.min(MAX_PULL_RADIUS, Math.max(radius, radius * scale));
    }

    /** Радиус смертельного ядра: не больше заданного и не больше радиуса зоны; не меньше 0.6 блока. */
    public static double coreRadius(int radius, double configured) {
        return Math.max(0.6, Math.min(configured, radius));
    }

    /** Попадает ли точка в зону срабатывания (цилиндр {@code radius} вокруг маркера). */
    public static boolean inTrigger(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -TRIGGER_DEPTH && dy <= TRIGGER_HEIGHT;
    }

    /** Попадает ли точка в область втягивания. */
    public static boolean inPull(double dx, double dy, double dz, double pullRadius) {
        return dx * dx + dz * dz <= pullRadius * pullRadius && dy >= -PULL_DEPTH && dy <= PULL_HEIGHT;
    }

    /** Попадает ли точка в смертельное ядро (шар вокруг центра, чуть вытянутый вверх: в рост игрока). */
    public static boolean inCore(double dx, double dy, double dz, double coreRadius) {
        return dx * dx + dz * dz <= coreRadius * coreRadius && dy >= -TRIGGER_DEPTH && dy <= TRIGGER_HEIGHT * 0.9;
    }

    /**
     * Прибавка к скорости за один тик для тела со смещением {@code (dx, dy, dz)} от центра: в сторону центра, с лёгкой закруткой
     * (по часовой стрелке) и небольшим подъёмом к центру по высоте. Чем ближе к центру, тем сильнее; сила нарастает за время зарядки
     * ({@code progress} от 0 до 1). Вне области втягивания нули. Возвращает {x, y, z}.
     */
    public static double[] pull(double dx, double dy, double dz, double pullRadius, double strength, double progress) {
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > pullRadius || pullRadius <= 0.0) {
            return new double[] {0.0, 0.0, 0.0};
        }
        double ramp = 0.25 + 0.75 * Math.max(0.0, Math.min(1.0, progress));
        double near = 0.35 + 0.65 * (1.0 - dist / pullRadius);
        double force = strength * ramp * near;
        double ix = dist < 1.0e-4 ? 0.0 : -dx / dist;
        double iz = dist < 1.0e-4 ? 0.0 : -dz / dist;
        double swirl = 0.4;
        double ax = (ix + (-iz) * swirl) * force;
        double az = (iz + ix * swirl) * force;
        double ay = dy > 0.5 ? -0.01 * ramp : dy < 0.2 ? 0.02 * ramp : 0.0; // тянет к уровню центра
        return new double[] {ax, ay, az};
    }

    /** Ограничивает горизонтальную скорость, чтобы втягивание не разгоняло тело до безумных значений (блоков за тик). */
    public static double[] clampHorizontal(double vx, double vz, double max) {
        double speed = Math.sqrt(vx * vx + vz * vz);
        if (speed <= max || speed < 1.0e-9) {
            return new double[] {vx, vz};
        }
        double k = max / speed;
        return new double[] {vx * k, vz * k};
    }

    public static int ticks(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 20.0));
    }
}
