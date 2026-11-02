package ru.despitechernobyl.core.emission;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class SkyLightningTest {

    private static final double R = 80.0;

    private static List<SkyLightning.Bolt> make(long seed) {
        return SkyLightning.generate(seed, 0.7, Math.toRadians(65.0), Math.toRadians(-2.0), Math.toRadians(8.0), R);
    }

    @Test
    public void sameSeedGivesTheSameLightning() {
        List<SkyLightning.Bolt> a = make(42L);
        List<SkyLightning.Bolt> b = make(42L);
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).pts.length, b.get(i).pts.length);
            assertEquals(a.get(i).pts[3][0], b.get(i).pts[3][0], 1e-12);
        }
        List<SkyLightning.Bolt> c = make(43L);
        boolean differs = c.size() != a.size() || c.get(0).pts[10][1] != a.get(0).pts[10][1];
        assertTrue(differs);
    }

    @Test
    public void everyPointLiesOnTheSphereAroundTheEye() {
        for (long seed = 1; seed <= 20; seed++) {
            for (SkyLightning.Bolt b : make(seed)) {
                for (double[] p : b.pts) {
                    assertEquals(R, Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]), 1e-6);
                }
            }
        }
    }

    @Test
    public void trunkGoesFromTheCloudDownToTheHorizon() {
        for (long seed = 1; seed <= 20; seed++) {
            SkyLightning.Bolt trunk = make(seed).get(0);
            assertEquals(0, trunk.depth);
            assertEquals(1.0, trunk.power, 1e-12);
            double[] first = trunk.pts[0];
            double[] last = trunk.pts[trunk.pts.length - 1];
            assertEquals(Math.sin(Math.toRadians(65.0)) * R, first[1], 1e-6);
            assertEquals(Math.sin(Math.toRadians(-2.0)) * R, last[1], 1e-6);
            assertTrue("конец ствола ниже начала", last[1] < first[1]);
        }
    }

    @Test
    public void hasBranchesOfDecreasingBrightnessAndBoundedCount() {
        int withBranches = 0;
        for (long seed = 1; seed <= 40; seed++) {
            List<SkyLightning.Bolt> bolts = make(seed);
            assertTrue(bolts.size() >= 1 && bolts.size() <= SkyLightning.MAX_BOLTS);
            if (bolts.size() > 3) {
                withBranches++;
            }
            for (SkyLightning.Bolt b : bolts) {
                assertTrue(b.depth >= 0 && b.depth <= 2);
                assertTrue(b.power > 0.0 && b.power <= 1.0);
                if (b.depth == 2) {
                    assertTrue(b.power < 0.5);
                }
            }
        }
        assertTrue("у большинства молний есть ветви: " + withBranches, withBranches >= 35);
    }

    @Test
    public void azimuthTurnsTheWholeLightning() {
        List<SkyLightning.Bolt> a = SkyLightning.generate(5L, 0.0, 1.0, 0.0, 0.1, R);
        List<SkyLightning.Bolt> b = SkyLightning.generate(5L, Math.PI, 1.0, 0.0, 0.1, R);
        double[] pa = a.get(0).pts[0];
        double[] pb = b.get(0).pts[0];
        assertEquals(pa[0], -pb[0], 1e-6);
        assertEquals(pa[1], pb[1], 1e-6);
        assertEquals(pa[2], -pb[2], 1e-6);
    }
}
