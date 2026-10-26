package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FryStreamTest {

    private static final double FRAME = 1.0 / 60.0;
    private static final double FLAME = 4.0;
    private static final double FADE = 2.5;
    private static final double END = FLAME + FADE;
    private static final long SEED = 424242L;
    /** Часы клиента в момент начала горения: клубы живут по общим часам, а не по времени горения. */
    private static final double CLOCK0 = 1000.37;

    private static int visibleCount(double t, double minAlpha) {
        FryStream.Puff p = new FryStream.Puff();
        double level = FryLook.level(0.0, t);
        int n = 0;
        for (int i = 0; i < FryStream.PUFFS; i++) {
            if (FryStream.puff(p, SEED, i, CLOCK0 + t, level, t, FLAME, FADE) && p.alpha > minAlpha) {
                n++;
            }
        }
        return n;
    }

    /** Сколько пламени видно: сумма непрозрачности клубов (растёт с числом клубов, их размером и яркостью). */
    private static double totalAlpha(double t) {
        FryStream.Puff p = new FryStream.Puff();
        double level = FryLook.level(0.0, t);
        double sum = 0.0;
        for (int i = 0; i < FryStream.PUFFS; i++) {
            if (FryStream.puff(p, SEED, i, CLOCK0 + t, level, t, FLAME, FADE)) {
                sum += p.alpha;
            }
        }
        return sum;
    }

    @Test
    public void everyPuffStaysInRangeAndMovesSmoothlyWithoutPopping() {
        FryStream.Puff p = new FryStream.Puff();
        for (int i = 0; i < FryStream.PUFFS; i++) {
            boolean had = false;
            double px = 0;
            double py = 0;
            double pz = 0;
            double pw = 0;
            double pa = 0;
            double pf = 0;
            for (double t = -1.0; t < END + 3.0; t += FRAME) {
                double level = FryLook.level(t < 0.0 ? 1.0 : 0.0, t);
                boolean vis = FryStream.puff(p, SEED, i, CLOCK0 + t, level, t, FLAME, FADE);
                if (vis) {
                    assertTrue(p.alpha >= 0.0 && p.alpha <= 1.0);
                    assertTrue(p.halfWidth > 0.0 && p.halfWidth < 2.5);
                    assertTrue(p.stretch >= 1.2 && p.stretch <= 2.3);
                    assertTrue(p.y >= 0.0 && p.y <= 1.3);
                    assertTrue(Math.abs(p.x) < 2.0 && Math.abs(p.z) < 2.0);
                    assertTrue(p.frame >= 0.0 && p.frame <= FryStream.FRAMES - 1 + 1e-9);
                    assertTrue(p.heat >= 0.0 && p.heat <= 1.0);
                }
                if (vis && had) {
                    if (p.frame < pf) {
                        // новый круг жизни: и до, и после клуб почти невидим, поэтому смена места незаметна
                        assertTrue("alpha before the new generation: " + pa, pa < 0.05);
                        assertTrue("alpha after the new generation: " + p.alpha, p.alpha < 0.1);
                    } else {
                        assertTrue("x jump " + Math.abs(p.x - px) + " puff " + i + " t=" + t, Math.abs(p.x - px) < 0.09);
                        assertTrue("z jump " + Math.abs(p.z - pz) + " puff " + i + " t=" + t, Math.abs(p.z - pz) < 0.09);
                        // вспышка: столб вырастает за 0.14 с, до 0.1 высоты столба за кадр
                        assertTrue("y jump " + Math.abs(p.y - py) + " puff " + i + " t=" + t, Math.abs(p.y - py) < 0.13);
                        // вспышка: за 0.14 с клубы раздуваются от размера разогрева до полного
                        assertTrue("size jump puff " + i + " t=" + t, Math.abs(p.halfWidth - pw) < 0.13);
                        assertTrue("alpha jump " + Math.abs(p.alpha - pa) + " puff " + i + " t=" + t, Math.abs(p.alpha - pa) < 0.25);
                    }
                }
                had = vis;
                if (vis) {
                    px = p.x;
                    py = p.y;
                    pz = p.z;
                    pw = p.halfWidth;
                    pa = p.alpha;
                    pf = p.frame;
                }
            }
        }
    }

    @Test
    public void flameKeepsBurningForSecondsInsteadOfVanishingAtOnce() {
        int full = FryStream.PUFFS * 7 / 10;
        for (double t = 0.4; t <= FLAME; t += 0.1) {
            int n = visibleCount(t, 0.1);
            assertTrue("burning at t=" + t + " only " + n + " puffs", n >= full);
        }
    }

    @Test
    public void flameDiesDownGraduallyAndIsGoneAfterTheFade() {
        double burning = totalAlpha(FLAME - 0.2);
        double middle = totalAlpha(FLAME + FADE * 0.6);
        double late = totalAlpha(FLAME + FADE * 0.95);
        assertTrue("middle of the fade " + middle + " vs " + burning, middle > 0.0 && middle < burning * 0.9);
        assertTrue("end of the fade " + late + " vs " + middle, late < middle * 0.6);
        // и убывает плавно, без рывков
        double prev = totalAlpha(FLAME);
        for (double t = FLAME + 0.05; t < END + 1.5; t += 0.05) {
            double sum = totalAlpha(t);
            assertTrue("sum jump at t=" + t, Math.abs(sum - prev) < 2.5);
            prev = sum;
        }
        // последние клубы, рождённые в конце угасания, живут до секунды с небольшим
        assertEquals(0, visibleCount(END + 1.6, 0.0));
        assertEquals(0, visibleCount(END + 3.0, 0.0));
    }

    @Test
    public void chargeShowsOnlyALowFlame() {
        FryStream.Puff p = new FryStream.Puff();
        double top = 0.0;
        int visible = 0;
        for (int i = 0; i < FryStream.PUFFS; i++) {
            if (FryStream.puff(p, SEED, i, CLOCK0, FryLook.level(1.0, -1.0), -1.0, FLAME, FADE)) {
                visible++;
                top = Math.max(top, p.y);
            }
        }
        assertTrue(visible > 0);
        assertTrue("charge flame is low: " + top, top < 0.5);
        for (int i = 0; i < FryStream.PUFFS; i++) {
            assertFalse(FryStream.puff(p, SEED, i, CLOCK0, 0.0, -1.0, FLAME, FADE)); // в покое столба нет
        }
    }

    @Test
    public void thePuffsOfTheFullFlameReachTheTopOfTheColumn() {
        FryStream.Puff p = new FryStream.Puff();
        double top = 0.0;
        for (double t = 0.5; t < FLAME; t += 0.05) {
            for (int i = 0; i < FryStream.PUFFS; i++) {
                if (FryStream.puff(p, SEED, i, CLOCK0 + t, 1.0, t, FLAME, FADE) && p.alpha > 0.1) {
                    top = Math.max(top, p.y);
                }
            }
        }
        assertTrue("flame top " + top, top > 0.5);
    }

    @Test
    public void burstFliesOutAfterTheEruptionAndThenIsGone() {
        FryStream.Puff p = new FryStream.Puff();
        for (int k = 0; k < FryStream.BURST; k++) {
            assertFalse(FryStream.burst(p, SEED, k, -0.1));
            assertFalse(FryStream.burst(p, SEED, k, FryStream.BURST_SECONDS));
            boolean seen = false;
            for (double t = 0.0; t < FryStream.BURST_SECONDS; t += FRAME) {
                if (FryStream.burst(p, SEED, k, t)) {
                    seen = true;
                    assertTrue(p.alpha >= 0.0 && p.alpha <= 1.0);
                    assertTrue(p.halfWidth > 0.5 && p.halfWidth < 2.6);
                    assertTrue(p.y >= 0.1 && p.y <= 0.9);
                    assertTrue(p.frame >= 0.0 && p.frame <= FryStream.FRAMES - 1);
                }
            }
            assertTrue("burst puff " + k + " never seen", seen);
        }
    }

    @Test
    public void sparksFlyWhileBurningAndStopAfterTheFlame() {
        FryStream.Spark s = new FryStream.Spark();
        int most = 0;
        for (double t = 0.5; t <= FLAME; t += 0.25) {
            int n = 0;
            for (int i = 0; i < FryStream.SPARKS; i++) {
                if (FryStream.spark(s, SEED, i, CLOCK0 + t, 1.0, t, FLAME, FADE, 0.5)) {
                    n++;
                    assertTrue(s.alpha >= 0.0 && s.alpha <= 1.0 && s.y >= 0.0 && s.radius > 0.0 && s.heat >= 0.0 && s.heat <= 1.0);
                }
            }
            most = Math.max(most, n);
            assertTrue("sparks at t=" + t + ": " + n, n >= FryStream.SPARKS / 3);
        }
        assertTrue(most > 0);
        for (int i = 0; i < FryStream.SPARKS; i++) {
            assertFalse(FryStream.spark(s, SEED, i, CLOCK0 - 0.5, 1.0, -0.5, FLAME, FADE, 0.5)); // до горения искр нет
            assertFalse("spark " + i + " after the fade", FryStream.spark(s, SEED, i, CLOCK0 + END + 1.7, 1.0, END + 1.7, FLAME, FADE, 0.5));
        }
    }

    @Test
    public void streamIsADeterministicFunctionOfTime() {
        FryStream.Puff a = new FryStream.Puff();
        FryStream.Puff b = new FryStream.Puff();
        for (int i = 0; i < FryStream.PUFFS; i++) {
            boolean va = FryStream.puff(a, SEED, i, 77.7, 1.0, 1.5, FLAME, FADE);
            boolean vb = FryStream.puff(b, SEED, i, 77.7, 1.0, 1.5, FLAME, FADE);
            assertEquals(va, vb);
            if (va) {
                assertEquals(a.x, b.x, 0.0);
                assertEquals(a.y, b.y, 0.0);
                assertEquals(a.alpha, b.alpha, 0.0);
                assertEquals(a.frame, b.frame, 0.0);
            }
        }
    }
}
