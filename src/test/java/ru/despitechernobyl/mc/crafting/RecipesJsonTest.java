package ru.despitechernobyl.mc.crafting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.crafting.Ingredient;
import ru.despitechernobyl.core.crafting.Recipe;

/** Защита от поломки recipes.json: все записи читаются, предметы существуют в items.json или в ModItems, чертежи и рецепты согласованы. */
public class RecipesJsonTest {

    private static Set<String> knownItems() throws Exception {
        Set<String> ids = new HashSet<>();
        try (InputStream in = RecipesJsonTest.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/items.json")) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : root.getAsJsonArray("items")) {
                ids.add(e.getAsJsonObject().get("id").getAsString());
            }
        }
        return ids;
    }

    private static int entriesInFile() throws Exception {
        try (InputStream in = RecipesJsonTest.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/recipes.json")) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return root.getAsJsonArray("recipes").size();
        }
    }

    @Test
    public void everyEntryIsReadAndUsesKnownItems() throws Exception {
        List<Recipe> recipes = ModRecipeCatalog.parse(RecipesJsonTest.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/recipes.json"));
        assertEquals("some recipes were skipped as bad", entriesInFile(), recipes.size());
        Set<String> items = knownItems();
        Set<String> ids = new HashSet<>();
        for (Recipe r : recipes) {
            assertTrue("duplicate recipe id " + r.getId(), ids.add(r.getId()));
            assertTrue("unknown result item in " + r.getId() + ": " + r.getResult().getItemId(), items.contains(r.getResult().getItemId()));
            for (Ingredient in : r.getIngredients()) {
                assertTrue("unknown ingredient in " + r.getId() + ": " + in.getItemId(), items.contains(in.getItemId()));
            }
            if (r.getBlueprint() != null) {
                assertTrue("unknown blueprint item in " + r.getId() + ": " + r.getBlueprint(), items.contains(r.getBlueprint()));
            }
        }
        assertNotNull(ModRecipeCatalog.get().get("bandage"));
        assertTrue(ModRecipeCatalog.get().get("bandage").isSimple());
    }

    @Test
    public void thereIsAStarterSet() {
        int starters = 0;
        for (Recipe r : ModRecipeCatalog.get().all()) {
            if (r.isStarter()) {
                starters++;
            }
        }
        assertTrue("need at least one starter recipe", starters >= 1);
    }
}
