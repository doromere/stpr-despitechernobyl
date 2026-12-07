package ru.despitechernobyl.core.ui;

import org.junit.Test;

import static org.junit.Assert.*;

public class CompassMathTest {

    @Test
    public void minecraftYawMapsToStandardCompassAzimuth() {
        // Minecraft: 0 = Юг, 90 = Запад, 180 / -180 = Север, -90 / 270 = Восток
        assertEquals(180.0, CompassMath.yawToAzimuth(0.0F), 0.001);
        assertEquals(270.0, CompassMath.yawToAzimuth(90.0F), 0.001);
        assertEquals(0.0, CompassMath.yawToAzimuth(180.0F), 0.001);
        assertEquals(0.0, CompassMath.yawToAzimuth(-180.0F), 0.001);
        assertEquals(90.0, CompassMath.yawToAzimuth(-90.0F), 0.001);
    }

    @Test
    public void angleDeltaWrapsAcrossZeroAndCardinalsMatch() {
        assertEquals(20.0, CompassMath.angleDelta(10.0, 350.0), 0.001);
        assertEquals(-20.0, CompassMath.angleDelta(350.0, 10.0), 0.001);

        assertEquals("С", CompassMath.cardinalLabel(0, true));
        assertEquals("СВ", CompassMath.cardinalLabel(45, true));
        assertEquals("В", CompassMath.cardinalLabel(90, true));
        assertEquals("Ю", CompassMath.cardinalLabel(180, true));
        assertEquals("З", CompassMath.cardinalLabel(270, true));
        assertEquals("N", CompassMath.cardinalLabel(0, false));
        assertNull(CompassMath.cardinalLabel(15, true));

        assertTrue(CompassMath.isMainCardinal(0));
        assertTrue(CompassMath.isMainCardinal(270));
        assertFalse(CompassMath.isMainCardinal(45));
    }

    @Test
    public void formatAndEdgeFadeWorkSmoothly() {
        assertEquals("015\u00B0", CompassMath.formatAzimuth(15.2));
        assertEquals("000\u00B0", CompassMath.formatAzimuth(359.8));
        assertEquals(1.0, CompassMath.edgeFade(0.0), 0.001);
        assertEquals(1.0, CompassMath.edgeFade(0.7), 0.001);
        assertTrue(CompassMath.edgeFade(0.86) > 0.0 && CompassMath.edgeFade(0.86) < 1.0);
        assertEquals(0.0, CompassMath.edgeFade(1.0), 0.001);
    }
}
