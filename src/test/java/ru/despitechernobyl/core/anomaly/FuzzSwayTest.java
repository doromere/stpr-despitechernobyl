package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FuzzSwayTest {

    private static final long SEED = 24680L;
    private static final double FRAME = 1.0 / 60.0;

    @Test
    public void topStaysPutAndFreeEndSwingsTheMost() {
        double[] d = new double[2];
        double endMax = 0.0;
        double midMax = 0.0;
        for (double t = 0.0; t < 60.0; t += 0.05) {
            FuzzSway.offset(d, SEED, t, 0.0, 5.0);
            assertEquals("pinned to the ceiling", 0.0, Math.hypot(d[0], d[1]), 1e-12);
            FuzzSway.flutter(d, t, 0.7, -0.3, 0.0, 5.0);
            assertEquals("fibres pinned too", 0.0, Math.hypot(d[0], d[1]), 1e-12);
            FuzzSway.offset(d, SEED, t, 0.5, 5.0);
            midMax = Math.max(midMax, Math.hypot(d[0], d[1]));
            FuzzSway.offset(d, SEED, t, 1.0, 5.0);
            endMax = Math.max(endMax, Math.hypot(d[0], d[1]));
        }
        assertTrue("the free end swings more than the middle: " + midMax + " vs " + endMax, endMax > midMax * 2.0);
    }

    @Test
    public void swayIsSubtleAndScalesWithTheLength() {
        double[] d = new double[2];
        double max5 = 0.0;
        double max2 = 0.0;
        for (double t = 0.0; t < 120.0; t += 0.05) {
            FuzzSway.offset(d, SEED, t, 1.0, 5.0);
            max5 = Math.max(max5, Math.hypot(d[0], d[1]));
            FuzzSway.offset(d, SEED, t, 1.0, 2.0);
            max2 = Math.max(max2, Math.hypot(d[0], d[1]));
        }
        assertTrue("barely noticeable: " + max5, max5 <= 0.15 * 1.4 + 1e-9);
        assertTrue("but it does move: " + max5, max5 > 0.10);
        assertEquals("amplitude is proportional to the length", 0.4, max2 / max5, 0.05);
        assertEquals(0.15, FuzzSway.amplitude(5.0), 1e-12);
    }

    @Test
    public void swayIsSlowAndSmoothWithoutJumps() {
        double[] d = new double[2];
        double[] prev = new double[2];
        FuzzSway.offset(prev, SEED, 0.0, 1.0, 6.0);
        double maxStep = 0.0;
        for (double t = FRAME; t < 60.0; t += FRAME) {
            FuzzSway.offset(d, SEED, t, 1.0, 6.0);
            maxStep = Math.max(maxStep, Math.hypot(d[0] - prev[0], d[1] - prev[1]));
            prev[0] = d[0];
            prev[1] = d[1];
        }
        assertTrue("per frame step " + maxStep, maxStep < 0.004); // меньше 4 мм за кадр: колыхание плавное
        double[] f = new double[2];
        double[] fp = new double[2];
        FuzzSway.flutter(fp, 0.0, 0.4, 0.2, 1.0, 6.0);
        for (double t = FRAME; t < 30.0; t += FRAME) {
            FuzzSway.flutter(f, t, 0.4, 0.2, 1.0, 6.0);
            assertTrue("flutter jump", Math.hypot(f[0] - fp[0], f[1] - fp[1]) < 0.002);
            fp[0] = f[0];
            fp[1] = f[1];
        }
    }

    @Test
    public void flutterIsTinyAndDifferentFromPlaceToPlace() {
        double[] a = new double[2];
        double[] b = new double[2];
        double max = 0.0;
        int different = 0;
        for (double t = 0.0; t < 20.0; t += 0.1) {
            FuzzSway.flutter(a, t, 0.3, 0.1, 1.0, 5.0);
            FuzzSway.flutter(b, t, -0.8, 0.6, 1.0, 5.0);
            max = Math.max(max, Math.max(Math.hypot(a[0], a[1]), Math.hypot(b[0], b[1])));
            if (Math.hypot(a[0] - b[0], a[1] - b[1]) > 0.005) {
                different++;
            }
        }
        assertTrue("flutter is tiny: " + max, max <= FuzzSway.FLUTTER_PER_BLOCK * 5.0 * 1.5 + 1e-9);
        assertTrue("neighbouring places do not move in step", different > 100);
    }

    @Test
    public void everyColumnSwaysInItsOwnDirectionAndDeterministically() {
        double[] a = new double[2];
        double[] b = new double[2];
        FuzzSway.drive(a, SEED, 3.3);
        FuzzSway.drive(b, SEED, 3.3);
        assertEquals(a[0], b[0], 0.0);
        assertEquals(a[1], b[1], 0.0);
        int differentDirections = 0;
        for (long s = 1; s <= 20; s++) {
            FuzzSway.drive(a, s, 3.3);
            FuzzSway.drive(b, s + 1000, 3.3);
            if (Math.hypot(a[0] - b[0], a[1] - b[1]) > 0.1) {
                differentDirections++;
            }
        }
        assertTrue(differentDirections > 12);
        assertEquals(0.0, FuzzSway.bend(0.0), 0.0);
        assertEquals(1.0, FuzzSway.bend(1.0), 1e-12);
        assertTrue(FuzzSway.bend(0.5) < 0.5);
    }
}
