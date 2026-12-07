package ru.despitechernobyl.mc.inventory;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.inventory.UseProfile;
import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Читает assets/despitechernobyl/items.json (размер, вес, слот предметов) в {@link ItemCatalog}.
 * Ошибки в записях не ломают игру: запись пропускается, в журнал пишется предупреждение.
 */
public final class ModItemCatalog {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static ItemCatalog catalog;

    private ModItemCatalog() {
    }

    public static synchronized ItemCatalog get() {
        if (catalog == null) {
            catalog = new ItemCatalog(load());
        }
        return catalog;
    }

    private static List<ItemSpec> load() {
        List<ItemSpec> result = new ArrayList<>();
        try (InputStream in = ModItemCatalog.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/items.json")) {
            if (in == null) {
                LOG.warn("items.json not found: all items use default 1x1");
                return result;
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray array = root.has("items") ? root.getAsJsonArray("items") : new JsonArray();
            Set<String> seen = new HashSet<>();
            for (JsonElement element : array) {
                try {
                    JsonObject o = element.getAsJsonObject();
                    String id = o.get("id").getAsString();
                    if (!seen.add(id)) {
                        LOG.warn("items.json: duplicate id {}", id);
                        continue;
                    }
                    SlotKind slot = o.has("slot") ? SlotKind.valueOf(o.get("slot").getAsString().toUpperCase()) : null;
                    ItemSpec spec = new ItemSpec(id,
                            o.has("width") ? o.get("width").getAsInt() : 1,
                            o.has("height") ? o.get("height").getAsInt() : 1,
                            o.has("maxStack") ? o.get("maxStack").getAsInt() : 1,
                            o.has("weight") ? o.get("weight").getAsDouble() : 0.0,
                            !o.has("rotatable") || o.get("rotatable").getAsBoolean(), slot)
                            .withBonuses(o.has("capacityBonus") ? o.get("capacityBonus").getAsDouble() : 0.0,
                                    o.has("staminaBonus") ? o.get("staminaBonus").getAsDouble() : 0.0);
                    if (o.has("radiationCure") || o.has("toxicCure") || o.has("psiCure") || o.has("thermalCure")
                            || o.has("bleedCure") || o.has("heal") || o.has("foodHunger")) {
                        spec = spec.withUse(new UseProfile(
                                o.has("radiationCure") ? o.get("radiationCure").getAsDouble() : 0.0,
                                o.has("heal") ? o.get("heal").getAsDouble() : 0.0,
                                o.has("foodHunger") ? o.get("foodHunger").getAsDouble() : 0.0,
                                o.has("foodSaturation") ? o.get("foodSaturation").getAsDouble() : 0.0,
                                o.has("useSeconds") ? o.get("useSeconds").getAsDouble() : 2.0,
                                o.has("toxicCure") ? o.get("toxicCure").getAsDouble() : 0.0,
                                o.has("psiCure") ? o.get("psiCure").getAsDouble() : 0.0,
                                o.has("thermalCure") ? o.get("thermalCure").getAsDouble() : 0.0,
                                o.has("bleedCure") ? o.get("bleedCure").getAsDouble() : 0.0));
                    }
                    if (o.has("protection")) {
                        for (java.util.Map.Entry<String, JsonElement> prot : o.getAsJsonObject("protection").entrySet()) {
                            spec = spec.withProtection(HazardType.valueOf(prot.getKey().toUpperCase()), prot.getValue().getAsDouble());
                        }
                    }
                    if (o.has("repairClass")) {
                        int uses = o.has("repairUses") ? o.get("repairUses").getAsInt() : 0;
                        spec = uses > 0
                                ? spec.withRepairKit(o.get("repairClass").getAsString(), uses, o.has("repairSeconds") ? o.get("repairSeconds").getAsDouble() : 4.0)
                                : spec.withRepairClass(o.get("repairClass").getAsString());
                    }
                    if (o.has("bulletResist")) {
                        spec = spec.withBulletResist(o.get("bulletResist").getAsDouble());
                    }
                    if (o.has("bleedProtection")) {
                        spec = spec.withBleedProtection(o.get("bleedProtection").getAsDouble());
                    }
                    if (o.has("durable")) {
                        spec = spec.withDurable(o.get("durable").getAsBoolean());
                    }
                    if (o.has("personal")) {
                        spec = spec.withPersonal(o.get("personal").getAsBoolean());
                    }
                    result.add(spec);
                } catch (RuntimeException e) {
                    LOG.warn("items.json: bad entry skipped: {} ({})", element, e.toString());
                }
            }
        } catch (Exception e) {
            LOG.error("items.json could not be read, defaults are used", e);
        }
        return result;
    }
}
