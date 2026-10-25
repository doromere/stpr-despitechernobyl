package ru.despitechernobyl.core.inventory;

/**
 * Износ надетой брони от полученного урона. Каждый удар отнимает у надетых предметов брони {@code урон × percentPerDamage} процентов
 * состояния; сломанная броня (0%) остаётся надетой и ничего не защищает, пока её не починят.
 * Это правила (ядро): без Minecraft; какой урон считать, решает слой Minecraft.
 */
public final class ArmorWear {

    private ArmorWear() {
    }

    /** Сколько процентов состояния теряет броня от урона (единицы здоровья Minecraft: 2 это одно сердце). */
    public static double wearFor(double damage, double percentPerDamage) {
        if (!(damage > 0.0) || !(percentPerDamage > 0.0)) {
            return 0.0;
        }
        return damage * percentPerDamage;
    }

    /** Изнашивает всю надетую броню. true, если что-то изменилось (нужно отправить инвентарь клиенту). */
    public static boolean apply(EquipmentLoadout loadout, double damage, double percentPerDamage) {
        double amount = wearFor(damage, percentPerDamage);
        if (amount <= 0.0) {
            return false;
        }
        boolean changed = false;
        for (int i = 0; i < loadout.slotCount(SlotKind.ARMOR); i++) {
            ItemSpec spec = loadout.get(SlotKind.ARMOR, i);
            if (spec == null || !spec.isDurable()) {
                continue;
            }
            float before = loadout.getCondition(SlotKind.ARMOR, i);
            float after = Condition.worn(before, amount);
            if (after != before) {
                loadout.setCondition(SlotKind.ARMOR, i, after);
                changed = true;
            }
        }
        return changed;
    }
}
