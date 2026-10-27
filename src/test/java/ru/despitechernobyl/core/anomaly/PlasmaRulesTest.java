package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlasmaRulesTest {

    @Test
    public void fullProtectionBlocksEverythingPartialBlocksPart() {
        assertEquals(4.0, PlasmaRules.pulseDamage(8.0, 0.0, 4), 1e-9); // 8 в секунду, удар раз в полсекунды
        assertEquals(0.0, PlasmaRules.pulseDamage(8.0, 400.0, 4), 1e-9);
        double half = PlasmaRules.pulseDamage(8.0, 200.0, 4);
        assertTrue(half > 1.0 && half < 3.0);
        assertEquals(0.0, PlasmaRules.pulseDamage(0.0, 0.0, 4), 0.0);
    }

    @Test
    public void plasmaHitsHarderThanElectraOverTime() {
        // электра: 12 урона раз в цикл (1 с зарядка + 3 с перезарядка), плазма 8 в секунду без перерыва
        double electraPerSecond = 12.0 / 4.0;
        assertTrue(PlasmaRules.pulseDamage(8.0, 0.0, 4) / PlasmaRules.PULSE_SECONDS > electraPerSecond);
    }

    @Test
    public void zoneIsACylinderAroundTheMarker() {
        assertTrue(PlasmaRules.inZone(2.9, 0.0, 0.0, 3));
        assertFalse(PlasmaRules.inZone(3.1, 0.0, 0.0, 3));
        assertFalse(PlasmaRules.inZone(0.0, -0.6, 0.0, 3));
        assertTrue(PlasmaRules.inZone(0.0, 1.9, 0.0, 3));
        assertFalse(PlasmaRules.inZone(0.0, PlasmaRules.zoneHeight(3) + 0.1, 0.0, 3));
    }

    @Test
    public void ballGrowsWithTheZoneButStaysSmallerAndInsideIt() {
        double prev = 0.0;
        for (int r = 1; r <= 8; r++) {
            double ball = PlasmaRules.ballRadius(r);
            assertTrue(ball > prev);
            assertTrue("ball must be smaller than the zone at r=" + r, ball < r + 0.5);
            assertTrue(PlasmaRules.ballCenterHeight(r) + ball <= PlasmaRules.zoneHeight(r) + 0.5);
            prev = ball;
        }
    }
}
