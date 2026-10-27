package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PendulumLookTest {

    @Test
    public void flareStartsAndEndsAtZero() {
        assertEquals(0.0, PendulumLook.hitFlare(0.0), 1e-9);
        assertEquals(0.0, PendulumLook.hitFlare(PendulumLook.HIT_SECONDS), 1e-9);
        assertEquals(1.0, PendulumLook.hitFlare(0.05), 1e-9);
        double prev = 0.0;
        for (double t = 1.0 / 60; t < 0.6; t += 1.0 / 60) {
            double f = PendulumLook.hitFlare(t);
            assertTrue(f >= 0.0 && f <= 1.0 && Math.abs(f - prev) < 0.8);
            prev = f;
        }
    }

    @Test
    public void waveIsBrighterWhereItIsFast() {
        assertEquals(0.25, PendulumLook.speedFactor(0.0, 5.0), 1e-9);
        assertEquals(1.0, PendulumLook.speedFactor(5.0, 5.0), 1e-9);
        assertEquals(1.0, PendulumLook.speedFactor(-5.0, 5.0), 1e-9);
        assertTrue(PendulumLook.speedFactor(2.0, 5.0) > 0.25 && PendulumLook.speedFactor(2.0, 5.0) < 1.0);
        assertTrue(PendulumLook.groundGlow(1.0) > PendulumLook.groundGlow(0.25));
    }
}
