package ru.despitechernobyl.mc.npc;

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
import ru.despitechernobyl.core.npc.TraderCatalog;
import ru.despitechernobyl.core.npc.TraderProfile;

/**
 * Загружает базовые профили торговцев и медиков из {@code assets/despitechernobyl/traders.json}.
 */
public final class ModTraderCatalog {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private ModTraderCatalog() {
    }

    public static void install() {
        TraderCatalog.setCurrent(load());
    }

    static TraderCatalog load() {
        List<TraderProfile> list = new ArrayList<>();
        try (InputStream in = ModTraderCatalog.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/traders.json")) {
            if (in == null) {
                LOG.warn("traders.json not found: trader profiles are empty");
                return new TraderCatalog(list);
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray arr = root.has("traders") ? root.getAsJsonArray("traders") : new JsonArray();
            Set<String> seen = new HashSet<>();
            for (JsonElement el : arr) {
                try {
                    TraderProfile profile = TraderSerializer.fromJson(el.getAsJsonObject());
                    if (!seen.add(profile.getId())) {
                        LOG.warn("traders.json: duplicate trader id {}", profile.getId());
                        continue;
                    }
                    list.add(profile);
                } catch (RuntimeException ex) {
                    LOG.warn("traders.json: skipped invalid entry: {}", ex.toString());
                }
            }
        } catch (Exception ex) {
            LOG.error("Failed to read traders.json", ex);
        }
        return new TraderCatalog(list);
    }
}
