package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PsiWallRulesTest {

    @Test
    public void lengthGrowsWithRadiusAndIsClamped() {
        assertEquals(4.0, PsiWallRules.length(1), 0.0);
        assertEquals(12.0, PsiWallRules.length(3), 0.0);
        assertEquals(32.0, PsiWallRules.length(8), 0.0);
        assertEquals(32.0, PsiWallRules.length(20), 0.0);
        assertEquals(4.0, PsiWallRules.length(-5), 0.0);
    }

    @Test
    public void wallRunsAcrossTheBuildersView() {
        assertEquals(0, PsiWallRules.axisFromYaw(0.0));      // смотрит на юг: стена вдоль X
        assertEquals(0, PsiWallRules.axisFromYaw(180.0));    // на север
        assertEquals(1, PsiWallRules.axisFromYaw(90.0));     // на запад: стена вдоль Z
        assertEquals(1, PsiWallRules.axisFromYaw(-90.0));    // на восток
        assertEquals(1, PsiWallRules.rotate(0));
        assertEquals(0, PsiWallRules.rotate(1));
    }

    @Test
    public void footprintIsCenteredAndOrientedByTheAxis() {
        double[] x = PsiWallRules.footprint(0, 10.5, 20.5, 3);
        assertEquals(4.5, x[0], 1e-9);
        assertEquals(16.5, x[2], 1e-9);
        assertEquals(PsiWallRules.THICKNESS, x[3] - x[1], 1e-9);
        double[] z = PsiWallRules.footprint(1, 10.5, 20.5, 3);
        assertEquals(PsiWallRules.THICKNESS, z[2] - z[0], 1e-9);
        assertEquals(12.0, z[3] - z[1], 1e-9);
    }

    @Test
    public void distortionFadesAtTheEdgesAndIsStrongInTheMiddle() {
        double length = 12.0;
        assertEquals(0.0, PsiWallRules.fade(0.0, 3.0, length), 1e-9);
        assertEquals(0.0, PsiWallRules.fade(length, 3.0, length), 1e-9);
        assertEquals(0.0, PsiWallRules.fade(6.0, 0.0, length), 1e-9);
        assertEquals(0.0, PsiWallRules.fade(6.0, PsiWallRules.HEIGHT, length), 1e-9);
        assertEquals(1.0, PsiWallRules.fade(6.0, 3.0, length), 1e-9);
        double prev = 0.0;
        for (double a = 0.0; a <= 6.0; a += 0.1) {
            double f = PsiWallRules.fade(a, 3.0, length);
            assertTrue(f >= prev - 1e-12);
            prev = f;
        }
    }
}
