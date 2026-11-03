package ru.despitechernobyl.mc.artifact;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.artifact.ArtifactStat;

/**
 * Читает assets/despitechernobyl/artifacts.json: какие предметы артефакты (свойства с плюсом и минусом, где появляются) и сколько ячеек у
 * контейнеров артефактов. Ошибки в записях не ломают игру: запись пропускается, в журнал пишется предупреждение.
 * Читается при запуске ({@link #install}), дальше справочник лежит в {@link ArtifactCatalog#current()}.
 */
public final class ModArtifactCatalog {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private ModArtifactCatalog() {
    }

    public static void install() {
        ArtifactCatalog.setCurrent(load());
    }

    /**
     * Редкость артефакта {@code name} (короткое имя предмета, например porcupine), посчитанная по его свойствам из artifacts.json. Нужна,
     * когда предметы создаются раньше, чем мод успел прочитать справочник: тогда справочник читается здесь. Если записи в artifacts.json нет,
     * возвращается {@code fallback}.
     */
    public static Rarity rarityOf(String name, Rarity fallback) {
        String id = Reference.MOD_ID + ":" + name;
        if (ArtifactCatalog.current().get(id) == null) {
            install();
        }
        ArtifactSpec spec = ArtifactCatalog.current().get(id);
        return spec == null ? fallback : spec.getRarity();
    }

    static ArtifactCatalog load() {
        List<ArtifactSpec> artifacts = new ArrayList<>();
        Map<String, Integer> containers = new HashMap<>();
        try (InputStream in = ModArtifactCatalog.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/artifacts.json")) {
            if (in == null) {
                LOG.warn("artifacts.json not found: there are no artifacts");
                return new ArtifactCatalog(artifacts, containers);
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.has("containers")) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("containers").entrySet()) {
                    try {
                        int n = e.getValue().getAsInt();
                        if (n >= 1 && n <= ArtifactCatalog.MAX_CONTAINER_SLOTS) {
                            containers.put(e.getKey(), n);
                        } else {
                            LOG.warn("artifacts.json: container {} has bad slot count {}", e.getKey(), n);
                        }
                    } catch (RuntimeException ex) {
                        LOG.warn("artifacts.json: bad container entry {}: {}", e.getKey(), ex.toString());
                    }
                }
            }
            JsonArray array = root.has("artifacts") ? root.getAsJsonArray("artifacts") : new JsonArray();
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (JsonElement element : array) {
                try {
                    JsonObject o = element.getAsJsonObject();
                    String id = o.get("id").getAsString();
                    if (!seen.add(id)) {
                        LOG.warn("artifacts.json: duplicate id {}", id);
                        continue;
                    }
                    Map<ArtifactStat, Double> effects = new EnumMap<>(ArtifactStat.class);
                    if (o.has("effects")) {
                        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("effects").entrySet()) {
                            ArtifactStat stat = ArtifactStat.byKey(e.getKey());
                            if (stat == null) {
                                LOG.warn("artifacts.json: {} has unknown property {}", id, e.getKey());
                                continue;
                            }
                            effects.put(stat, e.getValue().getAsDouble());
                        }
                    }
                    List<ArtifactSpec.SpawnRule> spawn = new ArrayList<>();
                    if (o.has("spawn")) {
                        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("spawn").entrySet()) {
                            spawn.add(new ArtifactSpec.SpawnRule(e.getKey().toLowerCase(), e.getValue().getAsDouble()));
                        }
                    }
                    artifacts.add(new ArtifactSpec(id, effects, spawn));
                } catch (RuntimeException ex) {
                    LOG.warn("artifacts.json: bad entry skipped: {} ({})", element, ex.toString());
                }
            }
        } catch (Exception e) {
            LOG.error("artifacts.json could not be read: there are no artifacts", e);
            return new ArtifactCatalog(new ArrayList<ArtifactSpec>(), new HashMap<String, Integer>());
        }
        return new ArtifactCatalog(artifacts, containers);
    }
}
