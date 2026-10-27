package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ElectraFloorTest {

    private static final double GROUND = 4.0;

    private static ElectraFloor.Floor floor(long seed, double radius, int arcs, int strikes) {
        return ElectraFloor.build(seed, 10.0, GROUND, -3.0, GROUND + 1.2, radius, arcs, strikes);
    }

    @Test
    public void sameSeedSameFloor() {
        ElectraFloor.Floor a = floor(5L, 3.0, 10, 3);
        ElectraFloor.Floor b = floor(5L, 3.0, 10, 3);
        assertEquals(a.arcs.size(), b.arcs.size());
        assertEquals(a.strikes.size(), b.strikes.size());
        assertEquals(a.arcs.get(0).pts[3][0], b.arcs.get(0).pts[3][0], 0.0);
        ElectraFloor.Floor c = floor(6L, 3.0, 10, 3);
        assertTrue(a.arcs.get(0).pts[3][0] != c.arcs.get(0).pts[3][0]);
    }

    @Test
    public void arcsLieOnTheGroundAndStayInsideTheZone() {
        for (long seed = 1; seed <= 40; seed++) {
            double radius = 1.5 + (seed % 6);
            ElectraFloor.Floor f = floor(seed, radius, 14, 3);
            assertTrue(f.arcs.size() >= 14);
            for (ElectraBolts.Bolt b : f.arcs) {
                for (double[] p : b.pts) {
                    double dx = p[0] - 10.0;
                    double dz = p[2] + 3.0;
                    // первая точка ответвления лежит на родительской дуге, которая тоже в зоне
                    assertTrue("outside the zone: " + Math.sqrt(dx * dx + dz * dz) + " > " + radius, dx * dx + dz * dz <= radius * radius + 1e-6);
                    assertTrue("under the ground", p[1] >= GROUND + ElectraFloor.LIFT - 1e-9);
                    assertTrue("too high above the ground", p[1] <= GROUND + ElectraFloor.LIFT + ElectraFloor.MAX_HOP + 1e-9);
                }
            }
        }
    }

    @Test
    public void strikesGoFromTheCoreDownToTheGround() {
        ElectraFloor.Floor f = floor(9L, 4.0, 8, 3);
        assertEquals(3, f.strikes.size());
        assertEquals(3, f.impacts.size());
        for (int i = 0; i < f.strikes.size(); i++) {
            double[][] pts = f.strikes.get(i).pts;
            assertEquals(10.0, pts[0][0], 1e-9);
            assertEquals(GROUND + 1.2, pts[0][1], 1e-9);
            double[] end = pts[pts.length - 1];
            assertEquals(GROUND + ElectraFloor.LIFT, end[1], 1e-9);
            assertEquals(f.impacts.get(i)[0], end[0], 1e-9);
            assertEquals(f.impacts.get(i)[1], end[2], 1e-9);
            for (double[] p : pts) {
                assertTrue(p[1] >= GROUND + ElectraFloor.LIFT - 1e-9);
            }
        }
    }

    @Test
    public void impactsAreInsideTheZoneAndSpreadAround() {
        java.util.List<double[]> hits = ElectraFloor.impacts(3L, 0.0, 0.0, 5.0, 4);
        assertEquals(4, hits.size());
        for (double[] h : hits) {
            double d = Math.sqrt(h[0] * h[0] + h[1] * h[1]);
            assertTrue(d >= 5.0 * 0.15 - 1e-9 && d <= 5.0 * 0.75 + 1e-9);
        }
    }

    @Test
    public void noStrikesMeansOnlyShortArcsFromTheCenter() {
        ElectraFloor.Floor f = floor(2L, 2.0, 4, 0);
        assertTrue(f.strikes.isEmpty());
        assertTrue(f.impacts.isEmpty());
        for (ElectraBolts.Bolt b : f.arcs) {
            if (b.depth == 0) {
                assertEquals(10.0, b.pts[0][0], 1e-9);
                assertEquals(-3.0, b.pts[0][2], 1e-9);
            }
        }
    }

    @Test
    public void partialShowsGrowthFromTheStart() {
        ElectraBolts.Bolt arc = floor(4L, 4.0, 6, 2).arcs.get(0);
        assertEquals(2, ElectraFloor.partial(arc, 0.0).pts.length);
        assertEquals(arc.pts.length, ElectraFloor.partial(arc, 1.0).pts.length);
        int prev = 0;
        for (double fr = 0.0; fr <= 1.0; fr += 0.1) {
            int n = ElectraFloor.partial(arc, fr).pts.length;
            assertTrue(n >= prev);
            prev = n;
        }
        assertEquals(arc.pts[0][0], ElectraFloor.partial(arc, 0.3).pts[0][0], 0.0);
    }

    @Test
    public void floorTimingStartsAndEndsAtZeroWithoutJumps() {
        assertEquals(0.0, ElectraLook.floorGain(0.0), 1e-9);
        assertEquals(0.0, ElectraLook.floorGain(ElectraLook.TOTAL_SECONDS), 1e-9);
        double prev = 0.0;
        for (double t = 1.0 / 60; t < ElectraLook.TOTAL_SECONDS + 0.1; t += 1.0 / 60) {
            double g = ElectraLook.floorGain(t);
            assertTrue("jump at " + t, Math.abs(g - prev) < 0.7);
            prev = g;
        }
        assertEquals(1.0, ElectraLook.floorReveal(0.3), 1e-9);
        assertEquals(0.0, ElectraLook.floorReveal(0.0), 1e-9);
        assertTrue(ElectraLook.floorStrikes(0.1, 3, 1L, 5L) >= 2);
        assertEquals(0, ElectraLook.floorStrikes(ElectraLook.BALL_SECONDS + 0.01, 3, 1L, 5L));
        assertTrue(ElectraLook.floorChargeArcs(0.0) >= 1 && ElectraLook.floorChargeArcs(1.0) <= 6);
    }
}
