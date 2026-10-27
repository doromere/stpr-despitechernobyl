package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SteamRulesTest {

    @Test
    public void zoneIsACylinderAndFairlyTall() {
        assertTrue(SteamRules.inZone(2.9, 0.0, 0.0, 3));
        assertFalse(SteamRules.inZone(3.1, 0.0, 0.0, 3));
        assertTrue(SteamRules.inZone(0.0, 3.9, 0.0, 3));
        assertFalse(SteamRules.inZone(0.0, 4.2, 0.0, 3));
        assertFalse(SteamRules.inZone(0.0, -0.6, 0.0, 3));
    }

    @Test
    public void someoneWhoStandsThroughTheWholeJetTakesExactlyTheTotalDamage() {
        int burst = 70;
        int fade = 50;
        double weights = SteamRules.weightSum(burst, fade);
        int pulses = FryRules.pulses(burst + fade);
        double sum = 0.0;
        for (int k = 0; k < pulses; k++) {
            sum += SteamRules.pulseDamage(18.0, SteamRules.pulseStrength(k, burst, fade), weights, 0.0, 3);
        }
        assertEquals(18.0, sum, 1e-6);
    }

    @Test
    public void thermalProtectionCutsTheDamageAndFullProtectionBlocksIt() {
        double w = SteamRules.weightSum(70, 50);
        double full = SteamRules.pulseDamage(18.0, 1.0, w, 0.0, 3);
        assertTrue(SteamRules.pulseDamage(18.0, 1.0, w, 150.0, 3) < full);
        assertEquals(0.0, SteamRules.pulseDamage(18.0, 1.0, w, 300.0, 3), 1e-9);
    }

    @Test
    public void jetFadesToZeroSmoothly() {
        assertEquals(1.0, SteamRules.strength(1.0, 3.5, 2.5), 1e-9);
        assertEquals(0.0, SteamRules.strength(6.0, 3.5, 2.5), 1e-9);
        double prev = 1.0;
        for (double t = 3.5; t <= 6.0; t += 0.02) {
            double s = SteamRules.strength(t, 3.5, 2.5);
            assertTrue(s <= prev + 1e-12 && prev - s < 0.05);
            prev = s;
        }
    }
}
