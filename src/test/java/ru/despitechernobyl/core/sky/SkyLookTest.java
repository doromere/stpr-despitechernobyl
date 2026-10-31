package ru.despitechernobyl.core.sky;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SkyLookTest {

    @Test
    public void rotationWrapsAndIsContinuous() {
        double prev = SkyLook.rotationDegrees(0, 0.0, 1.0);
        assertEquals(0.0, prev, 1e-9);
        for (int i = 1; i < 2000; i++) {
            double now = SkyLook.rotationDegrees(i / 20, (i % 20) / 20.0, 1.0);
            double d = now - prev;
            if (d < 0) {
                d += 360.0; // переход через полный оборот
            }
            assertTrue("рывок поворота " + d, d < 0.1);
            prev = now;
        }
        assertEquals(0.0, SkyLook.rotationDegrees((long) SkyLook.TURN_TICKS, 0.0, 1.0), 1e-6);
    }

    @Test
    public void rotationSpeedScales() {
        assertEquals(2.0 * SkyLook.rotationDegrees(1000, 0.0, 1.0), SkyLook.rotationDegrees(1000, 0.0, 2.0), 1e-9);
        assertEquals(0.0, SkyLook.rotationDegrees(12345, 0.5, 0.0), 1e-9);
    }

    @Test
    public void brightnessGoesFromNightToDayMonotonically() {
        assertEquals(0.12, SkyLook.brightness(0.0, 0.12, 1.0), 1e-9);
        assertEquals(1.0, SkyLook.brightness(1.0, 0.12, 1.0), 1e-9);
        double prev = -1.0;
        for (int i = 0; i <= 100; i++) {
            double b = SkyLook.brightness(i / 100.0, 0.12, 1.0);
            assertTrue(b >= prev);
            prev = b;
        }
        assertEquals(0.5, SkyLook.brightness(1.0, 0.1, 0.5), 1e-9);
        assertEquals(0.0, SkyLook.brightness(0.3, 0.0, 0.0), 1e-9);
    }

    @Test
    public void nightIsBluerThanDay() {
        double[] night = SkyLook.tint(0.0);
        double[] day = SkyLook.tint(1.0);
        assertEquals(1.0, day[0], 1e-9);
        assertEquals(1.0, day[1], 1e-9);
        assertEquals(1.0, day[2], 1e-9);
        assertTrue(night[0] < night[2]);
        assertTrue(night[1] < night[2]);
    }

    @Test
    public void fadeIsSmoothFromZeroToOne() {
        assertEquals(0.0, SkyLook.fade(0.0), 1e-9);
        assertEquals(0.0, SkyLook.fade(-5.0), 1e-9);
        assertEquals(1.0, SkyLook.fade(SkyLook.FADE_SECONDS), 1e-9);
        assertEquals(1.0, SkyLook.fade(100.0), 1e-9);
        double prev = 0.0;
        for (int i = 1; i <= 400; i++) {
            double f = SkyLook.fade(i * SkyLook.FADE_SECONDS / 400.0);
            assertTrue(f >= prev);
            assertTrue(f - prev < 0.02);
            prev = f;
        }
    }

    @Test
    public void uvKeepsAwayFromEdges() {
        double[] a = SkyLook.faceUv(-1, -1, 0.001);
        double[] b = SkyLook.faceUv(1, 1, 0.001);
        assertEquals(0.001, a[0], 1e-9);
        assertEquals(0.001, a[1], 1e-9);
        assertEquals(0.999, b[0], 1e-9);
        assertEquals(0.999, b[1], 1e-9);
    }
}
