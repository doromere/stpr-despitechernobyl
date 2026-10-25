package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ElectraRulesTest {

    @Test
    public void zoneUsesDistanceAndHeight() {
        assertTrue(ElectraRules.inZone(2.0, 0.5, 0.0, 3.0));
        assertFalse(ElectraRules.inZone(3.5, 0.5, 0.0, 3.0));
        assertFalse(ElectraRules.inZone(0.0, 2.5, 0.0, 3.0));
        assertFalse(ElectraRules.inZone(0.0, -0.6, 0.0, 3.0));
    }

    @Test
    public void noProtectionTakesFullDamage() {
        assertEquals(12.0, ElectraRules.damage(12.0, 0.0, 3), 1e-9);
        assertEquals(12.0, ElectraRules.damage(12.0, Double.NaN, 3), 1e-9);
    }

    @Test
    public void protectionCutsDamagePartlyAndFully() {
        assertEquals(6.0, ElectraRules.damage(12.0, 150.0, 3), 1e-9); // 150 из 300: проходит половина
        assertEquals(0.0, ElectraRules.damage(12.0, 300.0, 3), 1e-9);
        assertEquals(0.0, ElectraRules.damage(12.0, 500.0, 3), 1e-9);
        assertEquals(0.0, ElectraRules.damage(0.0, 0.0, 3), 1e-9);
    }

    @Test
    public void higherLevelNeedsMoreProtection() {
        assertTrue(ElectraRules.damage(10.0, 200.0, 5) > ElectraRules.damage(10.0, 200.0, 2));
        assertEquals(0.0, ElectraRules.damage(10.0, 200.0, 2), 1e-9);
    }

    @Test
    public void arcCountGrowsWithRadiusWithinLimits() {
        assertEquals(4, ElectraRules.arcCount(1));
        assertEquals(6, ElectraRules.arcCount(3));
        assertEquals(11, ElectraRules.arcCount(8));
        assertEquals(12, ElectraRules.arcCount(20));
    }
}
