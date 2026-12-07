package ru.despitechernobyl.mc.client.pda;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaGuideCatalog;
import ru.despitechernobyl.core.pda.PdaGuideEntry;

/**
 * Загружает статьи справочника ПДА из assets/despitechernobyl/pda/pda_guide.json.
 */
public final class PdaGuideLoader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final String PATH = "/assets/" + Reference.MOD_ID + "/pda/pda_guide.json";
    private static PdaGuideCatalog cached;

    private PdaGuideLoader() {
    }

    public static PdaGuideCatalog get() {
        if (cached == null) {
            cached = load();
        }
        return cached;
    }

    public static void reload() {
        cached = load();
    }

    private static PdaGuideCatalog load() {
        try (InputStream in = PdaGuideLoader.class.getResourceAsStream(PATH)) {
            if (in == null) {
                LOG.warn("PDA guide {} not found, using built-in stub", PATH);
                return fallback();
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            List<PdaGuideEntry> list = new ArrayList<>();
            if (root.has("entries")) {
                for (JsonElement el : root.getAsJsonArray("entries")) {
                    JsonObject o = el.getAsJsonObject();
                    List<PdaGuideEntry.Section> sections = new ArrayList<>();
                    if (o.has("sections")) {
                        for (JsonElement sel : o.getAsJsonArray("sections")) {
                            JsonObject so = sel.getAsJsonObject();
                            List<String> bullets = new ArrayList<>();
                            if (so.has("bullets")) {
                                JsonArray ba = so.getAsJsonArray("bullets");
                                for (JsonElement b : ba) {
                                    bullets.add(b.getAsString());
                                }
                            }
                            sections.add(new PdaGuideEntry.Section(
                                    str(so, "heading"), bullets, str(so, "body")));
                        }
                    }
                    list.add(new PdaGuideEntry(
                            str(o, "id"),
                            str(o, "code"),
                            PdaGuideEntry.Category.fromKey(str(o, "category")),
                            str(o, "title"),
                            str(o, "readTime"),
                            str(o, "intro"),
                            str(o, "illustration"),
                            sections,
                            str(o, "tipTitle"),
                            str(o, "tipText")));
                }
            }
            return list.isEmpty() ? fallback() : new PdaGuideCatalog(list);
        } catch (Exception e) {
            LOG.error("Could not load PDA guide JSON", e);
            return fallback();
        }
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private static PdaGuideCatalog fallback() {
        PdaGuideEntry stub = new PdaGuideEntry(
                "controls_stub", "ГАЙД #01", PdaGuideEntry.Category.SURVIVAL,
                "Основы управления в Зоне", "1 мин",
                "Временная статья-заглушка справочника ПДА.", "",
                Collections.singletonList(new PdaGuideEntry.Section(
                        "1. БАЗОВОЕ УПРАВЛЕНИЕ",
                        Arrays.asList("W, A, S, D — перемещение.", "P — достать/убрать ПДА.", "ПКМ — приблизить ПДА."),
                        "")),
                "СОВЕТ", "Статьи редактируются в assets/despitechernobyl/pda/pda_guide.json.");
        return new PdaGuideCatalog(Collections.singletonList(stub));
    }
}
