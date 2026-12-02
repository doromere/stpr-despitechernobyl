package ru.despitechernobyl.core.quest;

/**
 * Координатная точка и радиус для целей посещения области и замера аномалий.
 */
public final class AreaPoint {

    private final int dimension;
    private final double x;
    private final double y;
    private final double z;
    private final double radius;

    public AreaPoint(int dimension, double x, double y, double z, double radius) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = Math.max(0.5, radius);
    }

    public int getDimension() {
        return dimension;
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

    public boolean contains(int dim, double px, double py, double pz) {
        if (dim != dimension) {
            return false;
        }
        double dx = px - x;
        double dy = py - y;
        double dz = pz - z;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /** Ключ для мировых переопределений точки через /dc quest setpoint. */
    public static String pointKey(String questId, int stageIndex, int objectiveIndex) {
        return questId + ":" + stageIndex + ":" + objectiveIndex;
    }
}
