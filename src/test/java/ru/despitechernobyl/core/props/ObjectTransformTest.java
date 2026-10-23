package ru.despitechernobyl.core.props;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ObjectTransformTest {

    private static final double[] BOX = {0.28, 0.0, 0.06, 0.72, 0.24, 0.94}; // длинный низкий ящик

    @Test
    public void identityKeepsPointsAndBounds() {
        assertTrue(ObjectTransform.IDENTITY.isIdentity());
        assertArrayEquals(new double[] {0.3, 0.1, 0.8}, ObjectTransform.IDENTITY.apply(0.3, 0.1, 0.8), 1e-9);
        assertArrayEquals(BOX, ObjectTransform.IDENTITY.boundsOf(BOX), 1e-9);
    }

    @Test
    public void valuesAreClampedAndAnglesWrapped() {
        ObjectTransform t = new ObjectTransform(100, 0, Double.NaN, 450, -200, 720, 5, -5, Double.NaN);
        assertEquals(ObjectTransform.MAX_SCALE, t.getScaleX(), 1e-12);
        assertEquals(ObjectTransform.MIN_SCALE, t.getScaleY(), 1e-12);
        assertEquals(1.0, t.getScaleZ(), 1e-12);
        assertEquals(90.0, t.getYaw(), 1e-9);
        assertEquals(160.0, t.getPitch(), 1e-9);
        assertEquals(0.0, t.getRoll(), 1e-9);
        assertEquals(1.0, t.getOffsetX(), 1e-12);
        assertEquals(-1.0, t.getOffsetY(), 1e-12);
        assertEquals(0.0, t.getOffsetZ(), 1e-12);
        assertFalse(t.isIdentity());
    }

    @Test
    public void rotationAboutBaseCenterTurnsLongBoxSideways() {
        double[] b = new ObjectTransform(1, 1, 1, 90, 0, 0, 0, 0, 0).boundsOf(BOX);
        // ящик был длинным по z (0.88) и узким по x (0.44): после поворота на 90 градусов наоборот
        assertEquals(0.88, b[3] - b[0], 1e-9);
        assertEquals(0.44, b[5] - b[2], 1e-9);
        assertEquals(0.24, b[4] - b[1], 1e-9);
    }

    @Test
    public void scaleGrowsAboutBaseCenterAndIsCutByBlock() {
        double[] b = new ObjectTransform(0.5, 0.5, 0.5, 0, 0, 0, 0, 0, 0).boundsOf(BOX);
        assertEquals(0.22, b[3] - b[0], 1e-9);
        assertEquals(0.12, b[4] - b[1], 1e-9);
        double[] big = new ObjectTransform(3, 3, 3, 0, 0, 0, 0, 0, 0).boundsOf(BOX);
        for (double v : big) {
            assertTrue(v >= 0.0 && v <= 1.0);
        }
    }

    @Test
    public void offsetMovesTheBox() {
        double[] b = new ObjectTransform(1, 1, 1, 0, 0, 0, 0.1, 0.2, 0).boundsOf(BOX);
        assertEquals(0.38, b[0], 1e-9);
        assertEquals(0.2, b[1], 1e-9);
        assertEquals(0.44, b[4], 1e-9);
    }

    @Test
    public void arrayRoundTrip() {
        ObjectTransform t = new ObjectTransform(1.5, 1.2, 0.8, 33, 10, -5, 0.1, 0.0, -0.2);
        assertEquals(t, ObjectTransform.fromArray(t.toArray()));
        assertEquals(ObjectTransform.IDENTITY, ObjectTransform.fromArray(null));
        assertEquals(ObjectTransform.IDENTITY, ObjectTransform.fromArray(new double[0]));
    }

    @Test
    public void flatBoxStaysHittable() {
        double[] b = new ObjectTransform(1, 0.1, 1, 0, 0, 0, 0, 0, 0).boundsOf(new double[] {0, 0, 0, 1, 0.1, 1});
        assertTrue(b[4] - b[1] >= 0.05 - 1e-9);
    }
}
