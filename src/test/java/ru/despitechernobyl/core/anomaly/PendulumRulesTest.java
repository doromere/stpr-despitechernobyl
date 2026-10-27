package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PendulumRulesTest {

    private static final double STEP = 1.0 / 60.0;

    @Test
    public void waveSwingsBetweenTheEndsAndRestsAtThem() {
        double length = 12.0;
        double period = 8.0;
        assertEquals(0.0, PendulumRules.wavePosition(length, period, 0.0, 0.0), 1e-9);
        assertEquals(length, PendulumRules.wavePosition(length, period, 4.0, 0.0), 1e-9);
        assertEquals(0.0, PendulumRules.wavePosition(length, period, 8.0, 0.0), 1e-9);
        assertEquals(length * 0.5, PendulumRules.wavePosition(length, period, 2.0, 0.0), 1e-9);
        assertEquals(0.0, PendulumRules.waveVelocity(length, period, 0.0, 0.0), 1e-9);
        assertEquals(PendulumRules.maxSpeed(length, period), PendulumRules.waveVelocity(length, period, 2.0, 0.0), 1e-9);
        assertTrue(PendulumRules.waveVelocity(length, period, 6.0, 0.0) < 0.0); // на обратном пути
        for (double t = 0.0; t < 40.0; t += 0.05) {
            double x = PendulumRules.wavePosition(length, period, t, 1.3);
            assertTrue(x >= -1e-9 && x <= length + 1e-9);
        }
    }

    @Test
    public void waveMovesWithoutJumps() {
        double prev = PendulumRules.wavePosition(32.0, 4.0, 0.0, 0.0);
        double maxStep = PendulumRules.maxSpeed(32.0, 4.0) * STEP;
        for (double t = STEP; t < 20.0; t += STEP) {
            double x = PendulumRules.wavePosition(32.0, 4.0, t, 0.0);
            assertTrue(Math.abs(x - prev) <= maxStep + 1e-9);
            prev = x;
        }
    }

    @Test
    public void defaultSwingIsSlowerThanASprintingPlayer() {
        // игрок бежит 5.6 блока в секунду: на обычной полосе (12 блоков) волна в самом быстром месте медленнее
        assertTrue(PendulumRules.maxSpeed(PendulumRules.length(3), PendulumRules.DEFAULT_PERIOD) < 5.6);
    }

    @Test
    public void onlyAnEntityUnderTheWaveIsHit() {
        double length = 12.0;
        assertTrue(PendulumRules.hits(6.0, 0.0, 0.9, 0.3, length, 3, 6.5));
        assertFalse(PendulumRules.hits(6.0, 0.0, 0.9, 0.3, length, 3, 9.0)); // волна далеко: безопасно
        assertFalse(PendulumRules.hits(6.0, 2.0, 0.9, 0.3, length, 3, 6.0)); // сбоку от полосы (ширина 3, полуширина 1.5 + 0.3)
        assertTrue(PendulumRules.hits(6.0, 1.7, 0.9, 0.3, length, 3, 6.0));
        assertFalse(PendulumRules.hits(6.0, 0.0, 3.5, 0.3, length, 3, 6.0)); // над зоной
        assertFalse(PendulumRules.hits(-3.0, 0.0, 0.9, 0.3, length, 3, 0.0)); // за началом полосы
    }

    @Test
    public void geometryHelpers() {
        assertEquals(4.0, PendulumRules.length(1), 0.0);
        assertEquals(32.0, PendulumRules.length(99), 0.0);
        assertEquals(1, PendulumRules.axisFromYaw(0.0));   // смотрит на юг: вдоль Z
        assertEquals(0, PendulumRules.axisFromYaw(90.0));  // на запад: вдоль X
        double[] f = PendulumRules.footprint(0, 10.5, 20.5, 3, 4);
        assertEquals(4.5, f[0], 1e-9);
        assertEquals(16.5, f[2], 1e-9);
        assertEquals(4.0, f[3] - f[1], 1e-9);
        int w = PendulumRules.WIDTHS[0];
        for (int i = 0; i < PendulumRules.WIDTHS.length; i++) {
            assertEquals(PendulumRules.WIDTHS[i], w);
            w = PendulumRules.nextWidth(w);
        }
        assertEquals(PendulumRules.WIDTHS[0], w);
        assertEquals(6, PendulumRules.clampWidth(40));
    }
}
