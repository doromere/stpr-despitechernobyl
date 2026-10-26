package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FryCycleTest {

    @Test
    public void startsIdleAndOnlyTriggersFromIdle() {
        FryCycle c = new FryCycle();
        assertTrue(c.isIdle());
        assertEquals(FryCycle.Event.NONE, c.tick(1));
        assertTrue(c.trigger(12, 26, 80));
        assertTrue(c.isCharging());
        assertFalse("already running", c.trigger(12, 26, 80));
    }

    @Test
    public void goesThroughAllPhasesWithExactTiming() {
        FryCycle c = new FryCycle();
        c.trigger(12, 26, 80);
        int tick = 0;
        int erupt = -1;
        int end = -1;
        int ready = -1;
        while (tick < 500 && ready < 0) {
            tick++;
            FryCycle.Event e = c.tick(1);
            if (e == FryCycle.Event.ERUPT) {
                erupt = tick;
            } else if (e == FryCycle.Event.END) {
                end = tick;
            } else if (e == FryCycle.Event.READY) {
                ready = tick;
            }
        }
        assertEquals(12, erupt);
        assertEquals(12 + 26, end);
        assertEquals(12 + 26 + 80, ready);
        assertTrue(c.isIdle());
    }

    @Test
    public void eachEventHappensExactlyOnce() {
        FryCycle c = new FryCycle();
        c.trigger(5, 10, 5);
        int erupt = 0;
        int end = 0;
        int ready = 0;
        for (int i = 0; i < 100; i++) {
            FryCycle.Event e = c.tick(1);
            if (e == FryCycle.Event.ERUPT) {
                erupt++;
            } else if (e == FryCycle.Event.END) {
                end++;
            } else if (e == FryCycle.Event.READY) {
                ready++;
            }
        }
        assertEquals(1, erupt);
        assertEquals(1, end);
        assertEquals(1, ready);
    }

    @Test
    public void activeElapsedCountsPulsesFromZero() {
        FryCycle c = new FryCycle();
        c.trigger(3, 26, 0);
        c.tick(1);
        c.tick(1);
        assertEquals(FryCycle.Event.ERUPT, c.tick(1));
        assertTrue(c.isActive());
        assertEquals("first tick of burning", 0, c.activeElapsed());
        int pulses = 1; // удар в нулевой тик
        for (int i = 1; i <= 30 && c.isActive(); i++) {
            c.tick(1);
            if (c.isActive() && c.activeElapsed() % FryRules.PULSE_TICKS == 0) {
                pulses++;
            }
        }
        assertEquals(FryRules.pulses(26), pulses);
        assertEquals(0, c.activeElapsed());
    }

    @Test
    public void zeroCooldownReturnsStraightToIdle() {
        FryCycle c = new FryCycle();
        c.trigger(1, 2, 0);
        assertEquals(FryCycle.Event.ERUPT, c.tick(1));
        c.tick(1);
        assertEquals(FryCycle.Event.END, c.tick(1));
        assertTrue(c.isIdle());
    }

    @Test
    public void canBeTriggeredAgainAfterTheCooldown() {
        FryCycle c = new FryCycle();
        c.trigger(1, 1, 1);
        for (int i = 0; i < 10; i++) {
            c.tick(1);
        }
        assertTrue(c.isIdle());
        assertTrue(c.trigger(1, 1, 1));
    }
}
