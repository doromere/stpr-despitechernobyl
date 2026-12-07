package ru.despitechernobyl.core.inventory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import ru.despitechernobyl.core.artifact.ArtifactBuild;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.upgrade.ArmorStats;

/**
 * Экипировка игрока: слоты по видам. По одному слоту на каждый вид, кроме приборов (по умолчанию три).
 * Предмет надевается только в слот своего вида ({@link ItemSpec#getSlotKind()}). Исключение: рюкзак и контейнер артефактов
 * делят один слот BACKPACK, игрок выбирает одно из двух.
 * Это правила (ядро): без Minecraft.
 */
public final class EquipmentLoadout {

    public static final int DEFAULT_DEVICE_SLOTS = 6;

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
                int n = kind == SlotKind.DEVICE ? deviceSlots : kind == SlotKind.ARTIFACT ? ArtifactCatalog.MAX_CONTAINER_SLOTS : 1;
                slots.put(kind, new ItemSpec[n]);
                states.put(kind, new ItemState[n]);
            }
        }
    }

    /** В какой слот надевается предмет данного вида. Контейнер артефактов занимает слот рюкзака (одно из двух). */
    public static SlotKind slotFor(SlotKind itemKind) {
        return itemKind == SlotKind.ARTIFACT_CONTAINER ? SlotKind.BACKPACK : itemKind;
    }

    /** Сколько мест под предметы вида {@code kind} есть вообще (для сохранения: у артефактов столько, сколько влезает в самый большой контейнер). */
    public int slotCount(SlotKind kind) {
        ItemSpec[] arr = slots.get(kind);
        return arr == null ? 0 : arr.length;
    }

    /** Сколько мест вида {@code kind} доступно сейчас: у артефактов это число ячеек надетого контейнера (0, если контейнера нет), у остальных то же, что {@link #slotCount}. */
    public int activeSlotCount(SlotKind kind) {
        return kind == SlotKind.ARTIFACT ? activeArtifactSlots() : slotCount(kind);
    }

    /** Сколько ячеек у надетого контейнера артефактов (0, если надет не контейнер или слот рюкзака пуст). */
    public int activeArtifactSlots() {
        ItemSpec container = get(SlotKind.BACKPACK, 0);
        if (container == null || container.getSlotKind() != SlotKind.ARTIFACT_CONTAINER) {
            return 0;
        }
        return Math.min(ArtifactCatalog.MAX_CONTAINER_SLOTS, ArtifactCatalog.current().containerSlots(container.getId()));
    }

    /** Сборка свойств артефактов, лежащих сейчас в ячейках контейнера. */
    public ArtifactBuild artifactBuild() {
        int n = activeArtifactSlots();
        if (n == 0) {
            return ArtifactBuild.EMPTY;
        }
        List<ArtifactBuild.Entry> worn = new ArrayList<>();
        ArtifactCatalog catalog = ArtifactCatalog.current();
        for (int i = 0; i < n; i++) {
            ItemSpec spec = get(SlotKind.ARTIFACT, i);
            ArtifactSpec artifact = spec == null ? null : catalog.get(spec.getId());
            if (artifact != null) {
                worn.add(new ArtifactBuild.Entry(artifact, getState(SlotKind.ARTIFACT, i)));
            }
        }
        return ArtifactBuild.ofEntries(worn);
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
        if (spec == null || !spec.hasCondition()) {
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
        if (kind == SlotKind.ARTIFACT && (index >= activeArtifactSlots() || spec == null || !ArtifactCatalog.current().isArtifact(spec.getId()))) {
            return false; // ячейка есть только у надетого контейнера, и класть можно только артефакт
        }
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
        SlotKind target = slotFor(spec.getSlotKind());
        ItemSpec[] arr = slots.get(target);
        int limit = target == SlotKind.ARTIFACT ? Math.min(arr.length, activeArtifactSlots()) : arr.length;
        for (int i = 0; i < limit; i++) {
            if (arr[i] == null && (target != SlotKind.ARTIFACT || ArtifactCatalog.current().isArtifact(spec.getId()))) {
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
        return Math.max(0.0, sum + artifactBuild().protection(type)); // артефакт со знаком «минус» ослабляет защиту, но ниже нуля она не падает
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
        return Math.max(0.0, Math.min(ArmorStats.MAX_BULLET_RESIST, sum + artifactBuild().bulletResist()));
    }

    /** Суммарная защита надетой брони от кровотечения в процентах (0..95%). */
    public double totalBleedProtection() {
        double sum = 0.0;
        for (Map.Entry<SlotKind, ItemSpec[]> e : slots.entrySet()) {
            ItemSpec[] arr = e.getValue();
            for (int i = 0; i < arr.length; i++) {
                if (arr[i] != null) {
                    sum += ArmorStats.bleedProtection(arr[i], getState(e.getKey(), i));
                }
            }
        }
        return Math.max(0.0, Math.min(ArmorStats.MAX_BLEED_PROTECTION, sum));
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
        return sum + artifactBuild().regenPerSecond();
    }

    /** Множитель скорости от артефактов (1 без них). */
    public double artifactSpeedMultiplier() {
        return artifactBuild().speedMultiplier();
    }

    /** Сколько единиц дозы радиации в секунду выводят артефакты. */
    public double artifactRadiationRemoval() {
        return artifactBuild().radiationRemovalPerSecond();
    }

    /** Прибавка артефактов к запасу здоровья (может быть отрицательной). */
    public double artifactMaxHealthBonus() {
        return artifactBuild().maxHealthBonus();
    }

    /** Защита от разрыва от артефактов (удары мобов), проценты. */
    public double artifactRuptureResist() {
        return artifactBuild().ruptureResist();
    }

    /** Сколько дозы радиации в секунду «фонят» артефакты. */
    public double artifactRadiation() {
        return artifactBuild().radiationPerSecond();
    }

    /** Шанс кровотечения от артефактов, проценты. */
    public double artifactBleedChance() {
        return artifactBuild().bleedChance();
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
