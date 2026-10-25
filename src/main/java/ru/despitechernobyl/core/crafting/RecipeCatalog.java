package ru.despitechernobyl.core.crafting;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Все рецепты игры в порядке, как заданы в файле. Повтор id считается ошибкой. */
public final class RecipeCatalog {

    private final Map<String, Recipe> recipes = new LinkedHashMap<>();

    public RecipeCatalog(Collection<Recipe> list) {
        for (Recipe recipe : list) {
            if (recipes.put(recipe.getId(), recipe) != null) {
                throw new IllegalArgumentException("duplicate recipe id: " + recipe.getId());
            }
        }
    }

    public static RecipeCatalog empty() {
        return new RecipeCatalog(Collections.<Recipe>emptyList());
    }

    public Recipe get(String id) {
        return recipes.get(id);
    }

    public List<Recipe> all() {
        return new ArrayList<>(recipes.values());
    }

    public int size() {
        return recipes.size();
    }

    /** Рецепт, который открывает чертёж {@code blueprintId}, или null. */
    public Recipe forBlueprint(String blueprintId) {
        for (Recipe recipe : recipes.values()) {
            if (blueprintId != null && blueprintId.equals(recipe.getBlueprint())) {
                return recipe;
            }
        }
        return null;
    }
}
