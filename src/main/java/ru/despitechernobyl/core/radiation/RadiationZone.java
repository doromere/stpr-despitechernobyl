package ru.despitechernobyl.core.radiation;

/**
 * Шарообразная зона заражения заданного уровня опасности (1..5). В ядре зоны опасность полная,
 * дальше она плавно спадает до нуля на краю (множитель {@link #falloffAt}).
 * Это чистая геометрия: Minecraft тут не нужен, поэтому всё проверяется тестами.
 */
public final class RadiationZone {

    /** Наибольший допустимый радиус зоны (блоков). */
    public static final double MAX_RADIUS = 128.0;

    /** До какой доли радиуса опасность максимальна. */
    private static final double CORE_SHARE = 0.5;

    private final double x;
    private final double y;
    private final double z;
    private final double radius;
    private final int level;

    public RadiationZone(double x, double y, double z, double radius, int level) {
        if (!(radius > 0.0) || radius > MAX_RADIUS) {
            throw new IllegalArgumentException("radius must be in (0, " + MAX_RADIUS + "]: " + radius);
        }
        if (level < HazardLevels.MIN_LEVEL || level > HazardLevels.MAX_LEVEL) {
            throw new IllegalArgumentException("level must be 1..5: " + level);
        }
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = radius;
        this.level = level;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    public double getRadius() {
        return radius;
    }

    public int getLevel() {
        return level;
    }

    /** Множитель силы в точке: 1 в ядре, плавно до 0 на краю, 0 за пределами зоны. */
    public double falloffAt(double px, double py, double pz) {
        double dx = px - x;
        double dy = py - y;
        double dz = pz - z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance >= radius) {
            return 0.0;
        }
        double coreRadius = radius * CORE_SHARE;
        if (distance <= coreRadius) {
            return 1.0;
        }
        return 1.0 - (distance - coreRadius) / (radius - coreRadius);
    }
}
