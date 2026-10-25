package ru.despitechernobyl.core.crafting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Рецепт верстака: из каких предметов что получается и сколько секунд идёт крафт.
 * Рецепт либо стартовый (известен всем с начала), либо открывается чертежом {@code blueprint}: пока игрок не изучил чертёж, рецепта в списке нет.
 * Неизменяемый. Это правила (ядро): без Minecraft.
 */
public final class Recipe {

    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,48}");

    private final String id;
    private final List<Ingredient> ingredients;
    private final Ingredient result;
    private final double seconds;
    private final String blueprint;
    private final boolean simple;

    /**
     * @param id           имя рецепта (латиница, цифры, _), например {@code medkit}
     * @param ingredients  что тратится (хотя бы один компонент, предметы не повторяются)
     * @param result       что получается
     * @param seconds      сколько секунд идёт крафт (от 0)
     * @param blueprint    id чертежа, который открывает рецепт, или null для стартового рецепта
     */
    public Recipe(String id, List<Ingredient> ingredients, Ingredient result, double seconds, String blueprint) {
        this(id, ingredients, result, seconds, blueprint, false);
    }

    /** То же, {@code simple}: рецепт можно сделать и без верстака (из рюкзака). */
    public Recipe(String id, List<Ingredient> ingredients, Ingredient result, double seconds, String blueprint, boolean simple) {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("bad recipe id: " + id);
        }
        if (ingredients == null || ingredients.isEmpty() || result == null) {
            throw new IllegalArgumentException("recipe " + id + " needs ingredients and a result");
        }
        if (Double.isNaN(seconds) || Double.isInfinite(seconds) || seconds < 0.0) {
            throw new IllegalArgumentException("recipe " + id + ": bad craft time");
        }
        List<String> seen = new ArrayList<>();
        for (Ingredient in : ingredients) {
            if (seen.contains(in.getItemId())) {
                throw new IllegalArgumentException("recipe " + id + ": duplicate ingredient " + in.getItemId());
            }
            seen.add(in.getItemId());
        }
        this.id = id;
        this.ingredients = Collections.unmodifiableList(new ArrayList<>(ingredients));
        this.result = result;
        this.seconds = seconds;
        this.blueprint = blueprint == null || blueprint.isEmpty() ? null : blueprint;
        this.simple = simple;
    }

    public String getId() {
        return id;
    }

    public List<Ingredient> getIngredients() {
        return ingredients;
    }

    public Ingredient getResult() {
        return result;
    }

    public double getSeconds() {
        return seconds;
    }

    /** Чертёж, открывающий рецепт, или null, если рецепт стартовый. */
    public String getBlueprint() {
        return blueprint;
    }

    /** Можно ли сделать без верстака (самые простые рецепты). */
    public boolean isSimple() {
        return simple;
    }

    public boolean isStarter() {
        return blueprint == null;
    }
}
