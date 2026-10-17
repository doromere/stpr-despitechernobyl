package ru.despitechernobyl.core.inventory;

import java.util.EnumMap;
import java.util.Map;

/**
 * Экипировка игрока: слоты по видам. По одному слоту на каждый вид, кроме приборов (по умолчанию три).
 * Предмет надевается только в слот своего вида ({@link ItemSpec#getSlotKind()}).
 * Это правила (ядро): без Minecraft.
 */
public final class EquipmentLoadout {

    public static final int DEFAULT_DEVICE_SLOTS = 3;

    private final Map<SlotKind, ItemSpec[]> slots = new EnumMap<>(SlotKind.class);

    public EquipmentLoadout() {
        this(DEFAULT_DEVICE_SLOTS);
    }

    public EquipmentLoadout(int deviceSlots) {
        if (deviceSlots < 0 || deviceSlots > 8) {
            throw new IllegalArgumentException("deviceSlots must be 0..8: " + deviceSlots);
        }
        for (SlotKind kind : SlotKind.values()) {
            slots.put(kind, new ItemSpec[kind == SlotKind.DEVICE ? deviceSlots : 1]);
        }
    }

    public int slotCount(SlotKind kind) {
        return slots.get(kind).length;
    }

    /** Предмет в слоте или null (в том числе при неверном номере слота). */
    public ItemSpec get(SlotKind kind, int index) {
        ItemSpec[] arr = slots.get(kind);
        return index >= 0 && index < arr.length ? arr[index] : null;
    }

    public boolean canEquip(ItemSpec spec, SlotKind kind, int index) {
        ItemSpec[] arr = slots.get(kind);
        return spec != null && spec.getSlotKind() == kind && index >= 0 && index < arr.length && arr[index] == null;
    }

    /** Надевает предмет в пустой слот своего вида. false, если вид не тот, слот занят или номер неверный. */
    public boolean equip(ItemSpec spec, SlotKind kind, int index) {
        if (!canEquip(spec, kind, index)) {
            return false;
        }
        slots.get(kind)[index] = spec;
        return true;
    }

    /** Надевает в первый свободный слот своего вида. Возвращает номер слота или -1. */
    public int equipFirstFree(ItemSpec spec) {
        if (spec == null || spec.getSlotKind() == null) {
            return -1;
        }
        ItemSpec[] arr = slots.get(spec.getSlotKind());
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == null) {
                arr[i] = spec;
                return i;
            }
        }
        return -1;
    }

    /** Снимает предмет и возвращает его (или null, если слот пуст). */
    public ItemSpec unequip(SlotKind kind, int index) {
        ItemSpec[] arr = slots.get(kind);
        if (index < 0 || index >= arr.length) {
            return null;
        }
        ItemSpec old = arr[index];
        arr[index] = null;
        return old;
    }

    /** Вес надетого (экипировка тоже тяжёлая). */
    public double totalWeight() {
        double sum = 0.0;
        for (ItemSpec[] arr : slots.values()) {
            for (ItemSpec spec : arr) {
                if (spec != null) {
                    sum += spec.getWeight();
                }
            }
        }
        return sum;
    }
}
