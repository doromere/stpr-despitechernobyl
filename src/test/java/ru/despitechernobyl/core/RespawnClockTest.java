package ru.despitechernobyl.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RespawnClockTest {

    @Test
    public void neverFilledContainerIsAlwaysDue() {
        assertTrue(RespawnClock.isDue(0L, RespawnClock.NEVER_FILLED));
        assertTrue(RespawnClock.isDue(1_000_000L, RespawnClock.NEVER_FILLED));
    }

    @Test
    public void notDueBeforeDeadlineAndDueAtDeadline() {
        assertFalse(RespawnClock.isDue(99L, 100L));
        assertTrue(RespawnClock.isDue(100L, 100L));
        assertTrue(RespawnClock.isDue(101L, 100L));
    }

    @Test
    public void nextRefillIsNowPlusRespawnTicks() {
        assertEquals(12_500L, RespawnClock.nextRefillAfter(500L, 12_000));
    }

    @Test
    public void ticksUntilNeverNegative() {
        assertEquals(0L, RespawnClock.ticksUntil(10L, RespawnClock.NEVER_FILLED));
        assertEquals(0L, RespawnClock.ticksUntil(200L, 100L));
        assertEquals(90L, RespawnClock.ticksUntil(10L, 100L));
    }
}
