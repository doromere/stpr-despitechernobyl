package ru.despitechernobyl.core.radiation;

/**
 * Шарообразная зона заражения. В ядре зоны полная сила, дальше она плавно спадает до нуля на краю.
 * Это чистая геометрия: Minecraft тут не нужен, поэтому всё проверяется тестами.
 */
public final class RadiationZone {

    /** До какой доли радиуса сила максимальна. */
    private static final double CORE_SHARE = 0.5;

    private final double x;
    private final double y;
    private final double z;
    private final double radius;
    private final double intensity;

    public RadiationZone(double x, double y, double z, double radius, double intensity) {
        if (!(radius > 0.0) || Double.isInfinite(radius)) {
            throw new IllegalArgumentException("radius must be positive: " + radius);
        }
        if (!(intensity >= 0.0) || Double.isInfinite(intensity)) {
            throw new IllegalArgumentException("intensity must be >= 0: " + intensity);
        }
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = radius;
        this.intensity = intensity;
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

    public double getIntensity() {
        return intensity;
    }

    /** Сила излучения в точке (единиц дозы в секунду) без учёта защиты. */
    public double intensityAt(double px, double py, double pz) {
        double dx = px - x;
        double dy = py - y;
        double dz = pz - z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance >= radius) {
            return 0.0;
        }
        double coreRadius = radius * CORE_SHARE;
        if (distance <= coreRadius) {
            return intensity;
        }
        double t = (distance - coreRadius) / (radius - coreRadius); // 0 у границы ядра, 1 на краю
        return intensity * (1.0 - t);
    }
}
