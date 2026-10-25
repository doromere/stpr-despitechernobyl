package ru.despitechernobyl.core.crafting;

/** Идущий крафт: рецепт и сколько секунд уже прошло. Как таймер применения предмета. */
public final class CraftJob {

    private final Recipe recipe;
    private double elapsed;

    public CraftJob(Recipe recipe) {
        this.recipe = recipe;
    }

    public Recipe getRecipe() {
        return recipe;
    }

    /** Проходит время. true, когда крафт закончился (вызывающий должен выдать результат ровно один раз). */
    public boolean advance(double seconds) {
        if (seconds > 0.0) {
            elapsed += seconds;
        }
        return elapsed >= recipe.getSeconds();
    }

    /** Доля выполненного 0..1 (для полоски). */
    public double progress() {
        double total = recipe.getSeconds();
        return total <= 0.0 ? 1.0 : Math.min(1.0, elapsed / total);
    }
}
