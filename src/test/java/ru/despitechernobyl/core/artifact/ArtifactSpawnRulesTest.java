package ru.despitechernobyl.core.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static ru.despitechernobyl.core.artifact.ArtifactTestSupport.artifact;
import static ru.despitechernobyl.core.artifact.ArtifactTestSupport.rules;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.Test;
import ru.despitechernobyl.core.artifact.ArtifactSpawnRules.Pick;

public class ArtifactSpawnRulesTest {

    private static ArtifactCatalog sample() {
        return new ArtifactCatalog(Arrays.asList(
                artifact("mod:fuzzy", rules("fuzz", 1), ArtifactStat.RADIATION_REMOVAL, 0.1),
                artifact("mod:hot", rules("fry", 1), ArtifactStat.PROTECTION_THERMAL, 100)), Collections.<String, Integer>emptyMap());
    }

    @Test
    public void certainChanceGivesAnArtifactToEveryAnomalyThatHasOne() {
        List<String> kinds = Arrays.asList("fuzz", "fry", "plasma", "fuzz");
        List<Pick> picks = ArtifactSpawnRules.plan(sample(), kinds, 1.0, 100, new Random(1));
        // у «плазмы» в тестовом справочнике артефактов нет: её пропускаем
        assertEquals(3, picks.size());
        Set<Integer> indexes = new HashSet<>();
        for (Pick p : picks) {
            indexes.add(p.getAnomalyIndex());
            assertEquals(kinds.get(p.getAnomalyIndex()).equals("fuzz") ? "mod:fuzzy" : "mod:hot", p.getSpec().getId());
        }
        assertTrue(indexes.containsAll(Arrays.asList(0, 1, 3)));
    }

    @Test
    public void zeroChanceOrZeroLimitGivesNothing() {
        List<String> kinds = Arrays.asList("fuzz", "fry");
        assertTrue(ArtifactSpawnRules.plan(sample(), kinds, 0.0, 10, new Random(2)).isEmpty());
        assertTrue(ArtifactSpawnRules.plan(sample(), kinds, 1.0, 0, new Random(2)).isEmpty());
        assertTrue(ArtifactSpawnRules.plan(sample(), Collections.<String>emptyList(), 1.0, 10, new Random(2)).isEmpty());
    }

    @Test
    public void limitIsRespectedAndEachAnomalyGetsAtMostOne() {
        List<String> kinds = Arrays.asList("fuzz", "fuzz", "fuzz", "fry", "fry", "fry");
        List<Pick> picks = ArtifactSpawnRules.plan(sample(), kinds, 1.0, 4, new Random(3));
        assertEquals(4, picks.size());
        Set<Integer> indexes = new HashSet<>();
        for (Pick p : picks) {
            assertTrue("anomaly got two artifacts", indexes.add(p.getAnomalyIndex()));
        }
    }

    @Test
    public void chanceIsRoughlyFollowedOverManyAnomalies() {
        String[] many = new String[2000];
        Arrays.fill(many, "fuzz");
        int count = ArtifactSpawnRules.plan(sample(), Arrays.asList(many), 0.25, 100000, new Random(4)).size();
        assertTrue("expected about 500, got " + count, count > 420 && count < 580);
    }

    @Test
    public void sameSeedGivesSamePlan() {
        List<String> kinds = Arrays.asList("fuzz", "fry", "fuzz", "fry", "fuzz");
        List<Pick> a = ArtifactSpawnRules.plan(sample(), kinds, 0.6, 3, new Random(77));
        List<Pick> b = ArtifactSpawnRules.plan(sample(), kinds, 0.6, 3, new Random(77));
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).getAnomalyIndex(), b.get(i).getAnomalyIndex());
            assertEquals(a.get(i).getSpec().getId(), b.get(i).getSpec().getId());
        }
    }

    @Test
    public void limitedPlacesAreNotAlwaysTheSameAnomalies() {
        List<String> kinds = Arrays.asList("fuzz", "fuzz", "fuzz", "fuzz", "fuzz", "fuzz");
        Set<Integer> seen = new HashSet<>();
        for (int seed = 0; seed < 40; seed++) {
            for (Pick p : ArtifactSpawnRules.plan(sample(), kinds, 1.0, 1, new Random(seed))) {
                seen.add(p.getAnomalyIndex());
            }
        }
        assertTrue("shuffle should spread the choice, saw " + seen, seen.size() >= 4);
    }

    @Test
    public void anAnomalyCanGetUpToFourArtifactsEachWithItsOwnDelay() {
        List<String> kinds = Arrays.asList("fuzz", "fry");
        List<Pick> picks = ArtifactSpawnRules.plan(sample(), kinds, 1.0, 4, 100, 300.0, 2700.0, new Random(5));
        assertEquals(8, picks.size());
        int[] perAnomaly = new int[2];
        for (Pick p : picks) {
            perAnomaly[p.getAnomalyIndex()]++;
            assertTrue("delay " + p.getDelaySeconds(), p.getDelaySeconds() >= 300.0 && p.getDelaySeconds() <= 2700.0);
        }
        assertEquals(4, perAnomaly[0]);
        assertEquals(4, perAnomaly[1]);
        Set<Double> delays = new HashSet<>();
        for (Pick p : picks) {
            delays.add(p.getDelaySeconds());
        }
        assertTrue("delays should differ so artifacts do not all appear at once", delays.size() >= 6);
    }

    @Test
    public void neverMoreThanMaxPerAnomalyAndTotalLimitStillApplies() {
        List<String> kinds = Arrays.asList("fuzz", "fuzz", "fuzz");
        List<Pick> picks = ArtifactSpawnRules.plan(sample(), kinds, 1.0, 2, 5, 0.0, 0.0, new Random(9));
        assertEquals(5, picks.size());
        int[] perAnomaly = new int[3];
        for (Pick p : picks) {
            perAnomaly[p.getAnomalyIndex()]++;
        }
        for (int n : perAnomaly) {
            assertTrue("anomaly got " + n, n <= 2);
        }
    }

    @Test
    public void chancePerAttemptGivesAboutThatManyOnAverage() {
        String[] many = new String[1000];
        Arrays.fill(many, "fuzz");
        int count = ArtifactSpawnRules.plan(sample(), Arrays.asList(many), 0.25, 4, 100000, 0.0, 0.0, new Random(11)).size();
        // 1000 аномалий по 4 попытки с шансом 0.25: около 1000
        assertTrue("expected about 1000, got " + count, count > 900 && count < 1100);
    }

    @Test
    public void noDelayRangeMeansTheDelayIsTheMinimum() {
        List<Pick> picks = ArtifactSpawnRules.plan(sample(), Arrays.asList("fuzz"), 1.0, 3, 10, 120.0, 60.0, new Random(1));
        assertEquals(3, picks.size());
        for (Pick p : picks) {
            assertEquals(120.0, p.getDelaySeconds(), 1e-9);
        }
    }
}
