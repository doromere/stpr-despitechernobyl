package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FryLookTest {

    private static final double FRAME = 1.0 / 60.0;
    private static final double END = FryLook.ERUPT_SECONDS + FryLook.AFTERGLOW_SECONDS;

    @Test
    public void nothingBeforeTheEruption() {
        assertEquals(0.0, FryLook.height(-0.1), 0.0);
        assertEquals(0.0, FryLook.fireball(-0.1), 0.0);
        assertEquals(0.0, FryLook.jet(-0.1), 0.0);
        assertEquals(0.0, FryLook.light(-0.1), 0.0);
        assertEquals(0.0, FryLook.embers(-0.1), 0.0);
    }

    @Test
    public void columnShootsUpFastThenHoldsThenLiftsOffAndVanishes() {
        assertTrue("fast rise: " + FryLook.height(0.14), FryLook.height(0.14) >= 0.69);
        assertTrue(FryLook.height(0.5) >= 0.9);
        assertEquals(1.0, FryLook.height(1.1), 1e-9);
        assertEquals(0.0, FryLook.lift(1.0), 0.0);
        assertTrue(FryLook.lift(1.3) > 0.2 && FryLook.lift(1.3) < 0.8);
        assertEquals(1.0, FryLook.lift(FryLook.ERUPT_SECONDS), 1e-9);
        assertEquals(0.0, FryLook.jet(FryLook.ERUPT_SECONDS), 1e-9);
    }

    @Test
    public void fireballFlashesFirstThenSettles() {
        assertEquals(1.0, FryLook.fireball(0.2), 1e-9);
        assertTrue(FryLook.fireball(0.5) < FryLook.fireball(0.2));
        assertEquals(0.0, FryLook.fireball(0.75), 1e-9);
        assertEquals(1.0, FryLook.jet(0.6), 1e-9);
        // шар шире струи
        assertTrue(FryLook.widthFactor(0.3) > FryLook.widthFactor(1.0) * 2.0);
    }

    @Test
    public void lightAndEmbersFadeSlowlyAfterTheFlames() {
        assertTrue(FryLook.light(FryLook.ERUPT_SECONDS + 1.0) > 0.0);
        assertEquals(0.0, FryLook.light(END), 1e-9);
        assertEquals(1.0, FryLook.embers(1.0), 1e-9);
        assertTrue(FryLook.embers(FryLook.ERUPT_SECONDS + 2.0) > 0.0);
        assertTrue(FryLook.embers(FryLook.ERUPT_SECONDS + 2.0) < 1.0);
        assertEquals(0.0, FryLook.embers(END), 1e-9);
    }

    @Test
    public void allEnvelopesStayInRangeAndChangeSmoothlyFromFrameToFrame() {
        double pHeight = 0.0;
        double pLift = 0.0;
        double pBall = 0.0;
        double pJet = 0.0;
        double pLight = 0.0;
        double pEmbers = 0.0;
        double pWidth = FryLook.widthFactor(0.0);
        double pHeat = FryLook.heat(1.0, -1.0); // горению всегда предшествует полный разогрев
        for (double t = FRAME; t < END + 1.0; t += FRAME) {
            double h = FryLook.height(t);
            double l = FryLook.lift(t);
            double b = FryLook.fireball(t);
            double j = FryLook.jet(t);
            double li = FryLook.light(t);
            double e = FryLook.embers(t);
            double w = FryLook.widthFactor(t);
            double ht = FryLook.heat(0.0, t);
            assertTrue(h >= 0.0 && h <= 1.0 && l >= 0.0 && l <= 1.0 && b >= 0.0 && b <= 1.0 && j >= 0.0 && j <= 1.0);
            assertTrue(li >= 0.0 && li <= 1.0 && e >= 0.0 && e <= 1.0 && w > 0.0 && ht >= 0.3 && ht <= 2.3);
            assertTrue("height jump at t=" + t, Math.abs(h - pHeight) < 0.2);
            assertTrue("lift jump at t=" + t, Math.abs(l - pLift) < 0.1);
            assertTrue("fireball jump at t=" + t, Math.abs(b - pBall) < 0.42); // вспышка нарастает за 3-4 кадра, как в референсе
            assertTrue("jet jump at t=" + t, Math.abs(j - pJet) < 0.27); // нарастает за 0.1 с: крутизна 15 в секунду, 0.25 за кадр
            assertTrue("light jump at t=" + t, Math.abs(li - pLight) < 0.52); // вспышка света за 0.05 с: крутизна 30 в секунду, 0.5 за кадр
            assertTrue("embers jump at t=" + t, Math.abs(e - pEmbers) < 0.1);
            assertTrue("width jump at t=" + t, Math.abs(w - pWidth) < 0.1);
            assertTrue("heat jump at t=" + t, Math.abs(ht - pHeat) < 0.1);
            pHeight = h;
            pLift = l;
            pBall = b;
            pJet = j;
            pLight = li;
            pEmbers = e;
            pWidth = w;
            pHeat = ht;
        }
    }

    @Test
    public void heatIsContinuousAcrossChargeEruptionAndRecovery() {
        assertEquals(0.35, FryLook.heat(0.0, -1.0), 1e-9);
        double prev = FryLook.heat(0.0, -1.0);
        for (int i = 1; i <= 60; i++) {
            double h = FryLook.heat(i / 60.0, -1.0);
            assertTrue(h >= prev - 1e-12 && h - prev < 0.1);
            prev = h;
        }
        // стык разогрева и горения: оба 1.4
        assertEquals(FryLook.heat(1.0, -1.0), FryLook.heat(0.0, 0.0), 1e-9);
        assertEquals(0.35, FryLook.heat(0.0, FryLook.ERUPT_SECONDS + 3.0), 1e-9);
    }

    @Test
    public void flameShapeIsASpearNarrowAtTheGroundWidestAroundTheMiddle() {
        assertEquals(0.0, FryLook.tongueShape(0.0), 1e-9);
        assertEquals(0.0, FryLook.tongueShape(1.0), 1e-9);
        double best = 0.0;
        double bestH = 0.0;
        for (double h = 0.0; h <= 1.0; h += 0.01) {
            double v = FryLook.tongueShape(h);
            assertTrue(v >= 0.0 && v <= 1.0 + 1e-9);
            if (v > best) {
                best = v;
                bestH = h;
            }
        }
        assertTrue("widest part at " + bestH, bestH > 0.4 && bestH < 0.65);
        assertTrue("narrow near the ground", FryLook.tongueShape(0.05) < 0.25);
    }

    @Test
    public void flickerSwayAndEdgeAreSmoothInTime() {
        for (long seed = 0; seed < 20; seed++) {
            double pf = FryLook.flicker(0.0, seed);
            double ps = FryLook.sway(0.8, 0.0, seed, 1);
            double pe = FryLook.edge(0.5, 0.0, seed, 2);
            for (double t = FRAME; t < 10.0; t += FRAME) {
                double f = FryLook.flicker(t, seed);
                double s = FryLook.sway(0.8, t, seed, 1);
                double e = FryLook.edge(0.5, t, seed, 2);
                assertTrue(f > 0.8 && f < 1.1);
                assertTrue(Math.abs(s) <= 0.35 + 1e-9);
                assertTrue("flicker jump " + Math.abs(f - pf), Math.abs(f - pf) < 0.11);
                assertTrue("sway jump " + Math.abs(s - ps), Math.abs(s - ps) < 0.06);
                assertTrue("edge jump " + Math.abs(e - pe), Math.abs(e - pe) < 0.12);
                pf = f;
                ps = s;
                pe = e;
            }
        }
    }

    @Test
    public void swayGrowsTowardsTheTipAndIsZeroAtTheGround() {
        for (double t = 0.0; t < 3.0; t += 0.1) {
            assertEquals(0.0, FryLook.sway(0.0, t, 5L, 0), 1e-12);
        }
        double maxLow = 0.0;
        double maxHigh = 0.0;
        for (double t = 0.0; t < 10.0; t += 0.01) {
            maxLow = Math.max(maxLow, Math.abs(FryLook.sway(0.3, t, 5L, 0)));
            maxHigh = Math.max(maxHigh, Math.abs(FryLook.sway(1.0, t, 5L, 0)));
        }
        assertTrue(maxHigh > maxLow * 2.0);
    }

    // ---------- покой

    @Test
    public void lickLanesHaveReasonableTimingAndPhaseWraps() {
        for (long seed = 0; seed < 50; seed++) {
            for (int lane = 0; lane < FryLook.LANES; lane++) {
                double p = FryLook.lickPeriod(seed, lane);
                assertTrue(p >= 2.6 && p <= 4.4);
                assertTrue(FryLook.lickOffset(seed, lane) >= 0.0 && FryLook.lickOffset(seed, lane) < p);
                double u = FryLook.lickPhase(seed, lane, 7.7);
                assertTrue(u >= 0.0 && u < 1.0);
            }
        }
        long seed = 3L;
        long last = FryLook.lickCycle(seed, 0, 0.0);
        for (double t = FRAME; t < 40.0; t += FRAME) {
            long c = FryLook.lickCycle(seed, 0, t);
            assertTrue(c == last || c == last + 1);
            last = c;
        }
    }

    @Test
    public void lickGrowsAndFadesSmoothlyAndEndsInvisibly() {
        assertEquals(0.0, FryLook.lickEnvelope(0.0), 1e-12);
        assertEquals(0.0, FryLook.lickEnvelope(1.0), 1e-12);
        assertEquals(1.0, FryLook.lickEnvelope(0.4), 1e-12);
        double du = FRAME / 2.6; // самый короткий язычок
        double prev = 0.0;
        for (double u = du; u <= 1.0; u += du) {
            double e = FryLook.lickEnvelope(u);
            assertTrue("lick jump at u=" + u, Math.abs(e - prev) < 0.06);
            prev = e;
        }
    }

    @Test
    public void mostCyclesHaveALickButNotAll() {
        int with = 0;
        for (long c = 0; c < 400; c++) {
            if (FryLook.lickActive(9L, 0, c)) {
                with++;
            }
        }
        assertTrue("about 75%: " + with, with > 250 && with < 350);
    }

    @Test
    public void embersBreatheSmoothlyInsideTheirRange() {
        for (int i = 0; i < 12; i++) {
            double prev = FryLook.emberGlow(0.0, 4L, i);
            for (double t = FRAME; t < 60.0; t += FRAME) {
                double g = FryLook.emberGlow(t, 4L, i);
                assertTrue(g > 0.0 && g < 0.4);
                assertTrue("ember jump " + Math.abs(g - prev), Math.abs(g - prev) < 0.012);
                prev = g;
            }
        }
    }

    @Test
    public void idleFadeHasNoJumpsAcrossStates() {
        assertEquals(1.0, FryLook.idleFade(0.0, -1.0), 1e-12);
        double prev = 1.0;
        for (int i = 0; i <= 60; i++) {
            double f = FryLook.idleFade(i / 60.0, -1.0);
            assertTrue(f <= prev + 1e-12 && prev - f < 0.15);
            prev = f;
        }
        assertEquals(0.0, FryLook.idleFade(1.0, -1.0), 1e-12);
        assertEquals(0.0, FryLook.idleFade(0.0, 0.0), 1e-12);
        assertEquals(0.0, FryLook.idleFade(0.0, FryLook.ERUPT_SECONDS), 1e-12);
        prev = 0.0;
        for (double t = FryLook.ERUPT_SECONDS; t < FryLook.ERUPT_SECONDS + 2.5; t += FRAME) {
            double f = FryLook.idleFade(0.0, t);
            assertTrue(f >= prev - 1e-12 && f - prev < 0.1);
            prev = f;
        }
        // когда запись о горении удаляется (через шесть секунд), покой уже полностью виден
        assertEquals(FryLook.idleFade(0.0, -1.0), FryLook.idleFade(0.0, END + 0.5), 1e-12);
    }
}
