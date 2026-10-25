package ru.despitechernobyl.core.crafting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.inventory.ItemSpec;

public class CraftingTest {

    private static final ItemSpec SCRAP = new ItemSpec("scrap", 1, 1, 8, 0.1, false);
    private static final ItemSpec CLOTH = new ItemSpec("cloth", 1, 1, 8, 0.1, false);
    private static final ItemSpec BANDAGE = new ItemSpec("bandage", 1, 1, 8, 0.1, false);
    private static final ItemCatalog ITEMS = new ItemCatalog(Arrays.asList(SCRAP, CLOTH, BANDAGE));

    private static Recipe bandage() {
        return new Recipe("bandage", Arrays.asList(new Ingredient("cloth", 2), new Ingredient("scrap", 1)), new Ingredient("bandage", 2), 3.0, null);
    }

    private static InventoryGrid grid() {
        return new InventoryGrid(4, 4, true);
    }

    @Test
    public void ingredientsAreCheckedAndTaken() {
        InventoryGrid g = grid();
        g.add(CLOTH, 3);
        assertFalse(Crafting.hasIngredients(g, bandage()));
        assertFalse(Crafting.takeIngredients(g, bandage())); // не хватает: сетка не меняется
        assertEquals(3, g.totalCount("cloth"));
        g.add(SCRAP, 1);
        assertEquals(1, Crafting.maxCrafts(g, bandage()));
        assertTrue(Crafting.takeIngredients(g, bandage()));
        assertEquals(1, g.totalCount("cloth"));
        assertEquals(0, g.totalCount("scrap"));
    }

    @Test
    public void takesAcrossSeveralStacks() {
        InventoryGrid g = grid();
        g.add(CLOTH, 8);
        g.add(CLOTH, 4); // вторая стопка
        g.add(SCRAP, 1);
        Recipe big = new Recipe("big", Arrays.asList(new Ingredient("cloth", 10)), new Ingredient("bandage", 1), 1.0, null);
        assertTrue(Crafting.takeIngredients(g, big));
        assertEquals(2, g.totalCount("cloth"));
    }

    @Test
    public void deliverReportsWhatDidNotFit() {
        InventoryGrid tiny = new InventoryGrid(1, 1, false);
        tiny.add(SCRAP, 1);
        assertEquals(2, Crafting.deliver(tiny, bandage(), ITEMS)); // места нет
        InventoryGrid g = grid();
        assertEquals(0, Crafting.deliver(g, bandage(), ITEMS));
        assertEquals(2, g.totalCount("bandage"));
    }

    @Test
    public void giveBackRestoresIngredients() {
        InventoryGrid g = grid();
        g.add(CLOTH, 2);
        g.add(SCRAP, 1);
        Crafting.takeIngredients(g, bandage());
        Crafting.giveBack(g, bandage(), ITEMS);
        assertEquals(2, g.totalCount("cloth"));
        assertEquals(1, g.totalCount("scrap"));
    }

    @Test
    public void jobFinishesAfterCraftTime() {
        CraftJob job = new CraftJob(bandage());
        assertFalse(job.advance(1.0));
        assertEquals(1.0 / 3.0, job.progress(), 1e-9);
        assertFalse(job.advance(1.9));
        assertTrue(job.advance(0.2));
        assertEquals(1.0, job.progress(), 1e-9);
        assertTrue(new CraftJob(new Recipe("instant", Arrays.asList(new Ingredient("scrap", 1)), new Ingredient("bandage", 1), 0.0, null)).advance(0.0));
    }

    @Test
    public void recipeValidatesItself() {
        try {
            new Recipe("Bad Id", Arrays.asList(new Ingredient("scrap", 1)), new Ingredient("bandage", 1), 1.0, null);
            throw new AssertionError("bad id accepted");
        } catch (IllegalArgumentException expected) {
        }
        try {
            new Recipe("dup", Arrays.asList(new Ingredient("scrap", 1), new Ingredient("scrap", 2)), new Ingredient("bandage", 1), 1.0, null);
            throw new AssertionError("duplicate accepted");
        } catch (IllegalArgumentException expected) {
        }
        try {
            new Recipe("empty", Collections.<Ingredient>emptyList(), new Ingredient("bandage", 1), 1.0, null);
            throw new AssertionError("empty accepted");
        } catch (IllegalArgumentException expected) {
        }
        try {
            new Ingredient("scrap", 0);
            throw new AssertionError("zero count accepted");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void starterRecipesAreKnownAndBlueprintsOpenTheRest() {
        Recipe starter = bandage();
        Recipe locked = new Recipe("medkit", Arrays.asList(new Ingredient("bandage", 2)), new Ingredient("medkit", 1), 8.0, "blueprint_medkit");
        RecipeCatalog catalog = new RecipeCatalog(Arrays.asList(starter, locked));
        RecipeBook book = new RecipeBook();
        assertTrue(book.knows(starter));
        assertFalse(book.knows(locked));
        assertEquals(1, book.known(catalog).size());
        assertEquals(locked, catalog.forBlueprint("blueprint_medkit"));
        assertNull(catalog.forBlueprint("nothing"));
        assertTrue(book.learn("medkit"));
        assertFalse(book.learn("medkit")); // повторное изучение
        assertTrue(book.knows(locked));
        assertEquals(2, book.known(catalog).size());
        assertNotNull(catalog.get("bandage"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void catalogRejectsDuplicates() {
        new RecipeCatalog(Arrays.asList(bandage(), bandage()));
    }
}
