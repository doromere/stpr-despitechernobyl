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
    private final Boolean personal; // null: решает вид предмета (надеваемое личное, остальное расходуется); true/false: задано явно в items.json
    private final Boolean durable; // null: решает вид предмета (броня и оружие изнашиваются); true/false: задано явно в items.json
    private final String repairClass; // у брони и оружия: какой класс ремнабора подходит; у ремнабора: какой класс он чинит (null: ремонту не подлежит)
    private final int repairUses; // 0: обычный предмет; больше 0: это ремнабор с таким числом использований (состояние 100% это все использования)
    private final double repairSeconds; // сколько секунд длится одно использование ремнабора
    private final double bulletResist; // пулестойкость брони в процентах (снижение урона от пуль и снарядов), 0 у остального
    private final double bleedProtection; // защита брони от кровотечения в процентах (0..100), снижает шанс и силу ран
    private final UseProfile use; // что делает применение (антирад, бинт, аптечка, еда) и сколько секунд длится (под эту длину потом делается анимация)

    public ItemSpec(String id, int width, int height, int maxStack, double weight, boolean rotatable) {
        this(id, width, height, maxStack, weight, rotatable, null);
    }

    public ItemSpec(String id, int width, int height, int maxStack, double weight, boolean rotatable, SlotKind slotKind) {
        this(id, width, height, maxStack, weight, rotatable, slotKind, 0.0, 0.0, Collections.<HazardType, Double>emptyMap(), UseProfile.NONE, null, null, null, 0, 0.0, 0.0, 0.0);
    }

    private ItemSpec(String id, int width, int height, int maxStack, double weight, boolean rotatable, SlotKind slotKind,
                     double capacityBonus, double staminaBonus, Map<HazardType, Double> protection,
                     UseProfile use, Boolean personal, Boolean durable,
                     String repairClass, int repairUses, double repairSeconds, double bulletResist, double bleedProtection) {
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
        this.use = use == null ? UseProfile.NONE : use;
        this.personal = personal;
        this.durable = durable;
        if (repairUses < 0 || repairUses > 100 || !(repairSeconds >= 0.0) || Double.isInfinite(repairSeconds)) {
            throw new IllegalArgumentException("bad repair settings: " + id);
        }
        this.repairClass = repairClass == null || repairClass.isEmpty() ? null : repairClass;
        this.repairUses = repairUses;
        this.repairSeconds = repairSeconds;
        if (!(bulletResist >= 0.0) || bulletResist > 100.0) {
            throw new IllegalArgumentException("bad bulletResist: " + id);
        }
        this.bulletResist = bulletResist;
        if (!(bleedProtection >= 0.0) || bleedProtection > 100.0) {
            throw new IllegalArgumentException("bad bleedProtection: " + id);
        }
        this.bleedProtection = bleedProtection;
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
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, use, personal, durable, repairClass, repairUses, repairSeconds, bulletResist, bleedProtection);
    }

    /** Копия с рейтингом защиты от опасности (100 закрывает уровень 1, 200 уровни 1 и 2 и т.д.). */
    public ItemSpec withProtection(HazardType type, double rating) {
        EnumMap<HazardType, Double> next = new EnumMap<>(HazardType.class);
        next.putAll(protection);
        next.put(type, rating);
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, next, use, personal, durable, repairClass, repairUses, repairSeconds, bulletResist, bleedProtection);
    }

    /** Копия, которую можно применить (антирад): одно применение снижает дозу на {@code radiationCure} и длится {@code useSeconds}. */
    public ItemSpec withUse(double radiationCure, double useSeconds) {
        return withUse(new UseProfile(radiationCure, use.getHeal(), use.getFoodHunger(), use.getFoodSaturation(), useSeconds, use.getToxicCure(), use.getPsiCure(), use.getThermalCure(), use.getBleedCure()));
    }

    /** Копия с полным описанием применения (лечение радиации, здоровья, еда и время). */
    public ItemSpec withUse(UseProfile profile) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, profile, personal, durable, repairClass, repairUses, repairSeconds, bulletResist, bleedProtection);
    }

    /** Копия с явной пометкой «личный» (остаётся при смерти) или «расходуемый» (теряется). */
    public ItemSpec withPersonal(boolean personal) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, use, personal, durable, repairClass, repairUses, repairSeconds, bulletResist, bleedProtection);
    }

    /** Копия с классом ремнабора, который подходит для починки этого предмета (броня и оружие), например {@code armor_light}. */
    public ItemSpec withRepairClass(String repairClass) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, use, personal, durable, repairClass, repairUses, repairSeconds, bulletResist, bleedProtection);
    }

    /**
     * Копия, которая сама ремнабор: чинит предметы класса {@code repairClass}, хватает на {@code uses} использований, одно длится {@code seconds}.
     * Ремнабор изнашивается как броня (состояние 100% это все использования), поэтому он становится предметом с износом.
     */
    public ItemSpec withRepairKit(String repairClass, int uses, double seconds) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, use, personal, true, repairClass, uses, seconds, bulletResist, bleedProtection);
    }

    /** Копия с базовой пулестойкостью в процентах (0..100): на столько режется урон от пуль и снарядов, до улучшений. */
    public ItemSpec withBulletResist(double percent) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, use, personal, durable, repairClass, repairUses, repairSeconds, percent, bleedProtection);
    }

    /** Копия с защитой брони от кровотечения в процентах (0..100): снижает шанс и силу раны при ударе. */
    public ItemSpec withBleedProtection(double percent) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, use, personal, durable, repairClass, repairUses, repairSeconds, bulletResist, percent);
    }

    /** Базовая пулестойкость в процентах (без улучшений и износа). */
    public double getBulletResist() {
        return bulletResist;
    }

    /** Базовая защита брони от кровотечения в процентах (без износа). */
    public double getBleedProtection() {
        return bleedProtection;
    }

    /** Можно ли улучшать предмет ступенями и модификациями: это броня (слот ARMOR) с классом ремнабора, например лёгкий костюм. */
    public boolean isUpgradable() {
        return slotKind == SlotKind.ARMOR && repairClass != null && repairUses == 0;
    }

    /** Класс ремнабора (для предмета с износом: какой нужен; для ремнабора: какой он чинит) или null. */
    public String getRepairClass() {
        return repairClass;
    }

    /** Ремнабор ли это (чинит другие предметы). */
    public boolean isRepairKit() {
        return repairUses > 0 && repairClass != null;
    }

    /** Сколько использований в полном ремнаборе (0, если это не ремнабор). */
    public int getRepairUses() {
        return repairUses;
    }

    public double getRepairSeconds() {
        return repairSeconds;
    }

    /** Можно ли чинить этот предмет ремнабором (есть износ, указан класс, сам не ремнабор). */
    public boolean isRepairable() {
        return isDurable() && repairClass != null && repairUses == 0;
    }

    /** Копия с явной пометкой «изнашивается» (есть состояние в процентах) или «не изнашивается». */
    public ItemSpec withDurable(boolean durable) {
        return new ItemSpec(id, width, height, maxStack, weight, rotatable, slotKind, capacityBonus, staminaBonus, protection, use, personal, durable, repairClass, repairUses, repairSeconds, bulletResist, bleedProtection);
    }

    /**
     * Есть ли у предмета состояние в процентах. Если в items.json не задано явно: броня, основное оружие и пистолет изнашиваются,
     * всё остальное нет (лечение, еда, рюкзаки, приборы).
     */
    public boolean isDurable() {
        if (durable != null) {
            return durable;
        }
        return slotKind == SlotKind.ARMOR || slotKind == SlotKind.PRIMARY_WEAPON || slotKind == SlotKind.SIDEARM;
    }

    /** Артефакт ли это (надевается в ячейку контейнера артефактов). */
    public boolean isArtifact() {
        return slotKind == SlotKind.ARTIFACT;
    }

    /** Хранит ли предмет износ/состояние в процентах: обычные изнашиваемые предметы или артефакты. */
    public boolean hasCondition() {
        return isDurable() || isArtifact();
    }

    /**
     * Остаётся ли предмет у игрока при смерти. Если в items.json не задано явно: надеваемые вещи (броня, оружие, приборы, рюкзаки)
     * личные, всё остальное (лечение, еда, лут, патроны) расходуемое.
     */
    public boolean isPersonal() {
        return personal != null ? personal : slotKind != null;
    }

    /** Можно ли применять предмет из сетки (правый клик, быстрые слоты). */
    public boolean isUsable() {
        return use.hasEffect();
    }

    public UseProfile getUse() {
        return use;
    }

    public double getRadiationCure() {
        return use.getRadiationCure();
    }

    /** На сколько единиц дозы снижает отравление химией одно применение (0, если не антидот). */
    public double getToxicCure() {
        return use.getToxicCure();
    }

    /** На сколько единиц дозы снижает пси-излучение одно применение (0, если не пси-блокатор). */
    public double getPsiCure() {
        return use.getPsiCure();
    }

    /** На сколько единиц дозы снижает термическое заражение одно применение (0, если не охлаждающий гель). */
    public double getThermalCure() {
        return use.getThermalCure();
    }

    /** На сколько процентов снижает кровотечение одно применение (0, если не останавливает кровь). */
    public double getBleedCure() {
        return use.getBleedCure();
    }

    /** Сколько здоровья восстанавливает одно применение (0, если не лечит). */
    public double getHeal() {
        return use.getHeal();
    }

    public double getUseSeconds() {
        return use.getSeconds();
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
