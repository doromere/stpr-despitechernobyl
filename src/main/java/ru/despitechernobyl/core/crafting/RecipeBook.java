package ru.despitechernobyl.core.crafting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Какие рецепты знает игрок: все стартовые плюс те, чьи чертежи он изучил. Хранится у игрока и сохраняется вместе с ним.
 * Изученный чертёж помнится по id рецепта, поэтому после правки каталога ничего не ломается: неизвестный рецепт просто не показывается.
 */
public final class RecipeBook {

    private final Set<String> learned = new LinkedHashSet<>();

    public RecipeBook() {
    }

    public RecipeBook(Set<String> learnedIds) {
        learned.addAll(learnedIds);
    }

    /** Изучить рецепт. false, если уже был изучен. */
    public boolean learn(String recipeId) {
        return recipeId != null && !recipeId.isEmpty() && learned.add(recipeId);
    }

    public boolean forget(String recipeId) {
        return learned.remove(recipeId);
    }

    public Set<String> learnedIds() {
        return Collections.unmodifiableSet(learned);
    }

    public boolean knows(Recipe recipe) {
        return recipe.isStarter() || learned.contains(recipe.getId());
    }

    /** Рецепты каталога, доступные игроку, в порядке каталога. */
    public List<Recipe> known(RecipeCatalog catalog) {
        List<Recipe> result = new ArrayList<>();
        for (Recipe recipe : catalog.all()) {
            if (knows(recipe)) {
                result.add(recipe);
            }
        }
        return result;
    }
}
