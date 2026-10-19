package ru.despitechernobyl.core.inventory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Сортировка сетки одной кнопкой: одинаковые предметы собираются в полные стопки, крупные предметы идут первыми, дальше по названию.
 * Если после пересборки что-то не помещается (бывает при очень плотной укладке), сетка остаётся как была.
 * Это правила (ядро): без Minecraft.
 */
public final class GridSorter {

    private GridSorter() {
    }

    /** Сортирует сетку. true, если расположение изменилось; false, если уже отсортировано или пересобрать не удалось. */
    public static boolean sort(InventoryGrid grid) {
        Map<String, ItemSpec> specs = new LinkedHashMap<>();
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (PlacedItem item : grid.items()) {
            String id = item.getSpec().getId();
            specs.put(id, item.getSpec());
            Integer have = totals.get(id);
            totals.put(id, (have == null ? 0 : have) + item.getCount());
        }
        List<ItemSpec> order = new ArrayList<>(specs.values());
        Collections.sort(order, new Comparator<ItemSpec>() {
            @Override
            public int compare(ItemSpec a, ItemSpec b) {
                int byArea = Integer.compare(b.getWidth() * b.getHeight(), a.getWidth() * a.getHeight());
                return byArea != 0 ? byArea : a.getId().compareTo(b.getId());
            }
        });
        InventoryGrid fresh = new InventoryGrid(grid.getWidth(), grid.getHeight(), grid.isRotationAllowed());
        for (ItemSpec spec : order) {
            if (fresh.add(spec, totals.get(spec.getId())) > 0) {
                return false;
            }
        }
        if (sameLayout(grid, fresh)) {
            return false;
        }
        grid.replaceWith(fresh);
        return true;
    }

    private static boolean sameLayout(InventoryGrid a, InventoryGrid b) {
        List<PlacedItem> x = a.items();
        List<PlacedItem> y = b.items();
        if (x.size() != y.size()) {
            return false;
        }
        for (PlacedItem item : x) {
            PlacedItem other = b.itemAt(item.getX(), item.getY());
            if (other == null || other.getX() != item.getX() || other.getY() != item.getY() || other.isRotated() != item.isRotated()
                    || other.getCount() != item.getCount() || !other.getSpec().getId().equals(item.getSpec().getId())) {
                return false;
            }
        }
        return true;
    }
}
