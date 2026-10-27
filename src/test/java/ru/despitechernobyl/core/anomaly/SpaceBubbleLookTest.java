package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpaceBubbleLookTest {

    private static final double STEP = 1.0 / 60.0;

    @Test
    public void chargeApproachesTheTargetWithoutOvershootOrJumps() {
        double c = 0.0;
        double prev = c;
        for (int i = 0; i < 120; i++) {
            c = SpaceBubbleLook.approach(c, 0.8, STEP);
            assertTrue(c >= prev && c <= 0.8 + 1e-12);
            assertTrue(c - prev <= SpaceBubbleLook.CHARGE_RISE * STEP + 1e-12);
            prev = c;
        }
        assertEquals(0.8, c, 1e-9);
        for (int i = 0; i < 120; i++) {
            c = SpaceBubbleLook.approach(c, 0.0, STEP);
            assertTrue(prev - c <= SpaceBubbleLook.CHARGE_FALL * STEP + 1e-12);
            prev = c;
        }
        assertEquals(0.0, c, 1e-9);
    }

    @Test
    public void flashesStartAndEndAtZero() {
        assertEquals(0.0, SpaceBubbleLook.flash(0.0), 1e-9);
        assertEquals(0.0, SpaceBubbleLook.flash(SpaceBubbleLook.FLASH_SECONDS), 1e-9);
        assertEquals(1.0, SpaceBubbleLook.flash(0.08), 1e-9);
        assertEquals(0.0, SpaceBubbleLook.arrive(0.0), 1e-9);
        assertEquals(0.0, SpaceBubbleLook.arrive(SpaceBubbleLook.ARRIVE_SECONDS), 1e-9);
        double prev = 0.0;
        for (double t = STEP; t < 1.0; t += STEP) {
            double f = SpaceBubbleLook.flash(t);
            double a = SpaceBubbleLook.arrive(t);
            assertTrue(Math.abs(f - prev) < 0.7);
            assertTrue(a >= 0.0 && a <= 1.0 && f >= 0.0 && f <= 1.0);
            prev = f;
        }
    }

    @Test
    public void screenFlashRisesWhileTravelingAndFadesAfterArrival() {
        assertEquals(0.0, SpaceBubbleLook.screenFlash(-1.0, -1.0), 0.0);
        assertEquals(1.0, SpaceBubbleLook.screenFlash(0.5, -1.0), 1e-9);
        assertEquals(0.0, SpaceBubbleLook.screenFlash(2.0, 0.7), 1e-9);
        double prev = 1.0;
        for (double t = 0.0; t < 0.7; t += STEP) {
            double v = SpaceBubbleLook.screenFlash(1.0 + t, t);
            assertTrue(v <= prev + 1e-12);
            prev = v;
        }
    }

    @Test
    public void breathingStaysSmallAndGentle() {
        double prev = SpaceBubbleLook.breath(0.0, 5L);
        for (double t = STEP; t < 30.0; t += STEP) {
            double v = SpaceBubbleLook.breath(t, 5L);
            assertTrue(v > 0.975 && v < 1.025);
            assertTrue(Math.abs(v - prev) < 0.002);
            prev = v;
        }
        assertEquals(1.0, SpaceBubbleLook.chargeScale(0.0), 1e-9);
        assertTrue(SpaceBubbleLook.chargeScale(1.0) < 1.0 && SpaceBubbleLook.chargeScale(1.0) > 0.9);
    }
}
