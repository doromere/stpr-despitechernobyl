package ru.despitechernobyl.core.crafting;

import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.inventory.PlacedItem;

/**
 * Правила крафта на сетке инвентаря. Компоненты забираются в начале крафта (игрок «заплатил»), готовый предмет добавляется в конце.
 * Если в конце в сетке нет места, остаток возвращает вызывающему: сервер выбросит его на землю у верстака.
 */
public final class Crafting {

    private Crafting() {
    }

    /** Хватает ли компонентов в сетке. */
    public static boolean hasIngredients(InventoryGrid grid, Recipe recipe) {
        for (Ingredient in : recipe.getIngredients()) {
            if (grid.totalCount(in.getItemId()) < in.getCount()) {
                return false;
            }
        }
        return true;
    }

    /** Сколько раз подряд можно сделать рецепт из того, что есть (0, если нельзя ни разу). */
    public static int maxCrafts(InventoryGrid grid, Recipe recipe) {
        int best = Integer.MAX_VALUE;
        for (Ingredient in : recipe.getIngredients()) {
            best = Math.min(best, grid.totalCount(in.getItemId()) / in.getCount());
        }
        return best == Integer.MAX_VALUE ? 0 : best;
    }

    /**
     * Забирает компоненты. Возвращает true, если хватило и всё забрано; если не хватило, в сетке ничего не меняется.
     */
    public static boolean takeIngredients(InventoryGrid grid, Recipe recipe) {
        if (!hasIngredients(grid, recipe)) {
            return false;
        }
        for (Ingredient in : recipe.getIngredients()) {
            int left = in.getCount();
            // стопки перебираем по копии списка: remove меняет сетку
            for (PlacedItem item : grid.items()) {
                if (left == 0) {
                    break;
                }
                if (item.getSpec().getId().equals(in.getItemId())) {
                    left -= grid.remove(item.getX(), item.getY(), left);
                }
            }
        }
        return true;
    }

    /** Возвращает забранные компоненты (отмена крафта). Что не поместилось, возвращается числом штук по порядку рецепта. */
    public static void giveBack(InventoryGrid grid, Recipe recipe, ItemCatalog items) {
        for (Ingredient in : recipe.getIngredients()) {
            grid.add(items.get(in.getItemId()), in.getCount());
        }
    }

    /** Кладёт результат в сетку. Возвращает, сколько штук НЕ поместилось (0 = всё в сетке). */
    public static int deliver(InventoryGrid grid, Recipe recipe, ItemCatalog items) {
        return grid.add(items.get(recipe.getResult().getItemId()), recipe.getResult().getCount());
    }
}
