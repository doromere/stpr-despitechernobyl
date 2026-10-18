package ru.despitechernobyl;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

/** Защита от поломки items.json (например, остатков конфликта git «<<<<<<<» или опечатки в id). */
public class ItemsJsonTest {

    private static final String PATH = "/assets/" + Reference.MOD_ID + "/items.json";

    @Test
    public void fileIsValidJsonWithoutConflictMarkers() throws Exception {
        try (InputStream in = ItemsJsonTest.class.getResourceAsStream(PATH)) {
            assertTrue("items.json not found", in != null);
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray items = root.getAsJsonArray("items");
            Set<String> seen = new HashSet<>();
            for (JsonElement e : items) {
                String id = e.getAsJsonObject().get("id").getAsString();
                assertTrue("bad id: " + id, id.matches(Reference.MOD_ID + ":[a-z][a-z0-9_]*"));
                assertTrue("duplicate id: " + id, seen.add(id));
                assertFalse(id.contains("\n"));
            }
        }
    }
}
