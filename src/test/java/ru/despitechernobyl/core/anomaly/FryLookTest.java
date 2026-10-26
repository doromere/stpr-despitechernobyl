package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FryLookTest {

    private static final double FRAME = 1.0 / 60.0;
    private static final double FLAME = 4.0;
    private static final double FADE = 2.5;
    private static final double END = FryLook.endSeconds(FLAME, FADE);
    private static final double LAST = END + FryLook.AFTERGLOW_SECONDS;

    @Test
    public void nothingBeforeTheEruption() {
        assertEquals(0.0, FryLook.body(-0.1, FLAME, FADE), 0.0);
        assertEquals(0.0, FryLook.light(-0.1, FLAME, FADE), 0.0);
        assertEquals(0.0, FryLook.embers(-0.1, FLAME, FADE), 0.0);
    }

    @Test
    public void levelGrowsWhileChargingThenIgnitesToFull() {
        assertEquals(0.0, FryLook.level(0.0, -1.0), 0.0);
        assertEquals(FryLook.CHARGE_LEVEL, FryLook.level(1.0, -1.0), 1e-9);
        assertEquals(FryLook.CHARGE_LEVEL, FryLook.level(0.0, 0.0), 1e-9); // без скачка на выбросе
        assertEquals(1.0, FryLook.level(0.0, FryLook.IGNITION_SECONDS), 1e-9);
        assertEquals(1.0, FryLook.level(0.0, 5.0), 0.0);
    }

    @Test
    public void bodyFlaresThenBurnsFullyThenDiesDown() {
        assertTrue(FryLook.body(0.07, FLAME, FADE) > 0.0 && FryLook.body(0.07, FLAME, FADE) < 1.0);
        assertEquals(1.0, FryLook.body(0.3, FLAME, FADE), 1e-9);
        assertEquals(1.0, FryLook.body(FLAME, FLAME, FADE), 1e-9);
        assertTrue(FryLook.body(FLAME + FADE / 2.0, FLAME, FADE) > 0.3 && FryLook.body(FLAME + FADE / 2.0, FLAME, FADE) < 0.7);
        assertEquals(0.0, FryLook.body(END, FLAME, FADE), 1e-9);
    }

    @Test
    public void flameStaysForSecondsAndDiesGraduallyNotAtOnce() {
        // главное требование: после вспышки пламя не исчезает сразу, а горит всё заданное время
        for (double t = 0.3; t <= FLAME; t += 0.25) {
            assertEquals("burning at " + t, 1.0, FryLook.body(t, FLAME, FADE), 1e-9);
        }
        double half = FryLook.body(FLAME + FADE * 0.5, FLAME, FADE);
        assertTrue(half > 0.3);
        assertTrue(FryLook.body(FLAME + FADE * 0.9, FLAME, FADE) < half);
    }

    @Test
    public void lightHoldsWhileBurningThenFadesAndLeavesAnAfterglow() {
        assertTrue(FryLook.light(1.0, FLAME, FADE) >= 0.85);
        assertTrue(FryLook.light(FLAME, FLAME, FADE) >= 0.85);
        assertTrue(FryLook.light(END + 1.0, FLAME, FADE) > 0.0); // после пламени ещё тлеет
        assertTrue(FryLook.light(END + 1.0, FLAME, FADE) < 0.3);
        assertEquals(0.0, FryLook.light(LAST, FLAME, FADE), 1e-9);
        assertEquals(1.0, FryLook.embers(1.0, FLAME, FADE), 1e-9);
        assertEquals(1.0, FryLook.embers(END - 0.1, FLAME, FADE), 1e-9);
        assertTrue(FryLook.embers(END + 2.0, FLAME, FADE) > 0.0 && FryLook.embers(END + 2.0, FLAME, FADE) < 1.0);
        assertEquals(0.0, FryLook.embers(LAST, FLAME, FADE), 1e-9);
    }

    @Test
    public void allEnvelopesStayInRangeAndChangeSmoothlyFromFrameToFrame() {
        double pBody = 0.0;
        double pLight = 0.0;
        double pEmbers = 0.0;
        double pLevel = FryLook.level(1.0, -1.0);
        double pHeat = FryLook.heat(1.0, -1.0, FLAME, FADE); // горению всегда предшествует полный разогрев
        double pIdle = FryLook.idleFade(1.0, -1.0, FLAME, FADE);
        for (double t = FRAME; t < LAST + 1.0; t += FRAME) {
            double b = FryLook.body(t, FLAME, FADE);
            double li = FryLook.light(t, FLAME, FADE);
            double e = FryLook.embers(t, FLAME, FADE);
            double lv = FryLook.level(0.0, t);
            double ht = FryLook.heat(0.0, t, FLAME, FADE);
            double idle = FryLook.idleFade(0.0, t, FLAME, FADE);
            assertTrue(b >= 0.0 && b <= 1.0 && li >= 0.0 && li <= 1.0 && e >= 0.0 && e <= 1.0 && lv >= 0.0 && lv <= 1.0);
            assertTrue(ht >= 0.3 && ht <= 2.3 && idle >= 0.0 && idle <= 1.0);
            assertTrue("body jump at t=" + t, Math.abs(b - pBody) < 0.3); // вспышка за 0.14 с: до 0.2 за кадр
            assertTrue("light jump at t=" + t, Math.abs(li - pLight) < 0.52); // вспышка света за 0.05 с: крутизна 30 в секунду
            assertTrue("embers jump at t=" + t, Math.abs(e - pEmbers) < 0.1);
            assertTrue("level jump at t=" + t, Math.abs(lv - pLevel) < 0.2);
            assertTrue("heat jump at t=" + t, Math.abs(ht - pHeat) < 0.15);
            assertTrue("idle jump at t=" + t, Math.abs(idle - pIdle) < 0.1);
            pBody = b;
            pLight = li;
            pEmbers = e;
            pLevel = lv;
            pHeat = ht;
            pIdle = idle;
        }
    }

    @Test
    public void heatIsContinuousAcrossChargeEruptionAndRecovery() {
        assertEquals(0.35, FryLook.heat(0.0, -1.0, FLAME, FADE), 1e-9);
        double prev = FryLook.heat(0.0, -1.0, FLAME, FADE);
        for (int i = 1; i <= 60; i++) {
            double h = FryLook.heat(i / 60.0, -1.0, FLAME, FADE);
            assertTrue(h >= prev - 1e-12 && h - prev < 0.1);
            prev = h;
        }
        // стык разогрева и горения: оба 1.4
        assertEquals(FryLook.heat(1.0, -1.0, FLAME, FADE), FryLook.heat(0.0, 0.0, FLAME, FADE), 1e-9);
        // при горении марево сильнее, чем при разогреве; после пламени возвращается к покою
        assertTrue(FryLook.heat(0.0, 1.0, FLAME, FADE) > 2.0);
        assertEquals(0.35, FryLook.heat(0.0, END + 3.0, FLAME, FADE), 1e-9);
    }

    @Test
    public void flickerIsSmoothInTimeAndStaysInANarrowBand() {
        for (long seed = 0; seed < 20; seed++) {
            double pf = FryLook.flicker(0.0, seed);
            for (double t = FRAME; t < 10.0; t += FRAME) {
                double f = FryLook.flicker(t, seed);
                assertTrue(f > 0.8 && f < 1.1);
                assertTrue("flicker jump " + Math.abs(f - pf), Math.abs(f - pf) < 0.11);
                pf = f;
            }
        }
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
        assertEquals(1.0, FryLook.idleFade(0.0, -1.0, FLAME, FADE), 1e-12);
        double prev = 1.0;
        for (int i = 0; i <= 60; i++) {
            double f = FryLook.idleFade(i / 60.0, -1.0, FLAME, FADE);
            assertTrue(f <= prev + 1e-12 && prev - f < 0.15);
            prev = f;
        }
        assertEquals(0.0, FryLook.idleFade(1.0, -1.0, FLAME, FADE), 1e-12);
        assertEquals(0.0, FryLook.idleFade(0.0, 0.0, FLAME, FADE), 1e-12);
        assertEquals(0.0, FryLook.idleFade(0.0, END, FLAME, FADE), 1e-12);
        prev = 0.0;
        for (double t = END; t < END + 2.5; t += FRAME) {
            double f = FryLook.idleFade(0.0, t, FLAME, FADE);
            assertTrue(f >= prev - 1e-12 && f - prev < 0.1);
            prev = f;
        }
        // когда запись о горении удаляется (после послесвечения), покой уже полностью виден
        assertEquals(FryLook.idleFade(0.0, -1.0, FLAME, FADE), FryLook.idleFade(0.0, LAST, FLAME, FADE), 1e-12);
    }
}
