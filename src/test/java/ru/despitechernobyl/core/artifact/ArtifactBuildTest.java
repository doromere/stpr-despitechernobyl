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

    @Test
    public void ruptureResistIsCappedAndRadiationIsConvertedFromUnits() {
        ArtifactBuild b = ArtifactBuild.of(Arrays.asList(
                artifact("a", ArtifactStat.RUPTURE_RESIST, 8, ArtifactStat.RADIATION, 5),
                artifact("b", ArtifactStat.RUPTURE_RESIST, 100, ArtifactStat.RADIATION, 5)));
        assertEquals(ArtifactBuild.MAX_RUPTURE_RESIST, b.ruptureResist(), 1e-9);
        assertEquals(10 * ArtifactBuild.RADIATION_UNIT, b.radiationPerSecond(), 1e-12);
        ArtifactBuild one = ArtifactBuild.of(Arrays.asList(artifact("a", ArtifactStat.RUPTURE_RESIST, 8, ArtifactStat.RADIATION, 5)));
        assertEquals(8.0, one.ruptureResist(), 1e-9);
        assertEquals("5 units are a little above the natural 0.02 per second", 0.025, one.radiationPerSecond(), 1e-12);
        // отрицательные значения не дают ни защиты, ни «отрицательного фона»
        ArtifactBuild bad = ArtifactBuild.of(Arrays.asList(artifact("x", ArtifactStat.RUPTURE_RESIST, -20, ArtifactStat.RADIATION, -5)));
        assertEquals(0.0, bad.ruptureResist(), 0.0);
        assertEquals(0.0, bad.radiationPerSecond(), 0.0);
    }

    @Test
    public void radiationIsAMinusAndRuptureAPlusForRarity() {
        assertTrue(ArtifactStat.RADIATION.benefit(5) < 0.0);
        assertTrue(ArtifactStat.RADIATION.benefit(-5) > 0.0);
        assertTrue(ArtifactStat.RUPTURE_RESIST.benefit(8) > 0.0);
    }
}
