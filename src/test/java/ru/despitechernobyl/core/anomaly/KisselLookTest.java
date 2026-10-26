package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KisselLookTest {

    private static final long SEED = 31337L;
    private static final double FRAME = 1.0 / 60.0;

    @Test
    public void stirRisesAtOnceAndSettlesSlowly() {
        assertEquals(0.0, KisselLook.stir(-1.0), 0.0);
        assertEquals(1.0, KisselLook.stir(0.0), 1e-9);
        assertEquals(0.0, KisselLook.stir(KisselLook.STIR_FALL_SECONDS), 1e-9);
        double prev = 1.0;
        for (double t = 0.0; t <= 3.0; t += FRAME) {
            double s = KisselLook.stir(t);
            assertTrue(s <= prev + 1e-12 && s >= 0.0);
            assertTrue("jump", prev - s < 0.03);
            prev = s;
        }
        assertEquals(0.0, KisselLook.stirRise(0.0), 1e-9);
        assertEquals(1.0, KisselLook.stirRise(KisselLook.STIR_RISE_SECONDS), 1e-9);
    }

    @Test
    public void glowBreathesQuietlyAndBrightensWhenStirred() {
        double min = 9;
        double max = 0;
        double prev = KisselLook.glow(0.0, SEED, 0.0);
        for (double t = 0.0; t < 30.0; t += FRAME) {
            double g = KisselLook.glow(t, SEED, 0.0);
            min = Math.min(min, g);
            max = Math.max(max, g);
            assertTrue("glow jump " + Math.abs(g - prev), Math.abs(g - prev) < 0.01);
            prev = g;
        }
        assertTrue("min " + min, min > 0.78);
        assertTrue("max " + max, max < 1.02);
        assertTrue(KisselLook.glow(5.0, SEED, 1.0) > KisselLook.glow(5.0, SEED, 0.0) * 1.25);
    }

    @Test
    public void bubblesGrowBurstAndNeverPopInOrOut() {
        KisselLook.Bubble b = new KisselLook.Bubble();
        int seen = 0;
        for (int i = 0; i < KisselLook.BUBBLES; i++) {
            boolean had = false;
            double px = 0, pz = 0, ps = 0, pp = 0;
            for (double t = 0.0; t < 60.0; t += FRAME) {
                boolean vis = KisselLook.bubble(b, SEED, i, t);
                if (vis) {
                    seen++;
                    assertTrue(b.size >= 0.0 && b.size < 0.30);
                    assertTrue(b.age >= 0.0 && b.age <= 1.0);
                    assertTrue(b.pop >= 0.0 && b.pop <= 1.0 + 1e-9);
                    assertTrue(Math.hypot(b.x, b.z) < 0.9);
                    if (!had) {
                        if (t > 0.0) { // в самый первый момент пузырь может уже жить
                            assertTrue("appears with size " + b.size, b.size < 0.01);
                        }
                    } else if (b.age > 0.0 && Math.abs(b.x - px) < 0.2) {
                        assertTrue("size jump " + Math.abs(b.size - ps), Math.abs(b.size - ps) < 0.02);
                        assertTrue("pop jump " + Math.abs(b.pop - pp), Math.abs(b.pop - pp) < 0.15);
                    }
                    px = b.x;
                    pz = b.z;
                    ps = b.size;
                    pp = b.pop;
                } else if (had) {
                    assertTrue("vanishes with size " + ps, ps < 0.01);
                }
                had = vis;
            }
        }
        assertTrue("there must be bubbles: " + seen, seen > 1000);
    }

    @Test
    public void stirredPuddleBubblesFasterAndIsDeterministic() {
        assertEquals(1.0, KisselLook.bubbleSpeed(0.0), 1e-9);
        assertTrue(KisselLook.bubbleSpeed(1.0) > 2.0);
        KisselLook.Bubble a = new KisselLook.Bubble();
        KisselLook.Bubble b = new KisselLook.Bubble();
        for (int i = 0; i < KisselLook.BUBBLES; i++) {
            boolean va = KisselLook.bubble(a, SEED, i, 12.345);
            boolean vb = KisselLook.bubble(b, SEED, i, 12.345);
            assertEquals(va, vb);
            if (va) {
                assertEquals(a.x, b.x, 0.0);
                assertEquals(a.size, b.size, 0.0);
            }
        }
    }

    @Test
    public void colorsDiffer() {
        double[] g = KisselLook.glowColor(false);
        double[] c = KisselLook.glowColor(true);
        assertTrue(g[0] > c[0] && c[2] > g[2]);
    }
}
