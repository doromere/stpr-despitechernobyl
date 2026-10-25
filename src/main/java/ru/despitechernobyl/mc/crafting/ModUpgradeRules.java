package ru.despitechernobyl.mc.crafting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.crafting.Ingredient;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.upgrade.UpgradeRules;

/**
 * Читает assets/despitechernobyl/upgrades.json в {@link UpgradeRules} и ставит их на игру. Ошибка в записи класса или модификации
 * не ломает игру: запись пропускается, в журнал идёт предупреждение. Один набор правил на клиент и сервер (из одного файла).
 */
public final class ModUpgradeRules {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private ModUpgradeRules() {
    }

    /** Читает файл и делает правила действующими (вызывается при загрузке мода, на клиенте и на сервере). */
    public static void load() {
        UpgradeRules.install(parse(ModUpgradeRules.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/upgrades.json")));
    }

    /** Разбирает файл (поток закрывается). Для проверок можно звать с любым потоком. */
    public static UpgradeRules parse(InputStream in) {
        if (in == null) {
            LOG.warn("upgrades.json not found: no armor upgrades");
            return UpgradeRules.EMPTY;
        }
        try (InputStream stream = in) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            List<UpgradeRules.ClassDef> classes = new ArrayList<>();
            if (root.has("classes")) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("classes").entrySet()) {
                    try {
                        JsonObject o = e.getValue().getAsJsonObject();
                        List<Ingredient> materials = new ArrayList<>();
                        for (JsonElement m : o.getAsJsonArray("materials")) {
                            JsonObject mo = m.getAsJsonObject();
                            materials.add(new Ingredient(mo.get("item").getAsString(), mo.has("count") ? mo.get("count").getAsInt() : 1));
                        }
                        classes.add(new UpgradeRules.ClassDef(e.getKey(), o.get("kit").getAsString(), o.has("slots") ? o.get("slots").getAsInt() : 0, materials));
                    } catch (RuntimeException ex) {
                        LOG.warn("upgrades.json: bad class {} skipped ({})", e.getKey(), ex.toString());
                    }
                }
            }
            List<UpgradeRules.ModDef> mods = new ArrayList<>();
            if (root.has("mods")) {
                for (JsonElement element : root.getAsJsonArray("mods")) {
                    try {
                        JsonObject o = element.getAsJsonObject();
                        Map<HazardType, Double> protect = new EnumMap<>(HazardType.class);
                        if (o.has("protect")) {
                            for (Map.Entry<String, JsonElement> p : o.getAsJsonObject("protect").entrySet()) {
                                protect.put(HazardType.valueOf(p.getKey()), p.getValue().getAsDouble());
                            }
                        }
                        List<String> allowed = new ArrayList<>();
                        if (o.has("classes")) {
                            for (JsonElement c : o.getAsJsonArray("classes")) {
                                allowed.add(c.getAsString());
                            }
                        }
                        mods.add(new UpgradeRules.ModDef(o.get("id").getAsString(), o.get("item").getAsString(),
                                o.has("group") ? o.get("group").getAsString() : null,
                                o.has("bullet") ? o.get("bullet").getAsDouble() : 0.0, protect,
                                o.has("weightPercent") ? o.get("weightPercent").getAsDouble() : 0.0,
                                o.has("regen") ? o.get("regen").getAsDouble() : 0.0, allowed));
                    } catch (RuntimeException ex) {
                        LOG.warn("upgrades.json: bad mod skipped: {} ({})", element, ex.toString());
                    }
                }
            }
            return new UpgradeRules(root.has("maxGrade") ? root.get("maxGrade").getAsInt() : 10,
                    doubles(root, "bulletBonus", 1.0), doubles(root, "failChance", 0.01), ints(root, "materialMultiplier"),
                    root.has("gradeSeconds") ? root.get("gradeSeconds").getAsDouble() : 6.0,
                    root.has("modSeconds") ? root.get("modSeconds").getAsDouble() : 5.0, classes, mods);
        } catch (Exception e) {
            LOG.error("upgrades.json could not be read, no armor upgrades", e);
            return UpgradeRules.EMPTY;
        }
    }

    private static double[] doubles(JsonObject root, String key, double scale) {
        if (!root.has(key)) {
            return new double[0];
        }
        JsonArray a = root.getAsJsonArray(key);
        double[] r = new double[a.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = a.get(i).getAsDouble() * scale;
        }
        return r;
    }

    private static int[] ints(JsonObject root, String key) {
        if (!root.has(key)) {
            return new int[0];
        }
        JsonArray a = root.getAsJsonArray(key);
        int[] r = new int[a.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = a.get(i).getAsInt();
        }
        return r;
    }
}
