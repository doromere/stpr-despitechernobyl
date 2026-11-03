package ru.despitechernobyl.core.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static ru.despitechernobyl.core.artifact.ArtifactTestSupport.artifact;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import ru.despitechernobyl.core.radiation.HazardType;

public class ArtifactBuildTest {

    @Test
    public void emptyBuildChangesNothing() {
        ArtifactBuild b = ArtifactBuild.of(Collections.<ArtifactSpec>emptyList());
        assertTrue(b.isEmpty());
        assertEquals(0.0, b.capacityBonus(), 1e-12);
        assertEquals(1.0, b.speedMultiplier(), 1e-12);
        assertEquals(0.0, b.protection(HazardType.RADIATION), 1e-12);
        assertEquals(0.0, b.bleedChance(), 1e-12);
    }

    @Test
    public void propertiesAddUpAcrossArtifacts() {
        ArtifactSpec a = artifact("a", ArtifactStat.CAPACITY, 8, ArtifactStat.PROTECTION_RADIATION, 100, ArtifactStat.RADIATION_REMOVAL, 0.1);
        ArtifactSpec b = artifact("b", ArtifactStat.CAPACITY, -3, ArtifactStat.PROTECTION_RADIATION, 50, ArtifactStat.REGEN, 0.2);
        ArtifactBuild build = ArtifactBuild.of(Arrays.asList(a, b, null));
        assertEquals(5.0, build.capacityBonus(), 1e-12);
        assertEquals(150.0, build.protection(HazardType.RADIATION), 1e-12);
        assertEquals(0.1, build.radiationRemovalPerSecond(), 1e-12);
        assertEquals(0.2, build.regenPerSecond(), 1e-12);
    }

    @Test
    public void protectionCanGoNegative() {
        ArtifactBuild build = ArtifactBuild.of(Arrays.asList(artifact("a", ArtifactStat.PROTECTION_ELECTRIC, -60)));
        assertEquals(-60.0, build.protection(HazardType.ELECTRIC), 1e-12);
    }

    @Test
    public void speedIsLimited() {
        assertEquals(1.05, ArtifactBuild.of(Arrays.asList(artifact("a", ArtifactStat.SPEED, 5))).speedMultiplier(), 1e-12);
        assertEquals(ArtifactBuild.MAX_SPEED, ArtifactBuild.of(Arrays.asList(artifact("a", ArtifactStat.SPEED, 80))).speedMultiplier(), 1e-12);
        assertEquals(ArtifactBuild.MIN_SPEED, ArtifactBuild.of(Arrays.asList(artifact("a", ArtifactStat.SPEED, -90))).speedMultiplier(), 1e-12);
    }

    @Test
    public void regenAndRemovalNeverNegativeAndBleedIsPercent() {
        ArtifactBuild build = ArtifactBuild.of(Arrays.asList(
                artifact("a", ArtifactStat.REGEN, -1.0, ArtifactStat.RADIATION_REMOVAL, -0.5, ArtifactStat.BLEED_CHANCE, 80),
                artifact("b", ArtifactStat.BLEED_CHANCE, 60)));
        assertEquals(0.0, build.regenPerSecond(), 1e-12);
        assertEquals(0.0, build.radiationRemovalPerSecond(), 1e-12);
        assertEquals(100.0, build.bleedChance(), 1e-12);
    }

    @Test
    public void everyHazardHasItsProtectionStat() {
        for (HazardType type : HazardType.values()) {
            assertTrue(ArtifactStat.protection(type).getKey().startsWith("prot"));
        }
    }

    @Test
    public void statKeysAreUniqueAndFindable() {
        for (ArtifactStat stat : ArtifactStat.values()) {
            assertEquals(stat, ArtifactStat.byKey(stat.getKey()));
        }
        assertEquals(null, ArtifactStat.byKey("nope"));
    }
}
