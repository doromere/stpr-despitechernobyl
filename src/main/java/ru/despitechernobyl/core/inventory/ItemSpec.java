package ru.despitechernobyl.core.inventory;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import ru.despitechernobyl.core.radiation.HazardType;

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
    private final double capacityBonus; // для рюкзаков: прибавка к переносимому весу
    private final double staminaBonus; // для рюкзаков: прибавка к выносливости
    private final Map<HazardType, Double> protection; // рейтинги защиты (костюм, модули)
    private final double radiationCure; // для антирада: на сколько единиц дозы снижает одно применение (0: не лечит)
    private final double useSeconds; // сколько секунд длится применение (под эту длину потом делается анимация)

    public ItemSpec(String id, int width, int height, int maxStack, double weight, boolean rotatable) {
        this(id, width, height, maxStack, weight, rotatable, null);
    }

    public ItemSpec(String id, int width, int height, int maxStack, double weight, boolean rotatable, SlotKind slotKind) {
        this(id, width, height, maxStack, weight, rotatable, slotKind, 0.0, 0.0, Collections.<HazardType, Double>emptyMap(), 0.0, 0.0);
    }

    private ItemSpec(String id, int width, int height, int maxStack, double weight, boolean rotatable, SlotKind slotKind,
                     double capacityBonus, double staminaBonus, Map<HazardType, Double> protection,
                     double radiationCure, double useSeconds) {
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
        if (capacityBonus < 0 || Double.isNaN(capacityBonus) || Double.isInfinite(capacityBonus)
                || staminaBonus < 0 || Double.isNaN(staminaBonus) || Double.isInfinite(staminaBonus)) {
            throw new IllegalArgumentException("bad bonus: " + id);
        }
        if (radiationCure < 0 || Double.isNaN(radiationCure) || Double.isInfinite(radiationCure)
                || useSeconds < 0 || Double.isNaN(useSeconds) || Double.isInfinite(useSeconds)) {
            throw new IllegalArgumentException("bad use values: " + id);
        }
        this.radiationCure = radiationCure;
        this.useSeconds = useSeconds;
        this.slotKind = slotKind;
        this.capacityBonus = capacityBonus;
        this.staminaBonus = staminaBonus;
        EnumMap<HazardType, Double> copy = new EnumMap<>(HazardType.class);
        for (Map.Entry<HazardType, Double> e : protection.entrySet()) {
            double rating = e.getValue();
            if (!(rating >= 0.0) || Double.isInfinite(rating)) {
                throw new IllegalArgumentException("bad protection rating: " + id);
            }
            copy.put(e.getKey(), rating);
        }
        this.protection = Collections.unmodifiableMap(copy);
    }

    /** Копия с бонусами рюкзака: прибавка к вместимости (вес) и к выносливости. */
    public ItemSpec withBonuses(double capacityBonus, double staminaBonus) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, radiationCure, useSeconds);
    }

    /** Копия с рейтингом защиты от опасности (100 закрывает уровень 1, 200 уровни 1 и 2 и т.д.). */
    public ItemSpec withProtection(HazardType type, double rating) {
        EnumMap<HazardType, Double> next = new EnumMap<>(HazardType.class);
        next.putAll(protection);
        next.put(type, rating);
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, next, radiationCure, useSeconds);
    }

    /** Копия, которую можно применить (антирад): одно применение снижает дозу на {@code radiationCure} и длится {@code useSeconds}. */
    public ItemSpec withUse(double radiationCure, double useSeconds) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection,
                radiationCure, useSeconds);
    }

    /** Можно ли применять предмет из сетки (правый клик). */
    public boolean isUsable() {
        return radiationCure > 0.0;
    }

    public double getRadiationCure() {
        return radiationCure;
    }

    public double getUseSeconds() {
        return useSeconds;
    }

    /** Рейтинг защиты этого предмета от опасности (0, если нет). */
    public double getProtection(HazardType type) {
        Double rating = protection.get(type);
        return rating == null ? 0.0 : rating;
    }

    public double getCapacityBonus() {
        return capacityBonus;
    }

    public double getStaminaBonus() {
        return staminaBonus;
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
