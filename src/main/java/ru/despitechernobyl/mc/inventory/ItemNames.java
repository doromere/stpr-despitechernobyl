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
 * Названия и описания предметов, записанные прямо в items.json (поля {@code nameRu}, {@code nameEn}, {@code descRu}, {@code descEn}).
 * Благодаря им для нового предмета не нужно править файлы lang. Если у предмета нет своего названия, берётся обычная строка из lang;
 * без описания подсказка просто не показывает описание.
 * Класс не зависит от Minecraft (только чтение json), поэтому его можно проверять обычным тестом.
 */
public final class ItemNames {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static Map<String, String[]> names;
    private static Map<String, String[]> descriptions;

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

    private static synchronized Map<String, String[]> allDescriptions() {
        if (descriptions == null) {
            descriptions = new HashMap<>();
            try (InputStream in = ItemNames.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/items.json")) {
                if (in != null) {
                    descriptions = parse(new InputStreamReader(in, StandardCharsets.UTF_8), "descRu", "descEn");
                }
            } catch (Exception e) {
                LOG.error("items.json could not be read for descriptions", e);
            }
        }
        return descriptions;
    }

    /** Читает названия из текста items.json. Ошибки в записях пропускаются. */
    public static Map<String, String[]> parse(java.io.Reader reader) {
        return parse(reader, "nameRu", "nameEn");
    }

    /** Читает пары {русский, английский} из двух полей items.json (названия или описания). */
    public static Map<String, String[]> parse(java.io.Reader reader, String ruField, String enField) {
        Map<String, String[]> result = new HashMap<>();
        JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
        JsonArray array = root.has("items") ? root.getAsJsonArray("items") : new JsonArray();
        for (JsonElement element : array) {
            try {
                JsonObject o = element.getAsJsonObject();
                String ru = o.has(ruField) ? o.get(ruField).getAsString() : "";
                String en = o.has(enField) ? o.get(enField).getAsString() : "";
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

    /** Описание предмета для языка (как {@link #lookup}) или null, если в items.json его нет. */
    public static String description(String id, String language) {
        return pick(allDescriptions().get(id), language);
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
