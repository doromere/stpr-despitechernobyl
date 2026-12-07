package ru.despitechernobyl.core.pda;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Тесты процедурной инерции ПДА (PdaInertia) и точного 3D-рейкаста экрана (PdaScreenMath). */
public class PdaInertiaAndScreenTest {

    @Test
    public void inertiaReactsToLookStrafeLandingAndAttenuatesInZoom() {
        PdaInertia inertia = new PdaInertia();
        // Поворот мыши вправо + стрейф вправо
        for (int i = 0; i < 10; i++) {
            inertia.update(0.016, 4.0, 2.0, 1.0, 0.0, 0.22, 0.0, true, false);
        }
        double handX = Math.abs(inertia.offsetX(0.0, 1.0));
        double zoomX = Math.abs(inertia.offsetX(1.0, 1.0));
        double handRoll = inertia.rollDeg(0.0, 1.0);
        assertTrue("Expected noticeable look/strafe lag in hand", handX > 0.005);
        assertTrue("Expected zoom to attenuate inertia strongly", zoomX < handX * 0.12);
        assertTrue("Expected negative roll on right strafe", handRoll < -0.5);

        // Приземление после падения даёт импульс вниз, затем затухает к 0
        inertia.update(0.016, 0, 0, 0, 0, 0, -0.5, false, false);
        inertia.update(0.016, 0, 0, 0, 0, 0, -0.5, true, false);
        inertia.update(0.032, 0, 0, 0, 0, 0, 0.0, true, false);
        assertTrue("Landing should push hands down", inertia.offsetY(0.0, 1.0) < -0.004);

        // Урон даёт импульс, не ломая матрицу
        inertia.triggerDamageImpulse();
        inertia.update(0.02, 0, 0, 0, 0, 0, 0, true, false);
        float[] mat = new float[16];
        inertia.writeMatrix(0.0, 1.0, mat);
        assertEquals(1.0F, mat[15], 1e-6F);
    }

    @Test
    public void raycastHitsCenterAndCornersAccurately() {
        // Экран строго перед камерой на z = -0.5, ширина 0.4 (-0.2..+0.2), высота 0.2 (-0.1..+0.1)
        float[] corners = new float[] {
                -0.2F,  0.1F, -0.5F, // TL
                 0.2F,  0.1F, -0.5F, // TR
                 0.2F, -0.1F, -0.5F, // BR
                -0.2F, -0.1F, -0.5F  // BL
        };
        double fovY = 60.0;
        double aspect = 16.0 / 9.0;

        // Центр экрана (ndc 0, 0) -> (u = 0.5, v = 0.5)
        PdaScreenMath.Hit center = PdaScreenMath.raycast(0.0, 0.0, fovY, aspect, 0.0, 0.0, corners);
        assertTrue(center.inside);
        assertEquals(0.5F, center.u, 1e-4F);
        assertEquals(0.5F, center.v, 1e-4F);

        // Вычисляем NDC точки (x=-0.1, y=+0.05, z=-0.5) => u=0.25, v=0.25 (четверть от левого верхнего)
        double tanHalf = Math.tan(Math.toRadians(fovY * 0.5));
        double ndcX = (-0.1 / 0.5) / (aspect * tanHalf);
        double ndcY = (0.05 / 0.5) / tanHalf;
        PdaScreenMath.Hit quarter = PdaScreenMath.raycast(ndcX, ndcY, fovY, aspect, 0.0, 0.0, corners);
        assertTrue(quarter.inside);
        assertEquals(0.25F, quarter.u, 1e-4F);
        assertEquals(0.25F, quarter.v, 1e-4F);

        // С учётом проекционного сдвига shiftX/shiftY
        PdaScreenMath.Hit shifted = PdaScreenMath.raycast(ndcX + 0.12, ndcY - 0.07, fovY, aspect, 0.12, -0.07, corners);
        assertTrue(shifted.inside);
        assertEquals(0.25F, shifted.u, 1e-4F);
        assertEquals(0.25F, shifted.v, 1e-4F);

        // Мимо экрана (далеко в угол)
        PdaScreenMath.Hit miss = PdaScreenMath.raycast(0.95, 0.95, fovY, aspect, 0.0, 0.0, corners);
        assertFalse(miss.inside);
    }

    @Test
    public void transformCornersAppliesTranslationMatrix() {
        float[] mat = new float[] {
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, 0,
                0.01F, 0.05F, 0.165F, 1
        };
        float[] local = new float[] {
                -0.16F,  0.05F, -0.485F,
                 0.14F,  0.05F, -0.485F,
                 0.14F, -0.15F, -0.485F,
                -0.16F, -0.15F, -0.485F
        };
        float[] out = new float[12];
        PdaScreenMath.transformCorners(mat, local, out);
        assertEquals(-0.15F, out[0], 1e-5F);
        assertEquals(0.10F, out[1], 1e-5F);
        assertEquals(-0.320F, out[2], 1e-5F);
    }
}
