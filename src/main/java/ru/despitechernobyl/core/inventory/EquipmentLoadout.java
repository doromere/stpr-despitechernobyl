package ru.despitechernobyl.core.inventory;

import java.util.EnumMap;
import java.util.Map;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.upgrade.ArmorStats;

/**
 * Экипировка игрока: слоты по видам. По одному слоту на каждый вид, кроме приборов (по умолчанию три).
 * Предмет надевается только в слот своего вида ({@link ItemSpec#getSlotKind()}). Исключение: рюкзак и контейнер артефактов
 * делят один слот BACKPACK, игрок выбирает одно из двух.
 * Это правила (ядро): без Minecraft.
 */
public final class EquipmentLoadout {

    public static final int DEFAULT_DEVICE_SLOTS = 5;

    private final Map<SlotKind, ItemSpec[]> slots = new EnumMap<>(SlotKind.class);
    private final Map<SlotKind, ItemState[]> states = new EnumMap<>(SlotKind.class); // состояние надетого (износ, ступень, модификации), параллельно slots

    public EquipmentLoadout() {
        this(DEFAULT_DEVICE_SLOTS);
    }

    public EquipmentLoadout(int deviceSlots) {
        if (deviceSlots < 0 || deviceSlots > 8) {
            throw new IllegalArgumentException("deviceSlots must be 0..8: " + deviceSlots);
        }
        for (SlotKind kind : SlotKind.values()) {
            if (kind != SlotKind.ARTIFACT_CONTAINER) { // делит слот с рюкзаком
                int n = kind == SlotKind.DEVICE ? deviceSlots : 1;
                slots.put(kind, new ItemSpec[n]);
                states.put(kind, new ItemState[n]);
            }
        }
    }

    /** В какой слот надевается предмет данного вида. Контейнер артефактов занимает слот рюкзака (одно из двух). */
    public static SlotKind slotFor(SlotKind itemKind) {
        return itemKind == SlotKind.ARTIFACT_CONTAINER ? SlotKind.BACKPACK : itemKind;
    }

    public int slotCount(SlotKind kind) {
        ItemSpec[] arr = slots.get(kind);
        return arr == null ? 0 : arr.length;
    }

    /** Предмет в слоте или null (в том числе при неверном номере слота). */
    public ItemSpec get(SlotKind kind, int index) {
        ItemSpec[] arr = slots.get(kind);
        return arr != null && index >= 0 && index < arr.length ? arr[index] : null;
    }

    /** Состояние надетого предмета в процентах (100, если слот пуст или предмет не изнашивается). */
    public float getCondition(SlotKind kind, int index) {
        return getState(kind, index).getCondition();
    }

    /** Полное состояние надетого предмета (новое, если слот пуст). */
    public ItemState getState(SlotKind kind, int index) {
        ItemState[] arr = states.get(kind);
        return get(kind, index) != null && arr != null && arr[index] != null ? arr[index] : ItemState.NEW;
    }

    /** Меняет износ надетого предмета (износ, ремонт). false, если слот пуст или предмет не изнашивается. */
    public boolean setCondition(SlotKind kind, int index, float condition) {
        ItemSpec spec = get(kind, index);
        if (spec == null || !spec.isDurable()) {
            return false;
        }
        return setState(kind, index, getState(kind, index).withCondition(condition));
    }

    /** Заменяет состояние надетого предмета целиком. false, если слот пуст. */
    public boolean setState(SlotKind kind, int index, ItemState state) {
        ItemSpec spec = get(kind, index);
        if (spec == null) {
            return false;
        }
        states.get(kind)[index] = state.normalizedFor(spec);
        return true;
    }

    public boolean canEquip(ItemSpec spec, SlotKind kind, int index) {
        ItemSpec[] arr = slots.get(kind);
        return arr != null && spec != null && spec.getSlotKind() != null && slotFor(spec.getSlotKind()) == kind
                && index >= 0 && index < arr.length && arr[index] == null;
    }

    /** Надевает предмет в пустой слот своего вида. false, если вид не тот, слот занят или номер неверный. */
    public boolean equip(ItemSpec spec, SlotKind kind, int index) {
        return equip(spec, kind, index, Condition.MAX);
    }

    /** То же с состоянием в процентах (у предметов без износа оно игнорируется). */
    public boolean equip(ItemSpec spec, SlotKind kind, int index, float condition) {
        return equip(spec, kind, index, ItemState.of(condition));
    }

    /** То же с полным состоянием (износ, ступень, модификации). */
    public boolean equip(ItemSpec spec, SlotKind kind, int index, ItemState state) {
        if (!canEquip(spec, kind, index)) {
            return false;
        }
        slots.get(kind)[index] = spec;
        states.get(kind)[index] = state.normalizedFor(spec);
        return true;
    }

    /** Надевает в первый свободный слот своего вида. Возвращает номер слота или -1. */
    public int equipFirstFree(ItemSpec spec) {
        if (spec == null || spec.getSlotKind() == null) {
            return -1;
        }
        ItemSpec[] arr = slots.get(slotFor(spec.getSlotKind()));
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == null) {
                arr[i] = spec;
                states.get(slotFor(spec.getSlotKind()))[i] = ItemState.NEW;
                return i;
            }
        }
        return -1;
    }

    /** Снимает предмет и возвращает его (или null, если слот пуст). */
    public ItemSpec unequip(SlotKind kind, int index) {
        ItemSpec[] arr = slots.get(kind);
        if (arr == null || index < 0 || index >= arr.length) {
            return null;
        }
        ItemSpec old = arr[index];
        arr[index] = null;
        states.get(kind)[index] = ItemState.NEW;
        return old;
    }

    /** Суммарная прибавка к вместимости (рюкзак, модули вроде титановой сетки). */
    public double totalCapacityBonus() {
        double sum = 0.0;
        for (ItemSpec[] arr : slots.values()) {
            for (ItemSpec spec : arr) {
                if (spec != null) {
                    sum += spec.getCapacityBonus();
                }
            }
        }
        return sum;
    }

    /** Суммарная прибавка к выносливости. */
    public double totalStaminaBonus() {
        double sum = 0.0;
        for (ItemSpec[] arr : slots.values()) {
            for (ItemSpec spec : arr) {
                if (spec != null) {
                    sum += spec.getStaminaBonus();
                }
            }
        }
        return sum;
    }

    /** Суммарный рейтинг защиты от опасности со всех надетых предметов (костюм плюс модули), с поправкой на износ и модификации. */
    public double totalProtection(HazardType type) {
        double sum = 0.0;
        for (Map.Entry<SlotKind, ItemSpec[]> e : slots.entrySet()) {
            ItemSpec[] arr = e.getValue();
            for (int i = 0; i < arr.length; i++) {
                if (arr[i] != null) {
                    sum += ArmorStats.protection(arr[i], getState(e.getKey(), i), type);
                }
            }
        }
        return sum;
    }

    /** Суммарная пулестойкость надетого в процентах (не больше {@link ArmorStats#MAX_BULLET_RESIST}). */
    public double totalBulletResistance() {
        double sum = 0.0;
        for (Map.Entry<SlotKind, ItemSpec[]> e : slots.entrySet()) {
            ItemSpec[] arr = e.getValue();
            for (int i = 0; i < arr.length; i++) {
                if (arr[i] != null) {
                    sum += ArmorStats.bulletResist(arr[i], getState(e.getKey(), i));
                }
            }
        }
        return Math.min(ArmorStats.MAX_BULLET_RESIST, sum);
    }

    /** Сколько здоровья в секунду возвращает надетое (модификации вроде стимуляции свёртывания крови). */
    public double totalRegenPerSecond() {
        double sum = 0.0;
        for (Map.Entry<SlotKind, ItemSpec[]> e : slots.entrySet()) {
            ItemSpec[] arr = e.getValue();
            for (int i = 0; i < arr.length; i++) {
                if (arr[i] != null) {
                    sum += ArmorStats.regenPerSecond(arr[i], getState(e.getKey(), i));
                }
            }
        }
        return sum;
    }

    /** Вес надетого (экипировка тоже тяжёлая). */
    public double totalWeight() {
        double sum = 0.0;
        for (Map.Entry<SlotKind, ItemSpec[]> e : slots.entrySet()) {
            ItemSpec[] arr = e.getValue();
            for (int i = 0; i < arr.length; i++) {
                if (arr[i] != null) {
                    sum += arr[i].getWeight() * ArmorStats.weightFactor(arr[i], getState(e.getKey(), i));
                }
            }
        }
        return sum;
    }
}
