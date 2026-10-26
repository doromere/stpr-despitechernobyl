package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Плавность покоя «Электры»: движение без скачков, без пустых промежутков и без рваного мерцания (жалоба «как слайд-шоу»). */
public class ElectraIdleTest {

    private static final double FRAME = 1.0 / 60.0;

    private static double distToPolyline(double[] p, double[][] line) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i + 1 < line.length; i++) {
            double ax = line[i][0];
            double ay = line[i][1];
            double az = line[i][2];
            double bx = line[i + 1][0] - ax;
            double by = line[i + 1][1] - ay;
            double bz = line[i + 1][2] - az;
            double l2 = bx * bx + by * by + bz * bz;
            double t = l2 < 1.0e-12 ? 0.0 : ((p[0] - ax) * bx + (p[1] - ay) * by + (p[2] - az) * bz) / l2;
            t = Math.max(0.0, Math.min(1.0, t));
            double dx = p[0] - (ax + bx * t);
            double dy = p[1] - (ay + by * t);
            double dz = p[2] - (az + bz * t);
            best = Math.min(best, Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        return best;
    }

    @Test
    public void periodsOffsetsAndPhaseAreInRange() {
        for (long seed = 0; seed < 100; seed++) {
            for (int lane = 0; lane < ElectraIdle.LANES; lane++) {
                double period = ElectraIdle.period(seed, lane);
                double offset = ElectraIdle.offset(seed, lane);
                assertTrue(period >= 1.4 && period <= 2.2);
                assertTrue(offset >= 0.0 && offset < period);
                double u = ElectraIdle.phase(seed, lane, 12.345);
                assertTrue(u >= 0.0 && u < 1.0);
            }
        }
    }

    @Test
    public void cycleAdvancesWhenPhaseWraps() {
        long seed = 5L;
        long last = ElectraIdle.cycle(seed, 0, 0.0);
        double lastPhase = ElectraIdle.phase(seed, 0, 0.0);
        int wraps = 0;
        for (double t = FRAME; t < 30.0; t += FRAME) {
            long c = ElectraIdle.cycle(seed, 0, t);
            double u = ElectraIdle.phase(seed, 0, t);
            if (c != last) {
                assertEquals(last + 1, c);
                assertTrue("phase must wrap to a small value", u < lastPhase);
                wraps++;
            }
            last = c;
            lastPhase = u;
        }
        assertTrue(wraps >= 10);
    }

    @Test
    public void lifeCurvesStartAndEndInvisibly() {
        assertEquals(0.0, ElectraIdle.alpha(0.0), 1e-12);
        assertEquals(0.0, ElectraIdle.alpha(1.0), 1e-12);
        assertEquals(0.0, ElectraIdle.head(0.0), 1e-12);
        assertEquals(1.0, ElectraIdle.head(1.0), 1e-12);
        assertEquals(0.0, ElectraIdle.tail(0.0), 1e-12);
        assertEquals(1.0, ElectraIdle.tail(1.0), 1e-12);
        double prevHead = 0.0;
        double prevTail = 0.0;
        for (int i = 0; i <= 200; i++) {
            double u = i / 200.0;
            assertTrue("head must not lag behind the tail at u=" + u, ElectraIdle.head(u) >= ElectraIdle.tail(u) - 1e-12);
            assertTrue(ElectraIdle.head(u) >= prevHead - 1e-12);
            assertTrue(ElectraIdle.tail(u) >= prevTail - 1e-12);
            prevHead = ElectraIdle.head(u);
            prevTail = ElectraIdle.tail(u);
        }
    }

    @Test
    public void lifeCurvesChangeSmoothlyFromFrameToFrame() {
        // самая короткая дуга живёт 1.4 с: за кадр (60 к/с) доля жизни растёт на 0.0119
        double du = FRAME / 1.4;
        double prevAlpha = ElectraIdle.alpha(0.0);
        double prevHead = ElectraIdle.head(0.0);
        double prevTail = ElectraIdle.tail(0.0);
        for (double u = du; u <= 1.0; u += du) {
            assertTrue("alpha jump at u=" + u, Math.abs(ElectraIdle.alpha(u) - prevAlpha) < 0.08);
            assertTrue("head jump at u=" + u, Math.abs(ElectraIdle.head(u) - prevHead) < 0.04);
            assertTrue("tail jump at u=" + u, Math.abs(ElectraIdle.tail(u) - prevTail) < 0.04);
            prevAlpha = ElectraIdle.alpha(u);
            prevHead = ElectraIdle.head(u);
            prevTail = ElectraIdle.tail(u);
        }
    }

    @Test
    public void alwaysSomethingIsVisibleNeverEmptyForLong() {
        // проверка на «прерывистость»: суммарная яркость дуг почти всегда есть, пустые промежутки короткие
        for (long seed = 0; seed < 60; seed++) {
            int frames = 0;
            int dim = 0;
            int gap = 0;
            int longestGap = 0;
            for (double t = 0.0; t < 60.0; t += FRAME) {
                double sum = 0.0;
                for (int lane = 0; lane < ElectraIdle.LANES; lane++) {
                    sum += ElectraIdle.alpha(ElectraIdle.phase(seed, lane, t));
                }
                frames++;
                if (sum < 0.1) {
                    dim++;
                    gap++;
                    longestGap = Math.max(longestGap, gap);
                } else {
                    gap = 0;
                }
            }
            assertTrue("seed " + seed + ": " + dim + " of " + frames + " frames are empty", dim < frames * 0.03);
            assertTrue("seed " + seed + ": longest empty stretch " + longestGap + " frames", longestGap * FRAME <= 0.4);
        }
    }

    @Test
    public void totalBrightnessChangesSmoothly() {
        // суммарная яркость не прыгает: никакого мигания вкл/выкл
        for (long seed = 0; seed < 30; seed++) {
            double prev = -1.0;
            for (double t = 0.0; t < 40.0; t += FRAME) {
                double sum = 0.0;
                for (int lane = 0; lane < ElectraIdle.LANES; lane++) {
                    sum += ElectraIdle.alpha(ElectraIdle.phase(seed, lane, t));
                }
                if (prev >= 0.0) {
                    assertTrue("jump " + Math.abs(sum - prev) + " at t=" + t, Math.abs(sum - prev) < 0.2);
                }
                prev = sum;
            }
        }
    }

    @Test
    public void poseGrowsFromNothingAndIsContinuousFrameToFrame() {
        for (long seed = 1; seed <= 12; seed++) {
            for (int lane = 0; lane < ElectraIdle.LANES; lane++) {
                double[][] base = ElectraBolts.crawler(seed * 31L + lane, 0, 0, 0, 3.0).pts;
                double period = ElectraIdle.period(seed, lane);
                double du = FRAME / period;
                double[][] prev = ElectraIdle.pose(base, 0.0, 0.0, lane);
                assertEquals("nothing visible at the very start", 0, prev.length);
                double time = 0.0;
                for (double u = du; u < 1.0; u += du) {
                    time += FRAME;
                    double[][] cur = ElectraIdle.pose(base, u, time, lane);
                    if (cur.length >= 2 && prev.length >= 2) {
                        double worst = 0.0;
                        for (double[] p : cur) {
                            worst = Math.max(worst, distToPolyline(p, prev));
                        }
                        for (double[] p : prev) {
                            worst = Math.max(worst, distToPolyline(p, cur));
                        }
                        assertTrue("seed " + seed + " lane " + lane + " u=" + u + ": shape jumped by " + worst, worst < 0.09);
                    }
                    prev = cur;
                }
            }
        }
    }

    @Test
    public void poseCoversTheWholeArcInTheMiddleOfItsLife() {
        double[][] base = ElectraBolts.crawler(3L, 0, 0, 0, 3.0).pts;
        double[][] mid = ElectraIdle.pose(base, 0.5, 5.0, 0);
        assertTrue(mid.length >= 12);
        double[] end = base[base.length - 1];
        double[] tip = mid[mid.length - 1];
        // голова дошла до конца дуги (с поправкой на дрожь не более 2 см)
        assertEquals(end[0], tip[0], 0.03);
        assertEquals(end[2], tip[2], 0.03);
        // в конце жизни дуга съедена
        assertEquals(0, ElectraIdle.pose(base, 1.0, 5.0, 0).length);
    }

    @Test
    public void wiggleIsTinyAndSmoothInTime() {
        double[][] base = ElectraBolts.crawler(8L, 0, 0, 0, 3.0).pts;
        double[][] a = ElectraIdle.pose(base, 0.5, 10.0, 1);
        double[][] b = ElectraIdle.pose(base, 0.5, 10.0 + FRAME, 1);
        assertEquals(a.length, b.length);
        for (int i = 0; i < a.length; i++) {
            double d = Math.sqrt(Math.pow(a[i][0] - b[i][0], 2) + Math.pow(a[i][2] - b[i][2], 2));
            assertTrue("point moved " + d + " in one frame", d < 0.004);
        }
    }

    @Test
    public void glowIsSmoothAndInRange() {
        double prev = ElectraIdle.glow(0.0, 4L);
        for (double t = FRAME; t < 60.0; t += FRAME) {
            double g = ElectraIdle.glow(t, 4L);
            assertTrue(g > 0.04 && g < 0.18);
            assertTrue("glow jumped by " + Math.abs(g - prev), Math.abs(g - prev) < 0.004);
            prev = g;
        }
    }

    @Test
    public void fadeHasNoJumpsAcrossStates() {
        assertEquals(1.0, ElectraIdle.fade(0.0, -1.0), 1e-12);
        // зарядка: покой быстро гаснет и к концу зарядки скрыт полностью
        double prev = 1.0;
        for (int i = 0; i <= 60; i++) {
            double f = ElectraIdle.fade(i / 60.0, -1.0);
            assertTrue(f <= prev + 1e-12 && prev - f < 0.12);
            prev = f;
        }
        assertEquals(0.0, ElectraIdle.fade(1.0, -1.0), 1e-12);
        // разряд: скрыт на весь клубок и хвост, потом плавно возвращается
        assertEquals(0.0, ElectraIdle.fade(0.0, 0.0), 1e-12);
        assertEquals(0.0, ElectraIdle.fade(0.0, ElectraLook.TOTAL_SECONDS), 1e-12);
        prev = 0.0;
        for (double t = ElectraLook.TOTAL_SECONDS; t < ElectraLook.TOTAL_SECONDS + 1.2; t += FRAME) {
            double f = ElectraIdle.fade(0.0, t);
            assertTrue(f >= prev - 1e-12 && f - prev < 0.1);
            prev = f;
        }
        // к моменту, когда запись о разряде удаляется (TOTAL + 1.0 с), покой уже полностью виден: на стыке нет скачка
        assertEquals(1.0, ElectraIdle.fade(0.0, ElectraLook.TOTAL_SECONDS + 1.0), 1e-12);
        assertEquals(ElectraIdle.fade(0.0, -1.0), ElectraIdle.fade(0.0, ElectraLook.TOTAL_SECONDS + 1.0), 1e-12);
    }
}
