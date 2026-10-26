package ru.despitechernobyl.core.anomaly;

/**
 * Правила аномалии «Карусель» (S.T.A.L.K.E.R.): когда в зону входит живое существо или болт, карусель запускается и несколько секунд (в
 * игре около 5.5) поднимает всё в зоне над землёй и раскручивает по кругу вокруг центра, а в конце швыряет наружу. Урон большой, но не
 * смертельный: часть достаётся от кручения (понемногу, пока крутит), остальное от броска. Обычная броня не спасает. Здесь только числа
 * и математика без Minecraft (тесты {@code WhirlRulesTest}); цикл берём у {@link VortexCycle} (кручение это его «зарядка», бросок это разряд).
 */
public final class WhirlRules {

    /** Зона по высоте: от полблока под маркером до 4 блоков над ним (взлетевшего тоже держит). */
    public static final double ZONE_HEIGHT = 4.0;
    public static final double ZONE_DEPTH = 0.5;
    /** Какая доля общего урона достаётся от кручения (остальное от броска). */
    public static final double SPIN_DAMAGE_SHARE = 0.4;
    /** Как часто бьёт кручение, пока крутит (тиков между ударами). */
    public static final int SPIN_PULSE_TICKS = 10;
    /** Предел горизонтальной скорости при кручении, блоков за тик. */
    public static final double MAX_HORIZONTAL = 0.6;
    /** Поправка на тяжесть: клиент и сервер вычитают её каждый тик, поэтому удержание на высоте просит эту прибавку. */
    public static final double GRAVITY_COMPENSATION = 0.08;

    private WhirlRules() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    /** Сколько тиков карусель отдыхает, если все успели убежать (без броска). */
    public static final int REST_TICKS = 60;
    /** Предел горизонтальной скорости при затягивании (блоков за тик): медленнее бега, чтобы не вышвырнуло. */
    public static final double MAX_PULL_SPEED = 0.45;

    /** Радиус, в котором карусель затягивает: чуть шире зоны срабатывания, чтобы затягиваемого было видно и за краем. */
    public static double pullRadius(double zoneRadius) {
        return zoneRadius * 1.5 + 0.5;
    }

    /** Попадает ли точка со смещением от маркера в зону (цилиндр {@code radius}). */
    public static boolean inZone(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT;
    }

    /**
     * Прибавка к скорости за тик при затягивании, блоков за тик за тик: к центру с небольшой закруткой. Сначала едва заметная (на земле она
     * даёт снос около 0.04 блока за тик: легко уйти), потом нарастает с квадратом доли {@code progress} (0..1): к 70% уже трудно выйти шагом,
     * к 85% не уйти и бегом (трение на земле 0.546 за тик, снос в 2.2 раза больше прибавки; шаг 0.216, бег 0.28). Возвращает {ax, az};
     * вне радиуса затягивания нули.
     */
    public static double[] pullAcceleration(double dx, double dz, double pullRadius, double progress, double strength) {
        double r = Math.sqrt(dx * dx + dz * dz);
        if (r > pullRadius || pullRadius <= 0.0) {
            return new double[] {0.0, 0.0};
        }
        double p = clamp01(progress);
        double near = 0.6 + 0.4 * (1.0 - r / pullRadius);
        double a = strength * (0.012 + 0.2 * p * p) * near;
        double ix = r < 1.0e-4 ? 0.0 : -dx / r;
        double iz = r < 1.0e-4 ? 0.0 : -dz / r;
        return new double[] {(ix + iz * 0.35) * a, (iz - ix * 0.35) * a}; // закрутка в ту же сторону, что у кручения
    }

    /** Угловая скорость кручения, радиан в секунду: раскручивается от 0.8 до 3.2 за первую треть. {@code progress} от 0 до 1. */
    public static double omega(double progress) {
        return 0.8 + 2.4 * smooth(progress / 0.35);
    }

    /**
     * Желаемая горизонтальная скорость тела со смещением {@code (dx, dz)} от центра, блоков за тик: по окружности против часовой стрелки
     * и немного к радиусу вращения (не ближе 0.7 блока к центру и не дальше 85% радиуса зоны), чтобы тело не вылетало и не падало в центр.
     * Возвращает {vx, vz}.
     */
    public static double[] spinVelocity(double dx, double dz, double zoneRadius, double progress) {
        double r = Math.sqrt(dx * dx + dz * dz);
        double ux = r < 1.0e-4 ? 1.0 : dx / r;
        double uz = r < 1.0e-4 ? 0.0 : dz / r;
        double orbit = Math.max(0.7, Math.min(r, Math.max(0.7, zoneRadius * 0.85)));
        double tangent = omega(progress) * orbit / 20.0;
        double radial = (orbit - r) * 0.25;
        double vx = -uz * tangent + ux * radial;
        double vz = ux * tangent + uz * radial;
        double speed = Math.sqrt(vx * vx + vz * vz);
        if (speed > MAX_HORIZONTAL) {
            double k = MAX_HORIZONTAL / speed;
            vx *= k;
            vz *= k;
        }
        return new double[] {vx, vz};
    }

    /** Высота, на которой тело держится над маркером: за первые 18% поднимается на {@code lift} блоков и покачивается вверх-вниз (от 0.35 блока). */
    public static double liftTarget(double progress, int elapsedTicks, double lift) {
        double up = smooth(progress / 0.18);
        return up * (lift + 0.35 * Math.sin(elapsedTicks * 0.2));
    }

    /**
     * Вертикальная скорость, блоков за тик, чтобы тело шло к высоте {@code target} (с поправкой на тяжесть). Покачивание заставляет игрока
     * иногда падать быстрее 0.03 блока за тик: без этого сервер считал бы его «летающим» и выбрасывал.
     */
    public static double liftVelocity(double dy, double target) {
        double v = (target - dy) * 0.25;
        v = Math.max(-0.35, Math.min(0.35, v));
        return v + GRAVITY_COMPENSATION;
    }

    /** Скорость броска, блоков за тик: наружу от центра с лёгким продолжением вращения и подбросом. Возвращает {vx, vy, vz}. */
    public static double[] throwVelocity(double dx, double dz, double speed) {
        double r = Math.sqrt(dx * dx + dz * dz);
        double ux = r < 1.0e-4 ? 1.0 : dx / r;
        double uz = r < 1.0e-4 ? 0.0 : dz / r;
        double hx = ux * 0.85 - uz * 0.5;
        double hz = uz * 0.85 + ux * 0.5;
        double len = Math.sqrt(hx * hx + hz * hz);
        return new double[] {hx / len * speed, 0.22, hz / len * speed};
    }

    /** Сколько ударов кручения получит тот, кого крутило всё время ({@code spinTicks}): удары в тики 0, 10, 20 и так далее. */
    public static int spinPulses(int spinTicks) {
        return Math.max(1, (spinTicks + SPIN_PULSE_TICKS - 1) / SPIN_PULSE_TICKS);
    }

    /** Урон одного удара кручения: доля {@link #SPIN_DAMAGE_SHARE} общего урона, поделённая на число ударов. */
    public static double spinPulseDamage(double total, int pulses) {
        if (!(total > 0.0) || pulses < 1) {
            return 0.0;
        }
        return total * SPIN_DAMAGE_SHARE / pulses;
    }

    /** Урон броска: остаток общего урона. */
    public static double throwDamage(double total) {
        return total > 0.0 ? total * (1.0 - SPIN_DAMAGE_SHARE) : 0.0;
    }
}
