package ru.despitechernobyl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.Test;

/** Проверяет, что sounds.json и файлы звуков согласованы: нет ссылок на несуществующие файлы, файлы настоящие OGG. */
public class SoundsResourcesTest {

    private static final String BASE = "/assets/" + Reference.MOD_ID + "/";

    @Test
    public void everySoundInJsonExistsAndIsOgg() throws Exception {
        try (InputStream in = SoundsResourcesTest.class.getResourceAsStream(BASE + "sounds.json")) {
            assertNotNull("sounds.json not found", in);
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue("no sound events", root.size() > 0);
            for (Map.Entry<String, JsonElement> event : root.entrySet()) {
                assertTrue(event.getKey() + " has no sounds", event.getValue().getAsJsonObject().getAsJsonArray("sounds").size() > 0);
                for (JsonElement sound : event.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                    String id = sound.getAsString();
                    assertTrue("bad id " + id, id.startsWith(Reference.MOD_ID + ":"));
                    String path = BASE + "sounds/" + id.substring(Reference.MOD_ID.length() + 1) + ".ogg";
                    try (InputStream ogg = SoundsResourcesTest.class.getResourceAsStream(path)) {
                        assertNotNull("missing file for " + id + ": " + path, ogg);
                        byte[] head = new byte[4];
                        assertEquals(4, ogg.read(head));
                        assertEquals("not an OGG file: " + path, "OggS", new String(head, StandardCharsets.US_ASCII));
                    }
                }
            }
        }
    }

    @Test
    public void everyEventCodeUsesIsDeclaredInJson() throws Exception {
        // rad_zone_enter намеренно не проверяем: пока без звука (ждём файл автора), игра для него просто молчит
        String[] events = {"radiation_level_1", "radiation_level_2", "radiation_level_3_death", "radiation_pulse", "rad_level_up", "ui_open", "ui_close", "item_pickup", "item_move", "item_equip", "item_unequip", "item_drop"};
        try (InputStream in = SoundsResourcesTest.class.getResourceAsStream(BASE + "sounds.json")) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String e : events) {
                assertTrue("sounds.json has no event " + e, root.has(e));
            }
        }
    }
}
