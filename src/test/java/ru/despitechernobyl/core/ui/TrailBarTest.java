package ru.despitechernobyl.core.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TrailBarTest {

    private static void run(TrailBar bar, double seconds, double value) {
        for (int i = 0; i < Math.round(seconds * 20); i++) {
            bar.update(0.05, value);
        }
    }

    @Test
    public void firstValueHasNoTrailAndNoEasing() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 0.8);
        assertEquals(0.8, bar.getValue(), 1e-9);
        assertEquals(0.8, bar.getTrail(), 1e-9);
    }

    @Test
    public void riseIsSmoothNotAJump() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 0.5);
        bar.update(0.05, 0.55); // здоровье выросло на 5% скачком
        double first = bar.getValue();
        assertTrue("не должно перепрыгнуть сразу", first > 0.5 && first < 0.52);
        double prev = first;
        for (int i = 0; i < 40; i++) {
            bar.update(0.05, 0.55);
            assertTrue("рост без откатов", bar.getValue() >= prev);
            assertTrue("без перелёта", bar.getValue() <= 0.55 + 1e-9);
            prev = bar.getValue();
        }
        assertEquals(0.55, bar.getValue(), 1e-3);
    }

    @Test
    public void lossIsEasedAndLeavesTrailThatWaitsThenCatchesUp() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 0.85);
        bar.update(0.05, 0.78);
        assertTrue(bar.getValue() < 0.85 && bar.getValue() > 0.78); // плавно, не скачком
        assertEquals(0.85, bar.getTrail(), 1e-9); // след на месте
        run(bar, 0.35, 0.78); // показ уже дошёл, след ещё ждёт
        assertEquals(0.78, bar.getValue(), 0.01);
        assertEquals(0.85, bar.getTrail(), 1e-9);
        run(bar, 1.5, 0.78); // дальше догоняет
        assertEquals(0.78, bar.getTrail(), 1e-9);
    }

    @Test
    public void naturalRegenAfterHitDoesNotJerk() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 1.0);
        run(bar, 1.0, 0.78);
        double maxStep = 0.0;
        double prev = bar.getValue();
        double health = 0.78;
        for (int i = 0; i < 20 * 6; i++) {
            if (i % 10 == 0 && health < 1.0) {
                health = Math.min(1.0, health + 0.05); // реген: +5% раз в полсекунды
            }
            bar.update(0.05, health);
            maxStep = Math.max(maxStep, Math.abs(bar.getValue() - prev));
            prev = bar.getValue();
        }
        assertTrue("за кадр шкала сдвигается не больше 2%: " + maxStep, maxStep < 0.02);
    }

    @Test
    public void trailNeverBelowValueAndInputIsClamped() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 2.0);
        assertEquals(1.0, bar.getValue(), 1e-9);
        for (int i = 0; i < 100; i++) {
            bar.update(0.05, -3.0);
            assertTrue(bar.getTrail() >= bar.getValue());
        }
        assertEquals(0.0, bar.getTrail(), 1e-9);
        bar.update(Double.NaN, Double.NaN);
        bar.update(-1.0, 0.5);
        assertTrue(bar.getValue() >= 0.0 && bar.getValue() <= 1.0);
    }

    @Test
    public void resetForgetsEverything() {
        TrailBar bar = new TrailBar();
        bar.update(0.05, 1.0);
        bar.update(0.05, 0.3);
        bar.reset();
        bar.update(0.05, 0.3);
        assertEquals(0.3, bar.getValue(), 1e-9);
        assertEquals(0.3, bar.getTrail(), 1e-9);
    }
}
