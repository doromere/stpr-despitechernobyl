package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KisselCloudTest {

    private static final long SEED = 4242L;
    private static final double FRAME = 1.0 / 30.0;

    @Test
    public void cloudsAppearRarelyAboutEvery20To40SecondsAndNeverOverlap() {
        KisselCloud.Cloud c = new KisselCloud.Cloud();
        double lastStart = -1.0;
        long lastSlot = Long.MIN_VALUE;
        int starts = 0;
        double minGap = 1e9;
        double maxGap = 0;
        double activeTime = 0;
        for (double t = 0.0; t < 3000.0; t += 0.1) {
            if (KisselCloud.cloud(c, SEED, t)) {
                activeTime += 0.1;
                if (c.slot != lastSlot) {
                    double start = t - c.age;
                    if (lastStart >= 0.0) {
                        minGap = Math.min(minGap, start - lastStart);
                        maxGap = Math.max(maxGap, start - lastStart);
                    }
                    lastStart = start;
                    lastSlot = c.slot;
                    starts++;
                }
                assertTrue(c.life >= 9.0 && c.life <= 11.0 && c.progress >= 0.0 && c.progress < 1.0);
                assertTrue(Math.hypot(c.x, c.z) <= 0.56);
                assertTrue(Math.hypot(c.windX, c.windZ) <= 0.23);
            }
        }
        assertTrue("clouds happen: " + starts, starts > 80);
        assertTrue("gap at least ~19 s: " + minGap, minGap >= 19.0);
        assertTrue("gap at most ~41 s: " + maxGap, maxGap <= 41.0);
        assertTrue("clouds are a minority of the time: " + activeTime / 3000.0, activeTime / 3000.0 < 0.5);
    }

    @Test
    public void puffsFadeInAndOutWithoutPoppingAndStayLowAndFaint() {
        KisselCloud.Cloud c = new KisselCloud.Cloud();
        KisselCloud.Puff p = new KisselCloud.Puff();
        for (int i = 0; i < KisselCloud.PUFFS; i++) {
            boolean had = false;
            double py = 0;
            double ph = 0;
            double pa = 0;
            double px = 0;
            for (double t = 0.0; t < 200.0; t += FRAME) {
                if (!KisselCloud.cloud(c, SEED, t)) {
                    assertTrue("cloud ends while a puff is visible", !had || pa < 0.02);
                    had = false;
                    continue;
                }
                boolean vis = KisselCloud.puff(p, c, i, 2);
                if (vis) {
                    assertTrue(p.alpha > 0.0 && p.alpha <= 0.32);
                    assertTrue(p.y >= 0.25 && p.y < 4.0);
                    assertTrue(p.half > 0.1 && p.half < 3.0);
                    assertTrue(p.frame >= 0 && p.frame < KisselCloud.FRAMES);
                    assertTrue(p.shade >= 0.75 && p.shade <= 1.0);
                    if (!had) {
                        assertTrue("puff appears invisible: " + p.alpha, p.alpha < 0.02);
                    } else {
                        assertTrue("alpha jump " + Math.abs(p.alpha - pa), Math.abs(p.alpha - pa) < 0.02);
                        assertTrue("rise jump", Math.abs(p.y - py) < 0.05);
                        assertTrue("size jump", Math.abs(p.half - ph) < 0.05);
                        assertTrue("drift jump", Math.abs(p.x - px) < 0.05);
                    }
                    py = p.y;
                    ph = p.half;
                    pa = p.alpha;
                    px = p.x;
                } else if (had) {
                    assertTrue("puff vanishes while visible: " + pa, pa < 0.02);
                }
                had = vis;
            }
        }
    }

    @Test
    public void biggerPuddlesMakeBiggerCloudsAndEverythingIsDeterministic() {
        KisselCloud.Cloud c = new KisselCloud.Cloud();
        double t = 0;
        while (!KisselCloud.cloud(c, SEED, t)) {
            t += 0.5;
        }
        t += 5.0;
        assertTrue(KisselCloud.cloud(c, SEED, t));
        KisselCloud.Puff a = new KisselCloud.Puff();
        KisselCloud.Puff b = new KisselCloud.Puff();
        double small = 0;
        double big = 0;
        for (int i = 0; i < KisselCloud.PUFFS; i++) {
            if (KisselCloud.puff(a, c, i, 1)) {
                small += a.half;
            }
            if (KisselCloud.puff(b, c, i, 5)) {
                big += b.half;
            }
        }
        assertTrue("bigger puddle, bigger cloud: " + small + " vs " + big, big > small * 1.3);
        KisselCloud.Puff x = new KisselCloud.Puff();
        KisselCloud.Puff y = new KisselCloud.Puff();
        for (int i = 0; i < KisselCloud.PUFFS; i++) {
            assertEquals(KisselCloud.puff(x, c, i, 2), KisselCloud.puff(y, c, i, 2));
            assertEquals(x.alpha, y.alpha, 0.0);
        }
    }

    @Test
    public void brightnessFollowsWorldLightWithoutGlowing() {
        assertEquals(1.0, KisselCloud.brightness(15), 1e-9);
        assertEquals(0.18, KisselCloud.brightness(0), 1e-9);
        double prev = 0;
        for (int l = 0; l <= 15; l++) {
            assertTrue(KisselCloud.brightness(l) >= prev);
            prev = KisselCloud.brightness(l);
        }
    }
}
