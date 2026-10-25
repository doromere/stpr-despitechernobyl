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
        // группы «предмет + состояние»: предметы с разным износом в одну стопку не собираются
        Map<String, Group> groups = new LinkedHashMap<>();
        for (PlacedItem item : grid.items()) {
            String key = item.getSpec().getId() + "|" + item.getCondition();
            Group g = groups.get(key);
            if (g == null) {
                g = new Group(item.getSpec(), item.getCondition());
                groups.put(key, g);
            }
            g.total += item.getCount();
        }
        List<Group> order = new ArrayList<>(groups.values());
        Collections.sort(order, new Comparator<Group>() {
            @Override
            public int compare(Group a, Group b) {
                ItemSpec sa = a.spec;
                ItemSpec sb = b.spec;
                int byArea = Integer.compare(sb.getWidth() * sb.getHeight(), sa.getWidth() * sa.getHeight());
                if (byArea != 0) {
                    return byArea;
                }
                int byId = sa.getId().compareTo(sb.getId());
                return byId != 0 ? byId : Float.compare(b.condition, a.condition); // сначала целые, потом изношенные
            }
        });
        InventoryGrid fresh = new InventoryGrid(grid.getWidth(), grid.getHeight(), grid.isRotationAllowed());
        for (Group g : order) {
            if (fresh.add(g.spec, g.total, g.condition) > 0) {
                return false;
            }
        }
        if (sameLayout(grid, fresh)) {
            return false;
        }
        grid.replaceWith(fresh);
        return true;
    }

    private static final class Group {
        final ItemSpec spec;
        final float condition;
        int total;

        Group(ItemSpec spec, float condition) {
            this.spec = spec;
            this.condition = condition;
        }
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
                    || other.getCount() != item.getCount() || !other.getSpec().getId().equals(item.getSpec().getId())
                    || Float.compare(other.getCondition(), item.getCondition()) != 0) {
                return false;
            }
        }
        return true;
    }
}
