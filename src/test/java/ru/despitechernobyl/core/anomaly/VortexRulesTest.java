package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VortexRulesTest {

    @Test
    public void radiiAreClamped() {
        assertEquals(6.0, VortexRules.pullRadius(3, 2.0), 1e-9);
        assertEquals(VortexRules.MAX_PULL_RADIUS, VortexRules.pullRadius(8, 4.0), 1e-9);
        assertEquals(3.0, VortexRules.pullRadius(3, 0.5), 1e-9); // не меньше радиуса зоны
        assertEquals(1.5, VortexRules.coreRadius(4, 1.5), 1e-9);
        assertEquals(1.0, VortexRules.coreRadius(1, 1.5), 1e-9);
        assertEquals(0.6, VortexRules.coreRadius(4, 0.0), 1e-9);
    }

    @Test
    public void zonesUseDistanceAndHeight() {
        assertTrue(VortexRules.inTrigger(2.0, 0.5, 0.0, 3.0));
        assertFalse(VortexRules.inTrigger(3.5, 0.5, 0.0, 3.0));
        assertFalse(VortexRules.inTrigger(0.0, 2.5, 0.0, 3.0));
        assertTrue(VortexRules.inPull(5.0, 2.8, 0.0, 6.0));
        assertFalse(VortexRules.inPull(5.0, 3.5, 0.0, 6.0));
        assertTrue(VortexRules.inCore(0.5, 0.0, 0.5, 1.5));
        assertFalse(VortexRules.inCore(1.4, 0.0, 1.4, 1.5));
    }

    @Test
    public void pullPointsToTheCenterAndGrowsNearIt() {
        double[] far = VortexRules.pull(5.0, 0.0, 0.0, 6.0, 0.1, 1.0);
        double[] near = VortexRules.pull(1.0, 0.0, 0.0, 6.0, 0.1, 1.0);
        assertTrue("pulls towards the center (negative x)", far[0] < 0.0 && near[0] < 0.0);
        assertTrue("stronger when closer", Math.abs(near[0]) > Math.abs(far[0]));
        assertTrue("swirl pushes sideways", near[2] != 0.0);
    }

    @Test
    public void pullRampsUpAndStopsOutsideRadius() {
        double early = Math.abs(VortexRules.pull(3.0, 0.0, 0.0, 6.0, 0.1, 0.0)[0]);
        double late = Math.abs(VortexRules.pull(3.0, 0.0, 0.0, 6.0, 0.1, 1.0)[0]);
        assertTrue(late > early * 2.0);
        double[] outside = VortexRules.pull(7.0, 0.0, 0.0, 6.0, 0.1, 1.0);
        assertEquals(0.0, outside[0] + outside[1] + outside[2], 0.0);
        double[] atCenter = VortexRules.pull(0.0, 0.0, 0.0, 6.0, 0.1, 1.0);
        assertEquals(0.0, atCenter[0], 0.0);
    }

    @Test
    public void horizontalSpeedIsClamped() {
        double[] v = VortexRules.clampHorizontal(3.0, 4.0, 1.0);
        assertEquals(1.0, Math.sqrt(v[0] * v[0] + v[1] * v[1]), 1e-9);
        double[] slow = VortexRules.clampHorizontal(0.1, 0.1, 1.0);
        assertEquals(0.1, slow[0], 0.0);
    }

    @Test
    public void cycleChargesDischargesAndRecovers() {
        VortexCycle c = new VortexCycle();
        assertTrue(c.isIdle());
        assertTrue(c.trigger(50, 100));
        assertFalse("already charging", c.trigger(50, 100));
        assertEquals(0.0, c.progress(), 1e-9);
        assertEquals(VortexCycle.Event.NONE, c.tick(25));
        assertEquals(0.5, c.progress(), 1e-9);
        assertEquals(VortexCycle.Event.DISCHARGE, c.tick(25));
        assertEquals(VortexCycle.Phase.COOLDOWN, c.getPhase());
        assertFalse(c.trigger(50, 100)); // перезаряжается
        assertEquals(VortexCycle.Event.NONE, c.tick(99));
        assertEquals(VortexCycle.Event.READY, c.tick(1));
        assertTrue(c.isIdle());
        assertTrue(c.trigger(10, 0));
        assertEquals(VortexCycle.Event.DISCHARGE, c.tick(10));
        assertTrue("no cooldown: idle again at once", c.isIdle());
    }

    @Test
    public void dischargeHappensOnlyOnce() {
        VortexCycle c = new VortexCycle();
        c.trigger(4, 4);
        int discharges = 0;
        for (int i = 0; i < 20; i++) {
            if (c.tick(1) == VortexCycle.Event.DISCHARGE) {
                discharges++;
            }
        }
        assertEquals(1, discharges);
    }
}
