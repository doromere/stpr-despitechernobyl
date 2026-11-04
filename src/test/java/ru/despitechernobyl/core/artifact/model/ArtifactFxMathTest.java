package ru.despitechernobyl.core.artifact.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class ArtifactFxMathTest {

    private static ArtifactFx sparksFx() {
        return new ArtifactFx.Builder().sparks(10, 0.06, 0.8, 0.45, 1.5).build();
    }

    private static ArtifactFx arcsFx() {
        return new ArtifactFx.Builder().arcs(3, 0.75, 1.0, 1.0).build();
    }

    @Test
    public void hashIsDeterministicAndInRange() {
        double a = ArtifactFxMath.hash01(42L, 1, 2, 3);
        assertEquals(a, ArtifactFxMath.hash01(42L, 1, 2, 3), 0.0);
        assertTrue(a >= 0.0 && a < 1.0);
        Set<Double> seen = new HashSet<>();
        double sum = 0.0;
        for (int i = 0; i < 2000; i++) {
            double v = ArtifactFxMath.hash01(7L, i, i * 3, 5);
            assertTrue(v >= 0.0 && v < 1.0);
            sum += v;
            seen.add(v);
        }
        assertTrue("values should be spread out", seen.size() > 1990);
        assertEquals("mean about a half", 0.5, sum / 2000.0, 0.05);
    }

    @Test
    public void breatheStaysInItsRangeAndNoAmountMeansOne() {
        assertEquals(1.0, ArtifactFxMath.breathe(0.0, 0.5, 3.3, 1L), 0.0);
        assertEquals(1.0, ArtifactFxMath.breathe(0.4, 0.0, 3.3, 1L), 0.0);
        double min = 9.0;
        double max = -9.0;
        for (int i = 0; i < 400; i++) {
            double v = ArtifactFxMath.breathe(0.4, 0.5, i * 0.05, 5L);
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        assertTrue(min >= 0.6 - 1e-9 && max <= 1.0 + 1e-9);
        assertTrue("it really changes", max - min > 0.35);
    }

    @Test
    public void sparksAreDeterministicBoundedAndFadeInAndOut() {
        ArtifactFx fx = sparksFx();
        ArtifactFxMath.Spark a = new ArtifactFxMath.Spark();
        ArtifactFxMath.Spark b = new ArtifactFxMath.Spark();
        for (int i = 0; i < fx.getSparkCount(); i++) {
            for (int step = 0; step < 300; step++) {
                double t = step * 0.1;
                ArtifactFxMath.spark(fx, 99L, i, t, 1.0, a);
                ArtifactFxMath.spark(fx, 99L, i, t, 1.0, b);
                assertEquals(a.x, b.x, 0.0);
                assertEquals(a.y, b.y, 0.0);
                assertTrue("alpha " + a.alpha, a.alpha >= 0.0 && a.alpha <= 1.0);
                assertTrue("size " + a.size, a.size > 0.0 && a.size <= 0.06 * 1.4 + 1e-9);
                assertTrue("horizontal reach " + Math.hypot(a.x, a.z), Math.hypot(a.x, a.z) <= 0.45 * 1.2);
                assertTrue("height " + a.y, a.y >= 0.0 && a.y <= 1.0 + 0.8 * 1.4 + 1e-9);
            }
        }
        // за жизнь искра проходит через яркость и тьму (рождается и гаснет), а разные искры в один момент не совпадают
        double min = 2.0;
        double max = -1.0;
        for (int step = 0; step < 400; step++) {
            ArtifactFxMath.spark(fx, 99L, 0, step * 0.02, 1.0, a);
            min = Math.min(min, a.alpha);
            max = Math.max(max, a.alpha);
        }
        assertTrue(min < 0.05 && max > 0.95);
        ArtifactFxMath.spark(fx, 99L, 0, 3.0, 1.0, a);
        ArtifactFxMath.spark(fx, 99L, 1, 3.0, 1.0, b);
        assertTrue(a.x != b.x || a.y != b.y);
    }

    @Test
    public void differentArtifactsHaveDifferentSparkPositions() {
        ArtifactFx fx = sparksFx();
        ArtifactFxMath.Spark a = new ArtifactFxMath.Spark();
        ArtifactFxMath.Spark b = new ArtifactFxMath.Spark();
        ArtifactFxMath.spark(fx, 1L, 0, 5.0, 1.0, a);
        ArtifactFxMath.spark(fx, 2L, 0, 5.0, 1.0, b);
        assertTrue(a.x != b.x || a.y != b.y || a.z != b.z);
    }

    @Test
    public void arcsFlashRarelyAndShortAndChangeShapeWhileFlashing() {
        ArtifactFx fx = arcsFx();
        ArtifactFxMath.Flash flash = new ArtifactFxMath.Flash();
        int lit = 0;
        int total = 20000; // 200 секунд по 0.01 с
        Set<Long> shapes = new HashSet<>();
        for (int step = 0; step < total; step++) {
            ArtifactFxMath.Flash f = ArtifactFxMath.arc(fx, 5L, 0, step * 0.01, flash);
            if (f != null) {
                lit++;
                shapes.add(f.shape);
                assertTrue("brightness " + f.brightness, f.brightness > 0.0 && f.brightness <= 1.0);
            }
        }
        double duty = lit / (double) total;
        assertTrue("an arc should flash a small part of the time, was " + duty, duty > 0.04 && duty < 0.30);
        assertTrue("shape should change during a flash and between flashes", shapes.size() > 100);
        // одна и та же секунда: тот же результат
        ArtifactFxMath.Flash a = ArtifactFxMath.arc(fx, 5L, 1, 12.34, new ArtifactFxMath.Flash());
        ArtifactFxMath.Flash b = ArtifactFxMath.arc(fx, 5L, 1, 12.34, new ArtifactFxMath.Flash());
        assertEquals(a == null, b == null);
        if (a != null) {
            assertEquals(a.shape, b.shape);
        }
    }

    @Test
    public void arcShapeIsDeterministicAndReachesAboutItsLength() {
        double[] center = {0.0, 0.5, 0.0};
        List<double[][]> one = ArtifactFxMath.arcShape(12345L, center, 0.75);
        List<double[][]> two = ArtifactFxMath.arcShape(12345L, center, 0.75);
        assertEquals(one.size(), two.size());
        assertTrue(one.size() == 1 || one.size() == 2);
        double[][] main = one.get(0);
        assertEquals(9, main.length);
        for (int i = 0; i < main.length; i++) {
            for (int k = 0; k < 3; k++) {
                assertEquals(main[i][k], two.get(0)[i][k], 0.0);
                assertFalse(Double.isNaN(main[i][k]) || Double.isInfinite(main[i][k]));
            }
        }
        double[] end = main[main.length - 1];
        double reach = Math.sqrt(Math.pow(end[0] - center[0], 2) + Math.pow(end[1] - center[1], 2) + Math.pow(end[2] - center[2], 2));
        assertTrue("arc reach " + reach, reach > 0.4 && reach < 1.3);
        // у разных зёрен форма разная
        assertTrue(ArtifactFxMath.arcShape(1L, center, 0.75).get(0)[8][0] != ArtifactFxMath.arcShape(2L, center, 0.75).get(0)[8][0]);
    }

    @Test
    public void somethingBranchesAndSometimesNot() {
        int branched = 0;
        for (long s = 0; s < 400; s++) {
            if (ArtifactFxMath.arcShape(s, new double[] {0, 0, 0}, 0.7).size() == 2) {
                branched++;
            }
        }
        assertTrue("about half should branch, was " + branched, branched > 120 && branched < 280);
    }

    @Test
    public void fxBuilderClampsAndReportsWhatIsOn() {
        assertTrue(ArtifactFx.NONE.isEmpty());
        ArtifactFx fx = new ArtifactFx.Builder().sparks(500, 0.05, 1, 1, 0.0).arcs(99, 0.5, 0.0, 5.0).opacity(0.0, 0, 0, false)
                .halo(2.0, 3.0, 0.2, 0.5).build();
        assertEquals(ArtifactFx.MAX_SPARKS, fx.getSparkCount());
        assertEquals(ArtifactFx.MAX_ARCS, fx.getArcCount());
        assertEquals(1.0, fx.getHaloAlpha(), 0.0);
        assertTrue("life has a lower limit", fx.getSparkLife() >= 0.2);
        assertTrue("period has a lower limit", fx.getArcPeriod() >= 0.1);
        assertEquals("opacity 0 in the file means not set", 1.0, fx.getOpacity(), 0.0);
        assertFalse(fx.hasTranslucency());
        assertTrue(fx.hasHalo() && fx.hasSparks() && fx.hasArcs());
        assertFalse(fx.hasGround());
        assertFalse(fx.isEmpty());
        assertNotNull(fx.getColor());
        assertTrue(new ArtifactFx.Builder().opacity(0.6, 0, 0, false).build().hasTranslucency());
    }
}
