package ru.despitechernobyl.core.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static ru.despitechernobyl.core.artifact.ArtifactTestSupport.artifact;
import static ru.despitechernobyl.core.artifact.ArtifactTestSupport.rules;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class ArtifactCatalogTest {

    private static ArtifactCatalog sample() {
        Map<String, Integer> containers = new HashMap<>();
        containers.put("mod:small_container", 3);
        containers.put("mod:big_container", 6);
        return new ArtifactCatalog(Arrays.asList(
                artifact("mod:a", rules("fuzz", 3, "fry", 1), ArtifactStat.CAPACITY, 4),
                artifact("mod:b", rules("fuzz", 1), ArtifactStat.STAMINA, 10),
                artifact("mod:c", rules("steam", 2), ArtifactStat.SPEED, 3)), containers);
    }

    @Test
    public void findsArtifactsAndContainerSlots() {
        ArtifactCatalog c = sample();
        assertTrue(c.isArtifact("mod:a"));
        assertFalse(c.isArtifact("mod:zzz"));
        assertNull(c.get("mod:zzz"));
        assertEquals(3, c.containerSlots("mod:small_container"));
        assertEquals(6, c.containerSlots("mod:big_container"));
        assertEquals(0, c.containerSlots("mod:backpack"));
    }

    @Test
    public void pickFollowsWeights() {
        ArtifactCatalog c = sample();
        // для «fuzz» два кандидата с весами 3 и 1: «a» на 0..0.75, «b» на 0.75..1
        assertEquals("mod:a", c.pickFor("fuzz", 0.0).getId());
        assertEquals("mod:a", c.pickFor("fuzz", 0.74).getId());
        assertEquals("mod:b", c.pickFor("fuzz", 0.76).getId());
        assertEquals("mod:b", c.pickFor("fuzz", 1.0).getId());
        assertEquals("mod:c", c.pickFor("steam", 0.5).getId());
        assertNull(c.pickFor("vortex", 0.5));
    }

    @Test
    public void pickResultsDoNotDependOnInsertionOrder() {
        ArtifactSpec a = artifact("mod:a", rules("fuzz", 1), ArtifactStat.CAPACITY, 4);
        ArtifactSpec b = artifact("mod:b", rules("fuzz", 1), ArtifactStat.STAMINA, 10);
        ArtifactCatalog one = new ArtifactCatalog(Arrays.asList(a, b), Collections.<String, Integer>emptyMap());
        ArtifactCatalog two = new ArtifactCatalog(Arrays.asList(b, a), Collections.<String, Integer>emptyMap());
        for (double r = 0.0; r < 1.0; r += 0.07) {
            assertEquals(one.pickFor("fuzz", r).getId(), two.pickFor("fuzz", r).getId());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void duplicateIdsAreRejected() {
        new ArtifactCatalog(Arrays.asList(artifact("mod:a", ArtifactStat.CAPACITY, 1), artifact("mod:a", ArtifactStat.STAMINA, 1)),
                Collections.<String, Integer>emptyMap());
    }

    @Test(expected = IllegalArgumentException.class)
    public void tooManyContainerSlotsAreRejected() {
        Map<String, Integer> containers = new HashMap<>();
        containers.put("mod:huge", ArtifactCatalog.MAX_CONTAINER_SLOTS + 1);
        new ArtifactCatalog(Collections.<ArtifactSpec>emptyList(), containers);
    }

    @Test(expected = IllegalArgumentException.class)
    public void badValuesAreRejected() {
        artifact("mod:nan", ArtifactStat.CAPACITY, Double.NaN);
    }

    @Test
    public void zeroEffectsAreNotStored() {
        ArtifactSpec spec = artifact("mod:z", ArtifactStat.CAPACITY, 0, ArtifactStat.STAMINA, 5);
        assertEquals(1, spec.getEffects().size());
        assertEquals(0.0, spec.get(ArtifactStat.CAPACITY), 1e-12);
    }
}
