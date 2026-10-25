package ru.despitechernobyl.mc.crafting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.crafting.Ingredient;
import ru.despitechernobyl.core.upgrade.UpgradeRules;

/** Защита от поломки upgrades.json: файл читается, все предметы существуют, у модификаций уникальные имена, таблицы не короче максимальной ступени. */
public class UpgradesJsonTest {

    private static Set<String> knownItems() throws Exception {
        Set<String> ids = new HashSet<>();
        try (InputStream in = UpgradesJsonTest.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/items.json")) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : root.getAsJsonArray("items")) {
                ids.add(e.getAsJsonObject().get("id").getAsString());
            }
        }
        return ids;
    }

    private static JsonObject rawFile() throws Exception {
        try (InputStream in = UpgradesJsonTest.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/upgrades.json")) {
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static UpgradeRules parsed() {
        return ModUpgradeRules.parse(UpgradesJsonTest.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/upgrades.json"));
    }

    @Test
    public void everyClassAndModIsReadAndUsesKnownItems() throws Exception {
        JsonObject raw = rawFile();
        UpgradeRules rules = parsed();
        Set<String> items = knownItems();
        assertEquals("some mods were skipped as bad", raw.getAsJsonArray("mods").size(), rules.allMods().size());
        assertEquals("some classes were skipped as bad", raw.getAsJsonObject("classes").entrySet().size(), countClasses(rules, raw));
        Set<String> carriers = new HashSet<>();
        for (UpgradeRules.ModDef mod : rules.allMods()) {
            assertTrue("unknown mod item " + mod.getItemId(), items.contains(mod.getItemId()));
            assertTrue("two mods use the same item " + mod.getItemId(), carriers.add(mod.getItemId()));
        }
        for (java.util.Map.Entry<String, JsonElement> e : raw.getAsJsonObject("classes").entrySet()) {
            UpgradeRules.ClassDef def = rules.classDef(e.getKey());
            assertNotNull("class not read: " + e.getKey(), def);
            assertTrue("unknown kit " + def.getKitItem(), items.contains(def.getKitItem()));
            for (Ingredient m : def.getMaterials()) {
                assertTrue("unknown material " + m.getItemId(), items.contains(m.getItemId()));
            }
            assertTrue("a grade step needs at most 4 rows (kit and materials)", def.getMaterials().size() + 1 <= 4);
        }
    }

    private static int countClasses(UpgradeRules rules, JsonObject raw) {
        int n = 0;
        for (java.util.Map.Entry<String, JsonElement> e : raw.getAsJsonObject("classes").entrySet()) {
            if (rules.classDef(e.getKey()) != null) {
                n++;
            }
        }
        return n;
    }

    @Test
    public void tablesCoverEveryGrade() throws Exception {
        UpgradeRules rules = parsed();
        assertEquals(10, rules.getMaxGrade());
        assertEquals(0.0, rules.bulletBonus(0), 0.0);
        assertTrue("bonus must grow with grade", rules.bulletBonus(10) > rules.bulletBonus(5) && rules.bulletBonus(5) > rules.bulletBonus(1));
        assertTrue("first grade is barely noticeable", rules.bulletBonus(1) < 1.0);
        assertTrue(rules.failChance(10) > rules.failChance(1));
        assertTrue(rules.failChance(10) <= 1.0);
        for (int g = 1; g <= rules.getMaxGrade(); g++) {
            assertTrue("grade " + g + " must have a bonus step", rules.bulletBonus(g) >= rules.bulletBonus(g - 1));
        }
        assertEquals(10, ((com.google.gson.JsonArray) rawFile().get("bulletBonus")).size());
        assertEquals(10, ((com.google.gson.JsonArray) rawFile().get("failChance")).size());
        assertEquals(10, ((com.google.gson.JsonArray) rawFile().get("materialMultiplier")).size());
    }
}
