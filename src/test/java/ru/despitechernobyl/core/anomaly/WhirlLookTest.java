package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WhirlLookTest {

    private static final double FRAME = 1.0 / 60.0;

    @Test
    public void domeBreathesInIdleAndStaysVisible() {
        double prev = WhirlLook.dome(-1.0, -1.0, 0.0);
        for (double time = FRAME; time < 30.0; time += FRAME) {
            double d = WhirlLook.dome(-1.0, -1.0, time);
            assertTrue(d > 0.75 && d < 0.95);
            assertTrue(Math.abs(d - prev) < 0.01);
            prev = d;
        }
    }

    @Test
    public void spinningMakesTheDomeBrighterAndSwirlStronger() {
        assertTrue(WhirlLook.dome(2.0, -1.0, 5.0) > WhirlLook.dome(-1.0, -1.0, 5.0));
        assertTrue(WhirlLook.swirl(3.0, -1.0, 5.0) > 0.85);
        assertTrue(WhirlLook.swirl(-1.0, -1.0, 5.0) < 0.45);
    }

    @Test
    public void throwKillsTheDomeAlmostAtOnceAndItComesBackSlowly() {
        double during = WhirlLook.dome(5.5, -1.0, 100.0);
        assertTrue(WhirlLook.dome(5.5, 0.3, 100.3) < 0.2);
        assertTrue(WhirlLook.dome(5.5, 2.0, 102.0) < WhirlLook.dome(5.5, 4.5, 104.5));
        assertEquals(WhirlLook.dome(-1.0, -1.0, 110.0), WhirlLook.dome(5.5, WhirlLook.RECOVER_SECONDS + 0.6, 110.0), 1e-9);
        assertTrue(during > 0.8);
    }

    @Test
    public void everythingIsContinuousAcrossSpinThrowAndRecovery() {
        double start = 50.0; // часы в момент начала кручения
        double spin = 5.5;
        double pd = WhirlLook.dome(0.0, -1.0, start);
        double pr = WhirlLook.rim(0.0, -1.0, start);
        double ps = WhirlLook.swirl(0.0, -1.0, start);
        double pl = 0.0;
        double pa = 0.0;
        for (double e = FRAME; e < spin + 8.0; e += FRAME) {
            double time = start + e;
            double s = e;
            double t = e < spin ? -1.0 : e - spin;
            double d = WhirlLook.dome(s, t, time);
            double r = WhirlLook.rim(s, t, time);
            double w = WhirlLook.swirl(s, t, time);
            double l = WhirlLook.flashLight(Math.max(t, 0.0));
            double a = WhirlLook.flashAlpha(Math.max(t, 0.0));
            assertTrue(d >= 0.0 && d <= 1.0 && r >= 0.0 && r <= 1.0 && w >= 0.3 && w <= 0.91);
            assertTrue("dome jump at " + e, Math.abs(d - pd) < 0.16); // бросок: купол падает за 0.15 с, до 0.15 за кадр
            assertTrue("rim jump at " + e, Math.abs(r - pr) < 0.15);
            assertTrue("swirl jump at " + e, Math.abs(w - ps) < 0.06);
            assertTrue("flash light jump at " + e, Math.abs(l - pl) < 0.6);
            assertTrue("flash jump at " + e, Math.abs(a - pa) < 0.7); // вспышка мгновенная: за 2-3 кадра
            pd = d;
            pr = r;
            ps = w;
            pl = l;
            pa = a;
        }
    }

    @Test
    public void flashFlaresAtOnceThenSwellsAndFades() {
        assertEquals(0.0, WhirlLook.flashAlpha(-0.1), 0.0);
        assertEquals(0.0, WhirlLook.flashRadius(0.0), 0.0);
        assertTrue(WhirlLook.flashAlpha(0.1) > 0.99);
        assertTrue(WhirlLook.flashAlpha(0.6) < WhirlLook.flashAlpha(0.3));
        assertEquals(0.0, WhirlLook.flashAlpha(WhirlLook.FLASH_SECONDS), 0.0);
        double prev = 0.0;
        for (double t = FRAME; t < 1.0; t += FRAME) {
            double r = WhirlLook.flashRadius(t);
            assertTrue(r >= prev - 1e-12 && r - prev < 0.12 && r <= 1.1 + 1e-9);
            prev = r;
        }
        assertTrue(WhirlLook.flashRadius(0.1) > 0.5); // быстро раздувается
        assertEquals(0.0, WhirlLook.flashLight(0.7), 0.0);
    }

    @Test
    public void specksFlyOutRestOnTheGroundAndVanish() {
        WhirlLook.Speck s = new WhirlLook.Speck();
        for (int i = 0; i < WhirlLook.SPECKS; i++) {
            assertFalse(WhirlLook.speck(s, 7L, i, -0.1));
            assertFalse(WhirlLook.speck(s, 7L, i, WhirlLook.SPECK_SECONDS));
            boolean seen = false;
            double pr = 0.0;
            for (double t = FRAME; t < WhirlLook.SPECK_SECONDS; t += FRAME) {
                if (WhirlLook.speck(s, 7L, i, t)) {
                    seen = true;
                    double reach = Math.hypot(s.x, s.z);
                    assertTrue(reach >= pr - 1e-9 && reach - pr < 0.2); // летит наружу без скачков
                    assertTrue(s.y >= 0.03 && s.y < 6.0 && s.alpha >= 0.0 && s.alpha <= 1.0 && s.size > 0.0);
                    pr = reach;
                }
            }
            assertTrue(seen);
        }
    }
}
