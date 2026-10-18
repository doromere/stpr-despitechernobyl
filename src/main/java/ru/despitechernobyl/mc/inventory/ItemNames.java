package ru.despitechernobyl.mc.inventory;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;

/**
 * Названия предметов, записанные прямо в items.json (поля {@code nameRu} и {@code nameEn}). Благодаря им для нового предмета
 * не нужно править файлы lang. Если у предмета нет своего названия, берётся обычная строка из lang.
 * Класс не зависит от Minecraft (только чтение json), поэтому его можно проверять обычным тестом.
 */
public final class ItemNames {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static Map<String, String[]> names;

    private ItemNames() {
    }

    /** Названия для русского и остальных языков: {ru, en}; пустой элемент значит «нет». */
    private static synchronized Map<String, String[]> all() {
        if (names == null) {
            names = new HashMap<>();
            try (InputStream in = ItemNames.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/items.json")) {
                if (in != null) {
                    names = parse(new InputStreamReader(in, StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                LOG.error("items.json could not be read for names", e);
            }
        }
        return names;
    }

    /** Читает названия из текста items.json. Ошибки в записях пропускаются. */
    public static Map<String, String[]> parse(java.io.Reader reader) {
        Map<String, String[]> result = new HashMap<>();
        JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
        JsonArray array = root.has("items") ? root.getAsJsonArray("items") : new JsonArray();
        for (JsonElement element : array) {
            try {
                JsonObject o = element.getAsJsonObject();
                String ru = o.has("nameRu") ? o.get("nameRu").getAsString() : "";
                String en = o.has("nameEn") ? o.get("nameEn").getAsString() : "";
                if (!ru.isEmpty() || !en.isEmpty()) {
                    result.put(o.get("id").getAsString(), new String[] {ru, en});
                }
            } catch (RuntimeException e) {
                LOG.warn("items.json: bad name entry skipped: {}", element);
            }
        }
        return result;
    }

    /**
     * Название предмета для языка {@code language} (например, "ru_ru" или "en_us") или null, если в items.json названия нет.
     * Русский язык получает русское название, остальные английское; если нужного нет, берётся другое.
     */
    public static String lookup(String id, String language) {
        return pick(all().get(id), language);
    }

    static String pick(String[] entry, String language) {
        if (entry == null) {
            return null;
        }
        boolean russian = language != null && language.toLowerCase(java.util.Locale.ROOT).startsWith("ru");
        String first = russian ? entry[0] : entry[1];
        String second = russian ? entry[1] : entry[0];
        return !first.isEmpty() ? first : (!second.isEmpty() ? second : null);
    }
}
