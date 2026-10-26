package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KisselVapourTest {

    private static final long SEED = 987654L;
    private static final double FRAME = 1.0 / 60.0;

    @Test
    public void biggerPuddlesGetMoreVapourUpToALimit() {
        assertTrue(KisselVapour.count(1) < KisselVapour.count(3));
        assertEquals(KisselVapour.MAX_WISPS, KisselVapour.count(8));
        assertTrue(KisselVapour.count(1) >= 8);
    }

    @Test
    public void wispsStayLowFaintAndNearTheFilm() {
        KisselVapour.Wisp w = new KisselVapour.Wisp();
        int seen = 0;
        double top = 0.0;
        double maxAlpha = 0.0;
        for (int i = 0; i < KisselVapour.MAX_WISPS; i++) {
            for (double t = 0.0; t < 60.0; t += 0.1) {
                if (KisselVapour.wisp(w, SEED, i, t, 1.0)) {
                    seen++;
                    top = Math.max(top, w.y);
                    maxAlpha = Math.max(maxAlpha, w.alpha);
                    assertTrue(w.y >= 0.0 && w.halfWidth > 0.0 && w.halfWidth < 1.0);
                    assertTrue(w.frame >= 0 && w.frame < KisselVapour.FRAMES);
                    assertTrue(Math.hypot(w.x, w.z) < 1.1);
                }
            }
        }
        assertTrue("vapour exists", seen > 1000);
        assertTrue("it is a haze, not a column: " + top, top < 0.8);
        assertTrue("and it is faint: " + maxAlpha, maxAlpha < 0.32);
    }

    @Test
    public void wispsFadeInAndOutWithoutPopping() {
        KisselVapour.Wisp w = new KisselVapour.Wisp();
        for (int i = 0; i < KisselVapour.MAX_WISPS; i++) {
            boolean had = false;
            double pa = 0.0;
            double px = 0.0;
            double py = 0.0;
            for (double t = 0.0; t < 90.0; t += FRAME) {
                boolean vis = KisselVapour.wisp(w, SEED, i, t, 1.0);
                if (vis && had && Math.abs(w.x - px) < 0.3) { // не новая жизнь
                    assertTrue("alpha jump " + Math.abs(w.alpha - pa), Math.abs(w.alpha - pa) < 0.01);
                    assertTrue("rise jump " + Math.abs(w.y - py), Math.abs(w.y - py) < 0.02);
                }
                if (!vis && had) {
                    assertTrue("vanishes while still visible: " + pa, pa < 0.01);
                }
                if (vis && !had && t > 0.0) {
                    assertTrue("appears while already visible: " + w.alpha, w.alpha < 0.01);
                }
                had = vis;
                if (vis) {
                    pa = w.alpha;
                    px = w.x;
                    py = w.y;
                }
            }
        }
    }

    @Test
    public void levelScalesTheVapourAndZeroHidesIt() {
        KisselVapour.Wisp a = new KisselVapour.Wisp();
        KisselVapour.Wisp b = new KisselVapour.Wisp();
        for (int i = 0; i < KisselVapour.MAX_WISPS; i++) {
            assertFalse(KisselVapour.wisp(a, SEED, i, 33.3, 0.0));
            if (KisselVapour.wisp(a, SEED, i, 33.3, 1.0) && KisselVapour.wisp(b, SEED, i, 33.3, 0.5)) {
                assertEquals(a.alpha * 0.5, b.alpha, 1e-9);
                assertEquals(a.x, b.x, 0.0);
            }
        }
    }
}
