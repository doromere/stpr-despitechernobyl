package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlasmaLookTest {

    private static final double STEP = 1.0 / 60.0;

    private static double angle(double[] a, double[] b) {
        double dot = Math.max(-1.0, Math.min(1.0, a[0] * b[0] + a[1] * b[1] + a[2] * b[2]));
        return Math.acos(dot);
    }

    @Test
    public void filamentsMoveSmoothlyAndStayOnTheSphere() {
        double[] prev = new double[3];
        double[] cur = new double[3];
        for (int i = 0; i < PlasmaLook.filaments(8); i++) {
            PlasmaLook.filamentDirection(prev, 77L, i, 100.0);
            for (int f = 1; f < 60 * 30; f++) {
                PlasmaLook.filamentDirection(cur, 77L, i, 100.0 + f * STEP);
                assertEquals(1.0, Math.sqrt(cur[0] * cur[0] + cur[1] * cur[1] + cur[2] * cur[2]), 1e-9);
                assertTrue("jump of filament " + i + ": " + angle(prev, cur), angle(prev, cur) < 0.03);
                prev[0] = cur[0];
                prev[1] = cur[1];
                prev[2] = cur[2];
            }
        }
    }

    @Test
    public void filamentsSpreadOverTheWholeBall() {
        double[] d = new double[3];
        int up = 0;
        int down = 0;
        for (int i = 0; i < 16; i++) {
            PlasmaLook.filamentDirection(d, 5L, i, 3.0);
            if (d[1] > 0.2) {
                up++;
            } else if (d[1] < -0.2) {
                down++;
            }
        }
        assertTrue(up >= 3 && down >= 3);
    }

    @Test
    public void leaningMovesFilamentsTowardTheTargetWithoutJumps() {
        double[] base = new double[3];
        double[] target = {1.0, 0.0, 0.0};
        double[] out = new double[3];
        double[] prev = new double[3];
        PlasmaLook.filamentDirection(base, 9L, 0, 2.0);
        PlasmaLook.lean(prev, base, target, 0.0, 9L, 0);
        assertEquals(0.0, angle(prev, base), 1e-6); // без цели нить там, где была
        double worst = 0.0;
        for (double l = 0.0; l <= 1.0001; l += 0.01) {
            PlasmaLook.lean(out, base, target, l, 9L, 0);
            worst = Math.max(worst, angle(prev, out));
            prev[0] = out[0];
            prev[1] = out[1];
            prev[2] = out[2];
        }
        assertTrue(worst < 0.1);
        assertTrue("filament 0 ends near the target", angle(out, target) < 0.5);
    }

    @Test
    public void zapFlashStartsAndEndsAtZeroAndIsContinuous() {
        assertEquals(0.0, PlasmaLook.zapEnvelope(0.0), 1e-9);
        assertEquals(0.0, PlasmaLook.zapEnvelope(PlasmaLook.ZAP_SECONDS), 1e-9);
        assertEquals(1.0, PlasmaLook.zapEnvelope(0.05), 1e-9);
        double prev = 0.0;
        for (double t = STEP; t < PlasmaLook.ZAP_SECONDS + 0.1; t += STEP) {
            double v = PlasmaLook.zapEnvelope(t);
            assertTrue(Math.abs(v - prev) < 0.6);
            prev = v;
        }
    }

    @Test
    public void glassIsBrighterAtTheEdgeAndFlickerStaysGentle() {
        assertTrue(PlasmaLook.shellAlpha(0.0) > 4.0 * PlasmaLook.shellAlpha(1.0));
        assertTrue(PlasmaLook.shellAlpha(1.0) > 0.0 && PlasmaLook.shellAlpha(0.0) < 1.0);
        assertEquals(0.0, PlasmaLook.highlight(-0.5), 0.0);
        assertTrue(PlasmaLook.highlight(1.0) > 0.99);
        double prev = PlasmaLook.flicker(0.0, 3L);
        for (double t = STEP; t < 30.0; t += STEP) {
            double v = PlasmaLook.flicker(t, 3L);
            assertTrue(v > 0.75 && v < 1.2);
            assertTrue(Math.abs(v - prev) < 0.03);
            prev = v;
        }
    }

    @Test
    public void filamentFlowsSmoothlyAndStaysInsideTheBall() {
        double[] from = {0.0, 0.0, 0.0};
        double radius = 1.15;
        for (int i = 0; i < 16; i++) {
            double[] dir = new double[3];
            PlasmaLook.filamentDirection(dir, 11L, i, 5.0);
            double[] end = {dir[0] * radius * 0.97, dir[1] * radius * 0.97, dir[2] * radius * 0.97};
            double[][] prev = new double[PlasmaLook.FILAMENT_POINTS][3];
            double[][] cur = new double[PlasmaLook.FILAMENT_POINTS][3];
            PlasmaLook.filamentPath(prev, from, end, 11L, i, 5.0);
            for (int f = 1; f < 60 * 20; f++) {
                PlasmaLook.filamentPath(cur, from, end, 11L, i, 5.0 + f * STEP);
                for (int k = 0; k < cur.length; k++) {
                    double dx = cur[k][0] - prev[k][0];
                    double dy = cur[k][1] - prev[k][1];
                    double dz = cur[k][2] - prev[k][2];
                    assertTrue("point jumps " + Math.sqrt(dx * dx + dy * dy + dz * dz), Math.sqrt(dx * dx + dy * dy + dz * dz) < 0.012);
                    double d = Math.sqrt(cur[k][0] * cur[k][0] + cur[k][1] * cur[k][1] + cur[k][2] * cur[k][2]);
                    assertTrue("point outside the ball: " + d, d <= radius);
                    prev[k][0] = cur[k][0];
                    prev[k][1] = cur[k][1];
                    prev[k][2] = cur[k][2];
                }
            }
            assertEquals(0.0, cur[0][0], 1e-12);
            assertEquals(end[0], cur[cur.length - 1][0], 1e-12);
            assertEquals(end[2], cur[cur.length - 1][2], 1e-12);
        }
    }

    @Test
    public void filamentGlowIsGentle() {
        double prev = PlasmaLook.filamentGlow(4L, 2, 0.0);
        for (double t = STEP; t < 20.0; t += STEP) {
            double v = PlasmaLook.filamentGlow(4L, 2, t);
            assertTrue(v > 0.74 && v <= 1.0);
            assertTrue(Math.abs(v - prev) < 0.02);
            prev = v;
        }
    }
}
