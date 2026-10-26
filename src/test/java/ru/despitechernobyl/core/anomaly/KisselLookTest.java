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
    public void glowBreathesAlmostUnnoticeablyAndBrightensOnlySlightlyWhenStirred() {
        double min = 9;
        double max = 0;
        double prev = KisselLook.glow(0.0, SEED, 0.0);
        for (double t = 0.0; t < 40.0; t += FRAME) {
            double g = KisselLook.glow(t, SEED, 0.0);
            min = Math.min(min, g);
            max = Math.max(max, g);
            assertTrue("glow jump " + Math.abs(g - prev), Math.abs(g - prev) < 0.005);
            prev = g;
        }
        assertTrue("min " + min, min > 0.91);
        assertTrue("max " + max, max < 1.01);
        double calm = KisselLook.glow(5.0, SEED, 0.0);
        double stirred = KisselLook.glow(5.0, SEED, 1.0);
        assertTrue(stirred > calm && stirred < calm * 1.1);
    }

    @Test
    public void paletteIsDarkAndSaturatedLikeTheReferenceNotNeon() {
        for (boolean cyan : new boolean[] {false, true}) {
            double[][] p = KisselLook.palette(cyan);
            double lastLuma = 9.0;
            for (double[] c : p) {
                double max = Math.max(c[0], Math.max(c[1], c[2]));
                assertTrue("not neon: " + max, max <= 0.70);
                double luma = 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2];
                assertTrue("bright, middle, dark go in order", luma < lastLuma);
                lastLuma = luma;
            }
        }
        double[] bright = KisselLook.palette(false)[0];
        assertTrue("yellow: red and green nearly equal, almost no blue", bright[0] > 0.5 && bright[1] > 0.5 && bright[2] < 0.1);
        double[] cyanBright = KisselLook.palette(true)[0];
        assertTrue("cyan: almost no red", cyanBright[0] < 0.1 && cyanBright[1] > 0.4 && cyanBright[2] > 0.4);
    }

    @Test
    public void bubblesSwellBurstAndNeverPopInOrOut() {
        KisselLook.Bubble b = new KisselLook.Bubble();
        int seen = 0;
        int rings = 0;
        for (int i = 0; i < KisselLook.BUBBLES; i++) {
            boolean had = false;
            double ps = 0;
            double pr = 0;
            double pa = 0;
            double px = 0;
            for (double t = 0.0; t < 90.0; t += FRAME) {
                boolean vis = KisselLook.bubble(b, SEED, i, t);
                if (vis) {
                    seen++;
                    assertTrue(b.size >= 0.0 && b.size < 0.18);
                    assertTrue(b.age >= 0.0 && b.age <= 1.0);
                    assertTrue(b.ring >= 0.0 && b.ring < 0.60);
                    assertTrue(b.ringAlpha >= 0.0 && b.ringAlpha <= 1.0);
                    assertTrue(Math.hypot(b.x, b.z) <= 0.81);
                    if (b.ringAlpha > 0.05) {
                        rings++;
                    }
                    if (!had) {
                        if (t > 0.0) { // в самый первый момент пузырь может уже жить
                            assertTrue("appears with size " + b.size, b.size < 0.005);
                        }
                    } else if (Math.abs(b.x - px) < 0.2) { // не новый круг жизни
                        assertTrue("size jump " + Math.abs(b.size - ps), Math.abs(b.size - ps) < 0.03);
                        if (pr > 0.0 && b.ring > 0.0) { // кольцо появляется невидимым (прозрачность 0), его радиус при этом задаётся сразу
                            assertTrue("ring jump " + Math.abs(b.ring - pr), Math.abs(b.ring - pr) < 0.03);
                        } else {
                            assertTrue("ring appears visible: " + b.ringAlpha, b.ringAlpha < 0.1 && pa < 0.1);
                        }
                        assertTrue("ring alpha jump " + Math.abs(b.ringAlpha - pa), Math.abs(b.ringAlpha - pa) < 0.35);
                    }
                    ps = b.size;
                    pr = b.ring;
                    pa = b.ringAlpha;
                    px = b.x;
                } else if (had) {
                    assertTrue("vanishes with size " + ps, ps < 0.005);
                    assertTrue("vanishes with ring alpha " + pa, pa < 0.1);
                }
                had = vis;
            }
        }
        assertTrue("there must be bubbles: " + seen, seen > 1000);
        assertTrue("and ripples after bursting: " + rings, rings > 100);
    }

    @Test
    public void bubblesAreRareAndSmall() {
        KisselLook.Bubble b = new KisselLook.Bubble();
        int visible = 0;
        int total = 0;
        double maxSize = 0.0;
        for (double t = 0.0; t < 120.0; t += 0.5) {
            for (int i = 0; i < KisselLook.BUBBLES; i++) {
                total++;
                if (KisselLook.bubble(b, SEED, i, t)) {
                    visible++;
                    maxSize = Math.max(maxSize, b.size);
                }
            }
        }
        double share = visible / (double) total;
        assertTrue("share " + share, share > 0.3 && share < 0.7);
        assertTrue("blisters are centimetres, not decimetres: " + maxSize, maxSize < 0.18);
    }

    @Test
    public void stirredPuddleBoilsFasterAndIsDeterministic() {
        assertEquals(1.0, KisselLook.bubbleSpeed(0.0), 1e-9);
        assertTrue(KisselLook.bubbleSpeed(1.0) > 1.8);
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
}
