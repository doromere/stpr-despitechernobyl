package ru.despitechernobyl.core.inventory;

import java.util.ArrayList;
import java.util.List;

/**
 * Правило смерти: расходуемые предметы из сетки теряются, личные (см. {@link ItemSpec#isPersonal()}) и всё надетое остаются.
 * Это правила (ядро): без Minecraft. Слой Minecraft сам решает, что делать с потерянным (бросить на землю или уничтожить).
 */
public final class DeathRule {

    private DeathRule() {
    }

    /** Убирает из сетки все расходуемые предметы и возвращает их стопки (клетки и положение уже не важны). Надетое не трогается. */
    public static List<PlacedItem> applyDeath(PlayerInventory inventory) {
        InventoryGrid grid = inventory.getGrid();
        List<PlacedItem> lost = new ArrayList<>();
        for (PlacedItem item : new ArrayList<>(grid.items())) {
            if (!item.getSpec().isPersonal()) {
                grid.remove(item.getX(), item.getY(), item.getCount());
                lost.add(item);
            }
        }
        return lost;
    }
}
