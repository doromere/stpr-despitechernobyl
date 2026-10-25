package ru.despitechernobyl.core.inventory;

/**
 * Стопка предметов, лежащая в сетке: левый верхний угол (x, y), повёрнута ли на 90 градусов, количество.
 * Неизменяемая: любое изменение создаёт новый объект внутри {@link InventoryGrid}.
 */
public final class PlacedItem {

    private final ItemSpec spec;
    private final int count;
    private final int x;
    private final int y;
    private final boolean rotated;
    private final float condition; // состояние в процентах; у предметов без износа всегда 100

    PlacedItem(ItemSpec spec, int count, int x, int y, boolean rotated) {
        this(spec, count, x, y, rotated, Condition.MAX);
    }

    PlacedItem(ItemSpec spec, int count, int x, int y, boolean rotated, float condition) {
        this.condition = spec.isDurable() ? Condition.clamp(condition) : Condition.MAX;
        this.spec = spec;
        this.count = count;
        this.x = x;
        this.y = y;
        this.rotated = rotated;
    }

    public ItemSpec getSpec() {
        return spec;
    }

    public int getCount() {
        return count;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public boolean isRotated() {
        return rotated;
    }

    /** Состояние в процентах (100 новый, 0 сломан). У предметов без износа всегда 100. */
    public float getCondition() {
        return condition;
    }

    /** Ширина в клетках с учётом поворота. */
    public int getWidth() {
        return rotated ? spec.getHeight() : spec.getWidth();
    }

    /** Высота в клетках с учётом поворота. */
    public int getHeight() {
        return rotated ? spec.getWidth() : spec.getHeight();
    }

    public boolean occupies(int cellX, int cellY) {
        return cellX >= x && cellX < x + getWidth() && cellY >= y && cellY < y + getHeight();
    }

    PlacedItem withCount(int newCount) {
        return new PlacedItem(spec, newCount, x, y, rotated, condition);
    }

    PlacedItem withCondition(float newCondition) {
        return new PlacedItem(spec, count, x, y, rotated, newCondition);
    }

    PlacedItem movedTo(int newX, int newY, boolean newRotated) {
        return new PlacedItem(spec, count, newX, newY, newRotated, condition);
    }
}
