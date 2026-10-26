package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class ElectraBoltsTest {

    private static double dist(double[] p, double cx, double cy, double cz) {
        return Math.sqrt((p[0] - cx) * (p[0] - cx) + (p[1] - cy) * (p[1] - cy) + (p[2] - cz) * (p[2] - cz));
    }

    @Test
    public void sameSeedSameBallDifferentSeedDifferent() {
        List<ElectraBolts.Bolt> a = ElectraBolts.ball(7L, 0, 1, 0, 3.0, 20, null, 0.0);
        List<ElectraBolts.Bolt> b = ElectraBolts.ball(7L, 0, 1, 0, 3.0, 20, null, 0.0);
        List<ElectraBolts.Bolt> c = ElectraBolts.ball(8L, 0, 1, 0, 3.0, 20, null, 0.0);
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).pts[a.get(i).pts.length - 1][0], b.get(i).pts[b.get(i).pts.length - 1][0], 0.0);
        }
        boolean differs = a.size() != c.size() || a.get(0).pts[1][0] != c.get(0).pts[1][0];
        assertTrue(differs);
    }

    @Test
    public void ballHasManyBranchesAllFiniteAndNearTheCenter() {
        double reach = 3.0;
        List<ElectraBolts.Bolt> ball = ElectraBolts.ball(1L, 5, 2, -4, reach, 24, null, 0.0);
        int primary = 0;
        int forks = 0;
        for (ElectraBolts.Bolt b : ball) {
            assertTrue(b.pts.length >= 5);
            if (b.depth == 0) {
                primary++;
            } else {
                forks++;
            }
            for (double[] p : b.pts) {
                assertFalse(Double.isNaN(p[0] + p[1] + p[2]));
                assertTrue("point too far: " + dist(p, 5, 2, -4), dist(p, 5, 2, -4) < reach * 3.0);
            }
        }
        assertEquals(24, primary);
        assertTrue("many forks expected, got " + forks, forks > 24 * 2);
        assertTrue(ball.size() <= ElectraBolts.MAX_BOLTS);
    }

    @Test
    public void forksStartOnAnEarlierBolt() {
        List<ElectraBolts.Bolt> ball = ElectraBolts.ball(3L, 0, 1, 0, 2.5, 12, null, 0.0);
        for (int i = 0; i < ball.size(); i++) {
            ElectraBolts.Bolt f = ball.get(i);
            if (f.depth == 0) {
                continue;
            }
            boolean found = false;
            for (int j = 0; j < i && !found; j++) {
                for (double[] p : ball.get(j).pts) {
                    if (Math.abs(p[0] - f.pts[0][0]) < 1e-9 && Math.abs(p[1] - f.pts[0][1]) < 1e-9 && Math.abs(p[2] - f.pts[0][2]) < 1e-9) {
                        found = true;
                        break;
                    }
                }
            }
            assertTrue("fork " + i + " must grow from an earlier bolt", found);
        }
    }

    @Test
    public void primariesStartAtTheCenterAndGoInAllDirectionsButNeverUnderTheGround() {
        double ground = 0.0;
        List<ElectraBolts.Bolt> ball = ElectraBolts.ball(11L, 0, 1.2, 0, 3.0, 60, null, ground);
        int up = 0;
        int down = 0;
        for (ElectraBolts.Bolt b : ball) {
            for (double[] p : b.pts) {
                assertTrue("point under the ground: " + p[1], p[1] >= ground - 1e-9);
            }
            if (b.depth != 0) {
                continue;
            }
            assertEquals(0.0, b.pts[0][0], 1e-9);
            assertEquals(1.2, b.pts[0][1], 1e-9);
            double[] end = b.pts[b.pts.length - 1];
            if (end[1] > 1.2) {
                up++;
            } else {
                down++;
            }
        }
        assertTrue("rays go up: " + up, up > 15);
        assertTrue("rays also go down, to the ground: " + down, down > 8);
    }

    @Test
    public void downwardRaysEndOnTheGround() {
        List<ElectraBolts.Bolt> ball = ElectraBolts.ball(5L, 0, 1.0, 0, 5.0, 40, null, 0.0);
        int onGround = 0;
        for (ElectraBolts.Bolt b : ball) {
            if (b.depth == 0 && Math.abs(b.pts[b.pts.length - 1][1]) < 1e-6) {
                onGround++;
            }
        }
        assertTrue("some rays must land on the ground: " + onGround, onGround >= 5);
    }

    @Test
    public void clipToGroundShortensOnlyDownwardRays() {
        assertEquals(5.0, ElectraBolts.clipToGround(new double[] {0, 2, 0}, new double[] {0, 1, 0}, 5.0, 0.0), 1e-9);
        assertEquals(2.0, ElectraBolts.clipToGround(new double[] {0, 2, 0}, new double[] {0, -1, 0}, 5.0, 0.0), 1e-9);
        assertEquals(1.0, ElectraBolts.clipToGround(new double[] {0, 2, 0}, new double[] {0, -1, 0}, 1.0, 0.0), 1e-9);
    }

    @Test
    public void aimedBoltsReachTheirTargets() {
        double[][] targets = {{3, 1, 0}, {0, 2, -4}};
        List<ElectraBolts.Bolt> ball = ElectraBolts.ball(2L, 0, 1, 0, 3.0, 10, targets, 0.0);
        double[] end0 = ball.get(0).pts[ball.get(0).pts.length - 1];
        assertEquals(3.0, end0[0], 1e-9);
        assertEquals(1.0, end0[1], 1e-9);
        // вторая основная нить: найдём вторую с depth 0
        int seen = 0;
        for (ElectraBolts.Bolt b : ball) {
            if (b.depth == 0 && ++seen == 2) {
                double[] e = b.pts[b.pts.length - 1];
                assertEquals(-4.0, e[2], 1e-9);
            }
        }
    }

    @Test
    public void longBoltsAreLongAndUpward() {
        List<ElectraBolts.Bolt> bolts = ElectraBolts.longBolts(4L, 0, 1, 0, 3.0, 3, 0.0);
        int mains = 0;
        for (ElectraBolts.Bolt b : bolts) {
            if (b.depth == 0) {
                mains++;
                double[] end = b.pts[b.pts.length - 1];
                double d = dist(end, 0, 1, 0);
                assertTrue("long enough: " + d, d >= 3.0 * 1.6 - 1e-6 && d <= 3.0 * 2.8 + 1e-6);
                assertTrue(end[1] > 1.0);
            }
        }
        assertEquals(3, mains);
        assertTrue(bolts.size() > 3);
    }

    @Test
    public void crawlerLiesLowInsideTheZoneAndHasSomeLength() {
        for (long seed = 0; seed < 50; seed++) {
            ElectraBolts.Bolt c = ElectraBolts.crawler(seed, 10, 64, 10, 3.0);
            double[] a = c.pts[0];
            double[] b = c.pts[c.pts.length - 1];
            assertEquals(17, c.pts.length);
            assertTrue(Math.hypot(a[0] - 10, a[2] - 10) <= 3.0 + 1e-9);
            double length = Math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[2] - a[2]) * (b[2] - a[2]));
            assertTrue("length " + length, length >= 0.5 - 1e-6 && length <= 1.4 + 1e-6);
            for (double[] p : c.pts) {
                assertTrue("too high: " + (p[1] - 64), p[1] >= 64.0 && p[1] < 64.25);
            }
        }
    }

    @Test
    public void crawlerIsDeterministic() {
        ElectraBolts.Bolt a = ElectraBolts.crawler(9L, 0, 0, 0, 2.0);
        ElectraBolts.Bolt b = ElectraBolts.crawler(9L, 0, 0, 0, 2.0);
        for (int i = 0; i < a.pts.length; i++) {
            assertEquals(a.pts[i][0], b.pts[i][0], 0.0);
            assertEquals(a.pts[i][2], b.pts[i][2], 0.0);
        }
    }

    @Test
    public void zeroCountsGiveNothing() {
        assertTrue(ElectraBolts.ball(1L, 0, 0, 0, 3.0, 0, null, -1.0).isEmpty());
        assertTrue(ElectraBolts.longBolts(1L, 0, 0, 0, 3.0, 0, -1.0).isEmpty());
    }
}
