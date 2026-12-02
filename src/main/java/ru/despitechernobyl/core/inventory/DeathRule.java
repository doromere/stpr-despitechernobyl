package ru.despitechernobyl.core.inventory;

import java.util.ArrayList;
import java.util.List;

/**
 * Правило смерти: расходуемые предметы из сетки теряются, личные (см. {@link ItemSpec#isPersonal()}) и всё надетое остаются.
 * Исключение: артефакты в ячейках контейнера. Они становятся личными только после изучения (решение автора 2026-11-03, механика изучения
 * на лабораторном столе или у учёного позже), поэтому пока не личный артефакт из ячейки теряется, как и расходуемое. Сам контейнер остаётся.
 * Это правила (ядро): без Minecraft. Слой Minecraft сам решает, что делать с потерянным (бросить на землю или уничтожить).
 */
public final class DeathRule {

    private DeathRule() {
    }

    /** Убирает из сетки все расходуемые предметы (и не личные артефакты из ячеек) и возвращает их стопки (клетки и положение уже не важны). Остальное надетое не трогается. */
    public static List<PlacedItem> applyDeath(PlayerInventory inventory) {
        InventoryGrid grid = inventory.getGrid();
        List<PlacedItem> lost = new ArrayList<>();
        for (PlacedItem item : new ArrayList<>(grid.items())) {
            if (!keepsOnDeath(item.getSpec(), item.getState())) {
                grid.remove(item.getX(), item.getY(), item.getCount());
                lost.add(item);
            }
        }
        EquipmentLoadout loadout = inventory.getLoadout();
        for (int i = 0; i < loadout.slotCount(SlotKind.ARTIFACT); i++) {
            ItemSpec spec = loadout.get(SlotKind.ARTIFACT, i);
            ItemState state = loadout.getState(SlotKind.ARTIFACT, i);
            if (spec != null && !keepsOnDeath(spec, state)) {
                loadout.unequip(SlotKind.ARTIFACT, i);
                lost.add(new PlacedItem(spec, 1, 0, 0, false, state));
            }
        }
        return lost;
    }

    /** Личный предмет или изученный артефакт остаётся у владельца после смерти. */
    public static boolean keepsOnDeath(ItemSpec spec, ItemState state) {
        return spec.isPersonal() || (state != null && state.isStudied());
    }
}
