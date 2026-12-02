package ru.despitechernobyl.core.npc;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.ItemSpec;

/**
 * Настройки платного ремонта у НПС-техника (чистые правила без Minecraft):
 * базовая цена за 1% износа и поправочные коэффициенты по классу снаряжения.
 */
public final class RepairServiceSpec {

    public static final long DEFAULT_PRICE_PER_PERCENT = 12L;

    private static final Map<String, Double> DEFAULT_CLASS_MULTIPLIERS;

    static {
        Map<String, Double> defaults = new LinkedHashMap<>();
        defaults.put("pistol", 0.9);
        defaults.put("armor_light", 1.0);
        defaults.put("smg", 1.2);
        defaults.put("armor_medium", 1.4);
        defaults.put("rifle", 1.5);
        defaults.put("mg", 1.8);
        defaults.put("armor_heavy", 1.8);
        DEFAULT_CLASS_MULTIPLIERS = Collections.unmodifiableMap(defaults);
    }

    public static final RepairServiceSpec DEFAULT =
            new RepairServiceSpec(DEFAULT_PRICE_PER_PERCENT, Collections.<String, Double>emptyMap());

    private final long pricePerPercent;
    private final Map<String, Double> classMultipliers;

    public RepairServiceSpec(long pricePerPercent) {
        this(pricePerPercent, Collections.<String, Double>emptyMap());
    }

    public RepairServiceSpec(long pricePerPercent, Map<String, Double> classMultipliers) {
        this.pricePerPercent = Math.max(1L, pricePerPercent);
        Map<String, Double> copy = new LinkedHashMap<>();
        if (classMultipliers != null) {
            for (Map.Entry<String, Double> e : classMultipliers.entrySet()) {
                if (e.getKey() != null && !e.getKey().trim().isEmpty()
                        && e.getValue() != null && !Double.isNaN(e.getValue()) && !Double.isInfinite(e.getValue())
                        && e.getValue() > 0.0) {
                    copy.put(e.getKey().trim(), Math.max(0.1, e.getValue()));
                }
            }
        }
        this.classMultipliers = Collections.unmodifiableMap(copy);
    }

    public long getPricePerPercent() {
        return pricePerPercent;
    }

    public Map<String, Double> getClassMultipliers() {
        return classMultipliers;
    }

    public RepairServiceSpec withPricePerPercent(long newPricePerPercent) {
        return new RepairServiceSpec(newPricePerPercent, classMultipliers);
    }

    public double classMultiplier(String repairClass) {
        if (repairClass == null || repairClass.trim().isEmpty()) {
            return 1.0;
        }
        Double custom = classMultipliers.get(repairClass);
        if (custom != null) {
            return custom;
        }
        Double def = DEFAULT_CLASS_MULTIPLIERS.get(repairClass);
        return def == null ? 1.0 : def;
    }

    public boolean canRepairItem(ItemSpec spec) {
        return Repair.isTechnicianRepairable(spec);
    }

    /** Стоимость ремонта 1 предмета от {@code currentCondition} до 100% (0, если предмет целый или не чинится). */
    public long repairCost(ItemSpec spec, float currentCondition) {
        return repairCost(spec, currentCondition, 1);
    }

    /** Стоимость ремонта стопки из {@code count} предметов до 100%. */
    public long repairCost(ItemSpec spec, float currentCondition, int count) {
        if (!canRepairItem(spec) || count <= 0) {
            return 0L;
        }
        float clamped = Condition.clamp(currentCondition);
        if (clamped >= Condition.MAX) {
            return 0L;
        }
        double missing = Condition.MAX - clamped;
        double rate = pricePerPercent * classMultiplier(spec.getRepairClass());
        long unitCost = Math.max(1L, Math.round(missing * rate));
        if (unitCost > Long.MAX_VALUE / count) {
            return Long.MAX_VALUE;
        }
        return unitCost * count;
    }

    public static long addCost(long total, long part) {
        if (part <= 0L) {
            return total;
        }
        return total > Long.MAX_VALUE - part ? Long.MAX_VALUE : total + part;
    }
}
