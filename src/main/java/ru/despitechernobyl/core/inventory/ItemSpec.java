package ru.despitechernobyl.core.inventory;

/**
 * Свойства предмета для сетки: размер в клетках, предел стопки, вес и можно ли поворачивать.
 * Это правила (ядро): без Minecraft. Значения приходят из конфига предметов, а не из кода.
 */
public final class ItemSpec {

    private final String id;
    private final int width;
    private final int height;
    private final int maxStack;
    private final double weight;
    private final boolean rotatable;
    private final SlotKind slotKind; // null: предмет не надевается

    public ItemSpec(String id, int width, int height, int maxStack, double weight, boolean rotatable) {
        this(id, width, height, maxStack, weight, rotatable, null);
    }

    public ItemSpec(String id, int width, int height, int maxStack, double weight, boolean rotatable, SlotKind slotKind) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("item id must not be empty");
        }
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException("item size must be at least 1x1: " + id);
        }
        if (maxStack < 1) {
            throw new IllegalArgumentException("maxStack must be at least 1: " + id);
        }
        if (weight < 0 || Double.isNaN(weight) || Double.isInfinite(weight)) {
            throw new IllegalArgumentException("bad weight: " + id);
        }
        this.id = id;
        this.width = width;
        this.height = height;
        this.maxStack = maxStack;
        this.weight = weight;
        this.rotatable = rotatable;
        this.slotKind = slotKind;
    }

    /** Предмет 1×1, стопка до 1, без веса, не поворачивается (значения «по умолчанию»). */
    public static ItemSpec simple(String id) {
        return new ItemSpec(id, 1, 1, 1, 0.0, false);
    }

    public String getId() {
        return id;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getMaxStack() {
        return maxStack;
    }

    public double getWeight() {
        return weight;
    }

    public boolean isRotatable() {
        return rotatable;
    }

    /** В какой слот экипировки надевается предмет, или null, если его только носят в сетке. */
    public SlotKind getSlotKind() {
        return slotKind;
    }
}
