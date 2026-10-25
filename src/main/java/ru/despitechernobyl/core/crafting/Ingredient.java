package ru.despitechernobyl.core.crafting;

/** Один компонент рецепта: какой предмет и сколько штук. Неизменяемый. */
public final class Ingredient {

    private final String itemId;
    private final int count;

    public Ingredient(String itemId, int count) {
        if (itemId == null || itemId.isEmpty() || count < 1) {
            throw new IllegalArgumentException("bad ingredient: " + itemId + " x" + count);
        }
        this.itemId = itemId;
        this.count = count;
    }

    public String getItemId() {
        return itemId;
    }

    public int getCount() {
        return count;
    }
}
