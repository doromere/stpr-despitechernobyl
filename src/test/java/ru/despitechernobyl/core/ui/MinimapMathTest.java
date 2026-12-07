package ru.despitechernobyl.core.ui;

import org.junit.Test;

import static org.junit.Assert.*;

public class MinimapMathTest {

    @Test
    public void projectRotatesWorldPointsIntoPlayerViewSpace() {
        // Игрок смотрит на Север (azimuth = 0 -> вперёд -Z, вправо +X)
        MinimapMath.RadarPoint ahead = MinimapMath.project(0.0, -24.0, 0.0, 48.0);
        assertEquals(0.0, ahead.x, 0.001);
        assertEquals(-0.5, ahead.y, 0.001);
        assertFalse(ahead.clamped);

        MinimapMath.RadarPoint right = MinimapMath.project(24.0, 0.0, 0.0, 48.0);
        assertEquals(0.5, right.x, 0.001);
        assertEquals(0.0, right.y, 0.001);

        // Игрок смотрит на Восток (azimuth = 90 -> вперёд +X, вправо +Z)
        MinimapMath.RadarPoint eastAhead = MinimapMath.project(48.0, 0.0, 90.0, 48.0);
        assertEquals(0.0, eastAhead.x, 0.001);
        assertEquals(-1.0, eastAhead.y, 0.001);
        assertFalse(eastAhead.clamped);

        // Дальняя точка прижимается к ободку (radius = 1)
        MinimapMath.RadarPoint far = MinimapMath.project(0.0, -200.0, 0.0, 48.0);
        assertTrue(far.clamped);
        assertEquals(1.0, Math.hypot(far.x, far.y), 0.001);
    }

    @Test
    public void formatWorldTimeMatchesMinecraftClock() {
        assertEquals("06:00", MinimapMath.formatWorldTime(0L));
        assertEquals("12:00", MinimapMath.formatWorldTime(6000L));
        assertEquals("18:00", MinimapMath.formatWorldTime(12000L));
        assertEquals("00:00", MinimapMath.formatWorldTime(18000L));
    }
}
