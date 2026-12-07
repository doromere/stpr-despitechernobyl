package ru.despitechernobyl.core.upgrade;

import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Итоговые свойства брони с учётом износа, ступени улучшения и модификаций. Всё считается из состояния предмета и правил
 * {@link UpgradeRules#current()}. Это правила (ядро): без Minecraft.
 */
public final class ArmorStats {

    /** Выше этого пулестойкость не бывает (процентов): одна броня не делает владельца неуязвимым. */
    public static final double MAX_BULLET_RESIST = 90.0;
    /** Верхний предел защиты от кровотечения (процентов). */
    public static final double MAX_BLEED_PROTECTION = 95.0;

    private ArmorStats() {
    }

    private static double wear(ItemSpec spec, ItemState state) {
        return spec.isDurable() ? Condition.effectiveness(state.getCondition()) : 1.0;
    }

    /** Рейтинг защиты от опасности: база плюс модификации, умноженные на износ (сломанная броня не защищает). */
    public static double protection(ItemSpec spec, ItemState state, HazardType type) {
        double rating = spec.getProtection(type);
        if (spec.isUpgradable()) {
            UpgradeRules rules = UpgradeRules.current();
            for (String id : state.getMods()) {
                UpgradeRules.ModDef mod = rules.mod(id);
                if (mod != null) {
                    rating += mod.getProtect(type);
                }
            }
        }
        return rating * wear(spec, state);
    }

    /** Пулестойкость одного предмета в процентах: база, ступень и модификации, умноженные на износ. */
    public static double bulletResist(ItemSpec spec, ItemState state) {
        double value = spec.getBulletResist();
        if (spec.isUpgradable()) {
            UpgradeRules rules = UpgradeRules.current();
            value += rules.bulletBonus(state.getGrade());
            for (String id : state.getMods()) {
                UpgradeRules.ModDef mod = rules.mod(id);
                if (mod != null) {
                    value += mod.getBulletPoints();
                }
            }
        }
        return Math.min(MAX_BULLET_RESIST, value * wear(spec, state));
    }

    /** Защита брони от кровотечения в процентах (0..95%), зависит от износа: сломанная броня не защищает. */
    public static double bleedProtection(ItemSpec spec, ItemState state) {
        double value = spec.getBleedProtection();
        if (value <= 0.0) {
            return 0.0;
        }
        return Math.min(MAX_BLEED_PROTECTION, value * wear(spec, state));
    }

    /** Во сколько раз изменился вес предмета из-за модификаций (полимерные материалы облегчают). */
    public static double weightFactor(ItemSpec spec, ItemState state) {
        if (!spec.isUpgradable() || state.getMods().isEmpty()) {
            return 1.0;
        }
        double percent = 0.0;
        UpgradeRules rules = UpgradeRules.current();
        for (String id : state.getMods()) {
            UpgradeRules.ModDef mod = rules.mod(id);
            if (mod != null) {
                percent += mod.getWeightPercent();
            }
        }
        return Math.max(0.3, 1.0 + percent / 100.0);
    }

    /** Сколько здоровья в секунду возвращают модификации предмета (сломанная броня не лечит). */
    public static double regenPerSecond(ItemSpec spec, ItemState state) {
        if (!spec.isUpgradable() || state.getMods().isEmpty() || Condition.isBroken(state.getCondition())) {
            return 0.0;
        }
        double regen = 0.0;
        UpgradeRules rules = UpgradeRules.current();
        for (String id : state.getMods()) {
            UpgradeRules.ModDef mod = rules.mod(id);
            if (mod != null) {
                regen += mod.getRegenPerSecond();
            }
        }
        return regen;
    }
}
