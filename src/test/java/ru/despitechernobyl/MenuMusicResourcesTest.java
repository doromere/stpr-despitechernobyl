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
import org.junit.Test;

/**
 * Музыка главного меню: мод подменяет ванильное событие music.menu (файл assets/minecraft/sounds.json) своим треком автора.
 * Тест ловит поломки, после которых в меню снова заиграла бы музыка Minecraft или не заиграла никакая: нет «replace», чужая
 * категория (пропала бы регулировка громкости музыки), ссылка на несуществующий файл или файл не OGG.
 */
public class MenuMusicResourcesTest {

    @Test
    public void menuMusicReplacesVanillaAndFileExists() throws Exception {
        try (InputStream in = MenuMusicResourcesTest.class.getResourceAsStream("/assets/minecraft/sounds.json")) {
            assertNotNull("assets/minecraft/sounds.json not found", in);
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue("no music.menu event", root.has("music.menu"));
            JsonObject menu = root.getAsJsonObject("music.menu");
            assertTrue("music.menu must replace the vanilla tracks", menu.has("replace") && menu.get("replace").getAsBoolean());
            assertEquals("music", menu.get("category").getAsString());
            assertTrue("no tracks", menu.getAsJsonArray("sounds").size() > 0);
            for (JsonElement e : menu.getAsJsonArray("sounds")) {
                String name = e.isJsonObject() ? e.getAsJsonObject().get("name").getAsString() : e.getAsString();
                assertTrue("track must be ours: " + name, name.startsWith(Reference.MOD_ID + ":"));
                String path = "/assets/" + Reference.MOD_ID + "/sounds/" + name.substring(Reference.MOD_ID.length() + 1) + ".ogg";
                try (InputStream ogg = MenuMusicResourcesTest.class.getResourceAsStream(path)) {
                    assertNotNull("missing track file: " + path, ogg);
                    byte[] head = new byte[4];
                    assertEquals(4, ogg.read(head));
                    assertEquals("not an OGG file: " + path, "OggS", new String(head, StandardCharsets.US_ASCII));
                }
            }
        }
    }
}
