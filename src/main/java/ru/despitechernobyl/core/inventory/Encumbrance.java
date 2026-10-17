package ru.despitechernobyl.core.inventory;

/** Состояние перегруза для текущего веса: чистая функция, сервер считает её сам и не доверяет клиенту. */
public final class Encumbrance {

    public enum Level { NORMAL, HEAVY, IMMOBILE }

    private final Level level;
    private final double speedMultiplier;

    private Encumbrance(Level level, double speedMultiplier) {
        this.level = level;
        this.speedMultiplier = speedMultiplier;
    }

    public static Encumbrance evaluate(double weight, CarryProfile profile, EncumbranceSettings settings) {
        if (!(weight >= 0.0)) {
            throw new IllegalArgumentException("weight must be >= 0: " + weight);
        }
        double capacity = profile.getCapacity();
        if (weight <= capacity) {
            return new Encumbrance(Level.NORMAL, 1.0);
        }
        double hardLimit = capacity * (1.0 + settings.getOverloadMargin());
        if (weight >= hardLimit) {
            return new Encumbrance(Level.IMMOBILE, 0.0);
        }
        double t = (weight - capacity) / (hardLimit - capacity); // 0..1
        return new Encumbrance(Level.HEAVY, 1.0 - t * (1.0 - settings.getMinSpeed()));
    }

    public Level getLevel() {
        return level;
    }

    /** Множитель скорости ходьбы: 1 без перегруза, 0 когда идти нельзя. */
    public double getSpeedMultiplier() {
        return speedMultiplier;
    }

    public boolean canSprint() {
        return level == Level.NORMAL;
    }

    public boolean canMove() {
        return level != Level.IMMOBILE;
    }
}
