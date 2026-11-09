package ru.despitechernobyl.core.weapon;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BreathCycleTest {

    @Test
    public void goesForwardThenBackwardWithoutJumps() {
        int frames = 362;
        double fps = 60;
        assertEquals(0.0, BreathCycle.frame(0, frames, fps), 1e-9);
        assertEquals(60.0, BreathCycle.frame(1.0, frames, fps), 1e-9);
        assertEquals(361.0, BreathCycle.frame(361.0 / 60.0, frames, fps), 1e-6);
        // после конца записи идём назад
        assertEquals(361.0 - 60.0, BreathCycle.frame(361.0 / 60.0 + 1.0, frames, fps), 1e-6);
        // полный круг туда и обратно возвращает к началу
        assertEquals(0.0, BreathCycle.frame(2.0 * 361.0 / 60.0, frames, fps), 1e-6);
    }

    @Test
    public void neverLeavesTheRecording() {
        for (double t = 0; t < 50; t += 0.137) {
            double f = BreathCycle.frame(t, 362, 60);
            assertEquals(true, f >= 0 && f <= 361);
        }
    }

    @Test
    public void badInputGivesFirstFrame() {
        assertEquals(0.0, BreathCycle.frame(Double.NaN, 362, 60), 0);
        assertEquals(0.0, BreathCycle.frame(-1, 362, 60), 0);
        assertEquals(0.0, BreathCycle.frame(5, 1, 60), 0);
    }
}
