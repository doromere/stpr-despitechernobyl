package ru.despitechernobyl.mc.weapon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.weapon.Attachment;
import ru.despitechernobyl.core.weapon.WeaponLayout;
import ru.despitechernobyl.core.weapon.WeaponSpec;

/**
 * Читает assets/despitechernobyl/weapons.json (темп стрельбы, перезарядка, обвесы).
 * Ошибка в записи не ломает игру: запись пропускается, в журнал пишется предупреждение.
 */
public final class WeaponCatalog {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final String PATH = "/assets/" + Reference.MOD_ID + "/weapons.json";
    private static Map<String, WeaponSpec> weapons;

    private WeaponCatalog() {
    }

    public static synchronized Map<String, WeaponSpec> all() {
        if (weapons == null) {
            weapons = Collections.unmodifiableMap(load());
        }
        return weapons;
    }

    public static WeaponSpec byId(String id) {
        return all().get(id);
    }

    /** Оружие, которое надевается этим предметом (имя из items.json), или null. */
    public static WeaponSpec byItem(String itemId) {
        for (WeaponSpec spec : all().values()) {
            if (spec.itemId.equals(itemId)) {
                return spec;
            }
        }
        return null;
    }

    private static Map<String, WeaponSpec> load() {
        Map<String, WeaponSpec> result = new LinkedHashMap<>();
        try (InputStream in = WeaponCatalog.class.getResourceAsStream(PATH)) {
            if (in == null) {
                LOG.warn("weapons.json not found: no weapons");
                return result;
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject all = root.getAsJsonObject("weapons");
            for (Map.Entry<String, JsonElement> entry : all.entrySet()) {
                try {
                    result.put(entry.getKey(), parse(entry.getKey(), entry.getValue().getAsJsonObject()));
                } catch (RuntimeException e) {
                    LOG.warn("weapons.json: skipping {}: {}", entry.getKey(), e.toString());
                }
            }
        } catch (Exception e) {
            LOG.error("Could not read weapons.json", e);
        }
        return result;
    }

    private static WeaponSpec parse(String id, JsonObject o) {
        List<Attachment> attachments = new ArrayList<>();
        if (o.has("attachments")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("attachments").entrySet()) {
                JsonObject a = e.getValue().getAsJsonObject();
                attachments.add(new Attachment(e.getKey(), a.get("slot").getAsString(), strings(a, "groups"),
                        strings(a, "toggleGroups"), a.has("capacity") ? a.get("capacity").getAsInt() : 0,
                        a.has("default") && a.get("default").getAsBoolean()));
            }
        }
        WeaponLayout layout = new WeaponLayout(strings(o, "alwaysGroups"), attachments);
        if (o.has("slots")) {
            Set<Map.Entry<String, JsonElement>> slots = o.getAsJsonObject("slots").entrySet();
            for (Map.Entry<String, JsonElement> s : slots) {
                JsonObject v = s.getValue().getAsJsonObject();
                layout.withSlotDefault(s.getKey(), v.get("group").getAsString(), v.get("capacity").getAsInt());
            }
        }
        return new WeaponSpec(id, o.has("itemId") ? o.get("itemId").getAsString() : id, o.get("rpm").getAsDouble(),
                !o.has("auto") || o.get("auto").getAsBoolean(), o.has("reloadSeconds") ? o.get("reloadSeconds").getAsDouble() : 0.0,
                layout);
    }

    private static List<String> strings(JsonObject o, String key) {
        List<String> r = new ArrayList<>();
        if (o.has(key)) {
            JsonArray a = o.getAsJsonArray(key);
            for (JsonElement e : a) {
                r.add(e.getAsString());
            }
        }
        return r;
    }
}
