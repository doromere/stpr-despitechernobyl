package ru.despitechernobyl.core.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TrailBarTest {

    @Test
    public void firstValueHasNoTrail() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 0.8);
        assertEquals(0.8, bar.getValue(), 1e-9);
        assertEquals(0.8, bar.getTrail(), 1e-9);
    }

    @Test
    public void lossLeavesTrailThatWaitsThenCatchesUp() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 0.85);
        bar.update(0.05, 0.78);
        assertEquals(0.85, bar.getTrail(), 1e-9); // стоит на месте
        for (int i = 0; i < 7; i++) {
            bar.update(0.05, 0.78); // 0.35 с: ещё ждёт (0.45)
        }
        assertEquals(0.85, bar.getTrail(), 1e-9);
        for (int i = 0; i < 20; i++) {
            bar.update(0.05, 0.78); // дальше догоняет
        }
        assertEquals(0.78, bar.getTrail(), 1e-9);
    }

    @Test
    public void gainRemovesTheTrailAtOnce() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 0.9);
        bar.update(0.05, 0.5);
        bar.update(0.05, 0.95);
        assertEquals(0.95, bar.getTrail(), 1e-9);
    }

    @Test
    public void trailNeverBelowValueAndInputIsClamped() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 2.0);
        assertEquals(1.0, bar.getValue(), 1e-9);
        bar.update(0.05, -3.0);
        assertEquals(0.0, bar.getValue(), 1e-9);
        for (int i = 0; i < 100; i++) {
            bar.update(0.05, 0.0);
            assertTrue(bar.getTrail() >= bar.getValue());
        }
        assertEquals(0.0, bar.getTrail(), 1e-9);
        bar.update(Double.NaN, Double.NaN);
        bar.update(-1.0, 0.5);
        assertEquals(0.5, bar.getValue(), 1e-9);
    }

    @Test
    public void resetForgetsTheTrail() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 1.0);
        bar.update(0.05, 0.3);
        bar.reset();
        bar.update(0.05, 0.3);
        assertEquals(0.3, bar.getTrail(), 1e-9);
    }
}
