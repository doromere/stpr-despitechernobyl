package ru.despitechernobyl.core.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.QuickUse;
import ru.despitechernobyl.core.inventory.SlotKind;

/**
 * Модель 8 фиксированных секторов нового кругового меню (art/ui/new_circle.png):
 * 1: Бинт, 2: Аптечка, 3: Антирад / препараты от заражений, 4: Еда,
 * 5: Вода, 6: Граната, 7: Болт, 8: Пустой слот (+).
 * Чистое ядро (без Minecraft).
 */
public final class RadialWheelModel {

    public static final int SECTOR_COUNT = 8;

    public enum SectorType {
        BANDAGE,
        MEDKIT,
        ANTIRAD,
        FOOD,
        WATER,
        GRENADE,
        BOLT,
        EMPTY
    }

    public static final class SectorEntry {
        private final int index;
        private final SectorType type;
        private final ItemSpec item;
        private final int count;

        public SectorEntry(int index, SectorType type, ItemSpec item, int count) {
            this.index = index;
            this.type = type;
            this.item = item;
            this.count = Math.max(0, count);
        }

        public int getIndex() {
            return index;
        }

        public SectorType getType() {
            return type;
        }

        public ItemSpec getItem() {
            return item;
        }

        public int getCount() {
            return count;
        }

        public boolean hasItem() {
            return item != null && count > 0;
        }

        public boolean isEmptySlot() {
            return type == SectorType.EMPTY;
        }
    }

    private RadialWheelModel() {
    }

    /** Собирает все 8 секторов кругового меню по текущему рюкзаку игрока. */
    public static List<SectorEntry> resolve(InventoryGrid grid) {
        List<SectorEntry> out = new ArrayList<>(SECTOR_COUNT);
        SectorType[] order = SectorType.values();
        for (int i = 0; i < order.length; i++) {
            SectorType type = order[i];
            if (type == SectorType.EMPTY || grid == null) {
                out.add(new SectorEntry(i, type, null, 0));
                continue;
            }
            ItemSpec best = findBest(grid, type);
            int count = best != null ? grid.totalCount(best.getId()) : 0;
            out.add(new SectorEntry(i, type, best, count));
        }
        return Collections.unmodifiableList(out);
    }

    private static ItemSpec findBest(InventoryGrid grid, SectorType type) {
        ItemSpec best = null;
        int bestPriority = Integer.MAX_VALUE;
        for (PlacedItem placed : grid.items()) {
            ItemSpec spec = placed.getSpec();
            int prio = priorityFor(spec, type);
            if (prio < bestPriority || (prio == bestPriority && best != null && spec.getId().compareTo(best.getId()) < 0)) {
                bestPriority = prio;
                best = spec;
            }
        }
        return bestPriority < Integer.MAX_VALUE ? best : null;
    }

    private static int priorityFor(ItemSpec spec, SectorType type) {
        String id = spec.getId().toLowerCase(Locale.ROOT);
        switch (type) {
            case BANDAGE:
                if (id.contains("bandage")) {
                    return 0;
                }
                return QuickUse.isBandage(spec) ? 1 : Integer.MAX_VALUE;
            case MEDKIT:
                if (id.contains("medkit")) {
                    return 0;
                }
                return (spec.getHeal() > 0.0 && !QuickUse.isBandage(spec)) ? 1 : Integer.MAX_VALUE;
            case ANTIRAD:
                if (id.contains("anti_rad") || id.contains("antirad")) {
                    return 0;
                }
                if (spec.getRadiationCure() > 0.0) {
                    return 1;
                }
                if (spec.getToxicCure() > 0.0) {
                    return 2;
                }
                if (spec.getPsiCure() > 0.0) {
                    return 3;
                }
                if (spec.getThermalCure() > 0.0) {
                    return 4;
                }
                return Integer.MAX_VALUE;
            case FOOD:
                if (id.contains("canned_food") || id.contains("ration")) {
                    return 0;
                }
                return (spec.getUse().getFoodHunger() > 0.0 && !id.contains("water")) ? 1 : Integer.MAX_VALUE;
            case WATER:
                return (id.contains("water") || id.contains("flask") || id.contains("drink")) ? 0 : Integer.MAX_VALUE;
            case GRENADE:
                return (spec.getSlotKind() == SlotKind.GRENADE || id.contains("grenade")) ? 0 : Integer.MAX_VALUE;
            case BOLT:
                return (id.equals("despitechernobyl:bolt") || id.endsWith(":bolt")) ? 0 : Integer.MAX_VALUE;
            default:
                return Integer.MAX_VALUE;
        }
    }
}
