package ru.despitechernobyl.mc.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.artifact.ArtifactStat;

/**
 * Защита от поломки artifacts.json: файл читается целиком (ничего не пропущено как плохое), каждый артефакт есть в items.json как предмет
 * со слотом ARTIFACT и наоборот, контейнеры настоящие, аномалии в правилах появления существуют, у каждого артефакта есть свойства.
 */
public class ArtifactsJsonTest {

    /** Виды аномалий, в которых могут появляться артефакты (BUBBLE_EXIT это только метка выхода пузыря). */
    private static final Set<String> SPAWN_KINDS = new HashSet<>(Arrays.asList(
            "springboard", "vortex", "whirl", "pendulum", "electra", "plasma", "fry", "steam", "kissel", "fuzz", "psi_wall", "bubble"));

    private static JsonObject read(String name) throws Exception {
        try (InputStream in = ArtifactsJsonTest.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/" + name)) {
            assertNotNull(name + " not found", in);
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /** id предмета -> слот из items.json. */
    private static Map<String, String> itemSlots() throws Exception {
        Map<String, String> slots = new HashMap<>();
        for (JsonElement e : read("items.json").getAsJsonArray("items")) {
            JsonObject o = e.getAsJsonObject();
            slots.put(o.get("id").getAsString(), o.has("slot") ? o.get("slot").getAsString() : "");
        }
        return slots;
    }

    @Test
    public void everyEntryIsReadAndMatchesItems() throws Exception {
        JsonObject raw = read("artifacts.json");
        ArtifactCatalog catalog = ModArtifactCatalog.load();
        Map<String, String> slots = itemSlots();

        assertEquals("some artifacts were skipped as bad", raw.getAsJsonArray("artifacts").size(), catalog.all().size());
        assertTrue("there should be artifacts", catalog.all().size() >= 5);
        for (ArtifactSpec spec : catalog.all()) {
            assertEquals("artifact must be an item with slot ARTIFACT: " + spec.getId(), "ARTIFACT", slots.get(spec.getId()));
            assertFalse("artifact without properties: " + spec.getId(), spec.getEffects().isEmpty());
            assertFalse("artifact that never appears: " + spec.getId(), spec.getSpawn().isEmpty());
            for (ArtifactSpec.SpawnRule rule : spec.getSpawn()) {
                assertTrue("unknown anomaly " + rule.getAnomaly() + " in " + spec.getId(), SPAWN_KINDS.contains(rule.getAnomaly()));
                assertTrue("weight must be positive: " + spec.getId(), rule.getWeight() > 0.0);
            }
        }
        // обратная проверка: предмет со слотом ARTIFACT без записи в artifacts.json был бы бесполезной вещью
        for (Map.Entry<String, String> e : slots.entrySet()) {
            if ("ARTIFACT".equals(e.getValue())) {
                assertTrue("item with slot ARTIFACT is not in artifacts.json: " + e.getKey(), catalog.isArtifact(e.getKey()));
            }
        }
    }

    @Test
    public void containersAreRealItemsWithSlots() throws Exception {
        JsonObject raw = read("artifacts.json");
        ArtifactCatalog catalog = ModArtifactCatalog.load();
        Map<String, String> slots = itemSlots();
        assertEquals("some containers were skipped as bad", raw.getAsJsonObject("containers").entrySet().size(), countContainers(catalog, raw));
        for (Map.Entry<String, JsonElement> e : raw.getAsJsonObject("containers").entrySet()) {
            assertEquals("container must have slot ARTIFACT_CONTAINER: " + e.getKey(), "ARTIFACT_CONTAINER", slots.get(e.getKey()));
            int n = catalog.containerSlots(e.getKey());
            assertTrue("container slot count out of range: " + e.getKey(), n >= 1 && n <= ArtifactCatalog.MAX_CONTAINER_SLOTS);
        }
    }

    private static int countContainers(ArtifactCatalog catalog, JsonObject raw) {
        int n = 0;
        for (Map.Entry<String, JsonElement> e : raw.getAsJsonObject("containers").entrySet()) {
            if (catalog.containerSlots(e.getKey()) > 0) {
                n++;
            }
        }
        return n;
    }

    @Test
    public void everyPropertyNameIsKnown() throws Exception {
        for (JsonElement e : read("artifacts.json").getAsJsonArray("artifacts")) {
            JsonObject o = e.getAsJsonObject();
            for (Map.Entry<String, JsonElement> p : o.getAsJsonObject("effects").entrySet()) {
                assertNotNull("unknown property " + p.getKey() + " in " + o.get("id").getAsString(), ArtifactStat.byKey(p.getKey()));
            }
        }
    }

    @Test
    public void rarityFollowsProperties() {
        ArtifactCatalog catalog = ModArtifactCatalog.load();
        // без изъянов и с двумя плюсами: самый редкий; простой дикобраз (вывод радиации, но кровь) самый обычный
        assertEquals(Rarity.EPIC, catalog.get("despitechernobyl:zone_heart").getRarity());
        assertEquals(Rarity.COMMON, catalog.get("despitechernobyl:porcupine").getRarity());
        // и фактически выбранный для предмета путь даёт ту же редкость
        assertEquals(Rarity.EPIC, ModArtifactCatalog.rarityOf("zone_heart", Rarity.COMMON));
        assertEquals(Rarity.COMMON, ModArtifactCatalog.rarityOf("no_such_artifact", Rarity.COMMON));
    }

    @Test
    public void everyAnomalyInTheListHasSomethingToDrop() {
        ArtifactCatalog catalog = ModArtifactCatalog.load();
        Set<String> covered = new HashSet<>();
        for (ArtifactSpec spec : catalog.all()) {
            for (ArtifactSpec.SpawnRule rule : spec.getSpawn()) {
                covered.add(rule.getAnomaly());
            }
        }
        for (String kind : SPAWN_KINDS) {
            assertTrue("no artifact appears in anomaly " + kind, covered.contains(kind));
        }
    }
}
