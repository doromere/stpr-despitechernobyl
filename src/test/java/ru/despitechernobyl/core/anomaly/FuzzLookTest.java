package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FuzzLookTest {

    private static final long SEED = 55555L;
    private static final double FRAME = 1.0 / 60.0;

    @Test
    public void biggerColumnsGetMoreStrandsAndFlakesUpToALimit() {
        assertTrue(FuzzLook.strandCount(1) < FuzzLook.strandCount(3));
        assertEquals(FuzzLook.MAX_STRANDS, FuzzLook.strandCount(8));
        assertEquals(FuzzLook.MAX_FLAKES, FuzzLook.flakeCount(8));
        assertTrue(FuzzLook.strandCount(1) >= 30 && FuzzLook.flakeCount(1) >= 12);
    }

    @Test
    public void strandsAreInsideTheColumnAndWithinTheirRanges() {
        FuzzLook.Strand s = new FuzzLook.Strand();
        int[] variants = new int[FuzzLook.VARIANTS];
        for (int radius = 1; radius <= 8; radius++) {
            for (int i = 0; i < FuzzLook.MAX_STRANDS; i++) {
                FuzzLook.strand(s, SEED + radius, i, radius);
                assertTrue(Math.hypot(s.x, s.z) <= radius * 0.95 + 1e-9);
                assertTrue(s.width > 0.5 && s.width < 2.0);
                assertTrue(s.length >= 0.8 && s.length <= 1.0);
                assertTrue(s.alpha >= 0.20 && s.alpha <= 0.34);
                assertTrue(s.tint >= 0.72 && s.tint <= 1.0);
                assertTrue(s.variant >= 0 && s.variant < FuzzLook.VARIANTS);
                assertTrue(s.amplitude > 0.05 && s.amplitude < 0.23);
                variants[s.variant]++;
            }
        }
        for (int v : variants) {
            assertTrue("every texture variant is used", v > 20);
        }
    }

    @Test
    public void strandIsPinnedAtTheTopAndSwaysSmoothlyWithinItsAmplitude() {
        FuzzLook.Strand s = new FuzzLook.Strand();
        double[] d = new double[2];
        double[] prev = new double[2];
        for (int i = 0; i < FuzzLook.MAX_STRANDS; i++) {
            FuzzLook.strand(s, SEED, i, 2);
            for (double t = 0.0; t < 40.0; t += 0.5) {
                FuzzLook.sway(d, s, t, 0.0);
                assertEquals("pinned at the ceiling", 0.0, Math.hypot(d[0], d[1]), 1e-12);
            }
            for (double h : new double[] {0.5, 1.0}) {
                FuzzLook.sway(prev, s, 0.0, h);
                for (double t = FRAME; t < 30.0; t += FRAME) {
                    FuzzLook.sway(d, s, t, h);
                    assertTrue("sway amplitude", Math.hypot(d[0], d[1]) <= 1.95 * s.amplitude);
                    assertTrue("sway jump " + Math.hypot(d[0] - prev[0], d[1] - prev[1]), Math.hypot(d[0] - prev[0], d[1] - prev[1]) < 0.01);
                    prev[0] = d[0];
                    prev[1] = d[1];
                }
            }
        }
    }

    @Test
    public void swayGrowsAlongTheStrand() {
        FuzzLook.Strand s = new FuzzLook.Strand();
        FuzzLook.strand(s, SEED, 3, 2);
        double[] d = new double[2];
        double mid = 0.0;
        double end = 0.0;
        for (double t = 0.0; t < 60.0; t += 0.1) {
            FuzzLook.sway(d, s, t, 0.5);
            mid = Math.max(mid, Math.hypot(d[0], d[1]));
            FuzzLook.sway(d, s, t, 1.0);
            end = Math.max(end, Math.hypot(d[0], d[1]));
        }
        assertTrue("the free end swings more: " + mid + " vs " + end, end > mid * 1.5);
    }

    @Test
    public void strandOpacityAndWidthTaperToTheFreeEnd() {
        assertEquals(0.25, FuzzLook.lengthAlpha(0.0), 1e-9); // у потолка слабая: нет прямого края спрайта
        assertEquals(1.0, FuzzLook.lengthAlpha(0.12), 1e-9);
        assertEquals(1.0, FuzzLook.lengthAlpha(0.70), 1e-9);
        assertEquals(0.0, FuzzLook.lengthAlpha(1.0), 1e-9);
        double prev = FuzzLook.lengthAlpha(0.0);
        for (double h = 0.0; h <= 0.12; h += 0.005) { // нарастает у потолка
            double a = FuzzLook.lengthAlpha(h);
            assertTrue(a >= prev - 1e-12);
            prev = a;
        }
        prev = 1.0;
        for (double h = 0.70; h <= 1.0; h += 0.01) { // и плавно сходит к концу
            double a = FuzzLook.lengthAlpha(h);
            assertTrue(a <= prev + 1e-12);
            prev = a;
        }
        for (double h = 0.0; h <= 1.0; h += 0.01) {
            assertTrue(FuzzLook.widthAt(h) <= 1.0 && FuzzLook.widthAt(h) >= 0.55 - 1e-9);
        }
        FuzzLook.Strand s = new FuzzLook.Strand();
        FuzzLook.strand(s, SEED, 1, 1);
        for (double t = 0; t < 100; t += 0.5) {
            double b = FuzzLook.breath(s, t);
            assertTrue(b >= 0.76 - 1e-9 && b <= 1.0 + 1e-9);
        }
    }

    @Test
    public void strandsVanishWhenTheCameraIsRightInsideThem() {
        assertEquals(0.0, FuzzLook.cameraFade(0.0), 0.0);
        assertEquals(0.0, FuzzLook.cameraFade(0.3), 1e-9);
        assertEquals(1.0, FuzzLook.cameraFade(1.2), 1e-9);
        assertEquals(1.0, FuzzLook.cameraFade(30.0), 0.0);
        // вблизи пряди тонкие как нити, издалека обычной ширины, без скачков
        assertEquals(0.30, FuzzLook.closeWidth(0.0), 1e-9);
        assertEquals(1.0, FuzzLook.closeWidth(2.5), 1e-9);
        assertEquals(1.0, FuzzLook.closeWidth(50.0), 0.0);
        double prev = FuzzLook.closeWidth(0.0);
        for (double d = 0.0; d <= 3.0; d += 0.01) {
            double w = FuzzLook.closeWidth(d);
            assertTrue(w >= prev - 1e-12 && w - prev < 0.05);
            prev = w;
        }
    }

    @Test
    public void flakesFallAlongTheColumnAndNeverPopInOrOut() {
        FuzzLook.Flake f = new FuzzLook.Flake();
        double length = 5.0;
        int seen = 0;
        for (int i = 0; i < FuzzLook.MAX_FLAKES; i++) {
            boolean had = false;
            double px = 0;
            double pz = 0;
            double pd = 0;
            double pa = 0;
            for (double t = 0.0; t < 80.0; t += FRAME) {
                boolean vis = FuzzLook.flake(f, SEED, i, t, 2, length, 1.0);
                if (vis) {
                    seen++;
                    assertTrue(f.alpha > 0.0 && f.alpha <= 0.46);
                    assertTrue(f.depth >= 0.1 && f.depth <= length + 0.3);
                    assertTrue(Math.hypot(f.x, f.z) <= 2 * 1.25 + 0.2);
                    assertTrue(f.size >= 0.045 && f.size <= 0.105);
                    assertTrue(f.rotation >= 0.0 && f.rotation < 360.0);
                    if (had && Math.abs(f.depth - pd) < 1.0) { // не новая жизнь
                        assertTrue("x jump", Math.abs(f.x - px) < 0.05);
                        assertTrue("z jump", Math.abs(f.z - pz) < 0.05);
                        assertTrue("depth jump", Math.abs(f.depth - pd) < 0.05);
                        assertTrue("alpha jump " + Math.abs(f.alpha - pa), Math.abs(f.alpha - pa) < 0.03);
                    }
                    px = f.x;
                    pz = f.z;
                    pd = f.depth;
                    pa = f.alpha;
                } else if (had) {
                    assertTrue("flake vanishes while visible: " + pa, pa < 0.02);
                }
                if (vis && !had && t > 0.0) {
                    assertTrue("flake appears while visible: " + f.alpha, f.alpha < 0.02);
                }
                had = vis;
            }
        }
        assertTrue("flakes exist: " + seen, seen > 3000);
    }

    @Test
    public void flakeLevelScalesTheAlphaAndZeroHidesThem() {
        FuzzLook.Flake a = new FuzzLook.Flake();
        FuzzLook.Flake b = new FuzzLook.Flake();
        for (int i = 0; i < FuzzLook.MAX_FLAKES; i++) {
            assertTrue(!FuzzLook.flake(a, SEED, i, 21.7, 1, 4.0, 0.0));
            if (FuzzLook.flake(a, SEED, i, 21.7, 1, 4.0, 1.0) && FuzzLook.flake(b, SEED, i, 21.7, 1, 4.0, 0.5)) {
                assertEquals(a.alpha * 0.5, b.alpha, 1e-9);
                assertEquals(a.x, b.x, 0.0);
            }
        }
    }

    @Test
    public void flareFollowsTouchesAndGoesBackWithoutJumps() {
        assertEquals(0.0, FuzzLook.flareTarget(-1.0), 0.0);
        assertEquals(1.0, FuzzLook.flareTarget(0.1), 0.0);
        assertEquals(0.0, FuzzLook.flareTarget(0.7), 0.0);
        double level = 0.0;
        double prev = 0.0;
        for (double t = 0.0; t < 1.0; t += FRAME) { // касаются секунду: вспышка вырастает за долю секунды
            level = FuzzLook.approach(level, 1.0, FRAME);
            assertTrue(level >= prev && level - prev < 0.14);
            prev = level;
        }
        assertEquals(1.0, level, 1e-9);
        for (double t = 0.0; t < 2.0; t += FRAME) { // потом гаснет примерно за секунду
            level = FuzzLook.approach(level, 0.0, FRAME);
            assertTrue(prev - level < 0.02 && level <= prev);
            prev = level;
        }
        assertEquals(0.0, level, 1e-9);
        assertEquals(0.4, FuzzLook.approach(0.4, 0.4, 0.5), 0.0);
    }

    @Test
    public void brightnessAndTintStayInTheDesignedRanges() {
        assertEquals(0.42, FuzzLook.brightness(0, 0.0), 1e-9);
        assertEquals(1.0, FuzzLook.brightness(15, 0.0), 1e-9);
        assertTrue(FuzzLook.brightness(8, 0.0) > FuzzLook.brightness(3, 0.0));
        assertTrue(FuzzLook.brightness(15, 1.0) <= 1.2 + 1e-9);
        assertEquals(0.50, FuzzLook.modelBrightness(0, 0.0), 1e-9);
        assertEquals(1.0, FuzzLook.modelBrightness(15, 0.0), 1e-9);
        assertTrue(FuzzLook.modelBrightness(15, 1.0) <= 1.1 + 1e-9 && FuzzLook.modelBrightness(7, 0.0) > FuzzLook.modelBrightness(2, 0.0));
        assertEquals(1.0, FuzzLook.shiver(0.0), 0.0);
        assertEquals(2.2, FuzzLook.shiver(1.0), 1e-9);
        double[] c = new double[3];
        FuzzLook.tint(c, 0.0);
        assertTrue(Math.abs(c[0] - c[1]) < 0.02 && c[0] > c[2]); // бледно-серый, слегка тёплый
        double[] hot = new double[3];
        FuzzLook.tint(hot, 1.0);
        assertTrue(hot[0] > c[0] && hot[1] < c[1] && hot[2] < c[2] && hot[2] > 0.7); // едва теплеет, не краснеет
    }
}
