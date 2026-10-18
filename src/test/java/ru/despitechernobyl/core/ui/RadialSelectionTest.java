package ru.despitechernobyl.core.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RadialSelectionTest {

    @Test
    public void centerIsDeadZone() {
        assertEquals(-1, RadialSelection.sectorAt(0, 0, 6, 40));
        assertEquals(-1, RadialSelection.sectorAt(20, -20, 6, 40));
        assertEquals(0, RadialSelection.sectorAt(0, -60, 6, 40));
    }

    @Test
    public void sectorsGoClockwiseStartingFromTop() {
        // 6 секторов по 60 градусов; нулевой смотрит вверх
        assertEquals(0, RadialSelection.sectorAt(0, -100, 6, 10)); // вверх
        assertEquals(1, RadialSelection.sectorAt(87, -50, 6, 10)); // вправо-вверх (60 градусов)
        assertEquals(2, RadialSelection.sectorAt(87, 50, 6, 10)); // вправо-вниз
        assertEquals(3, RadialSelection.sectorAt(0, 100, 6, 10)); // вниз
        assertEquals(4, RadialSelection.sectorAt(-87, 50, 6, 10));
        assertEquals(5, RadialSelection.sectorAt(-87, -50, 6, 10));
    }

    @Test
    public void sectorBordersAreSymmetricAroundTheCenterAngle() {
        for (int sectors = 5; sectors <= 8; sectors++) {
            for (int i = 0; i < sectors; i++) {
                double a = RadialSelection.centerAngle(i, sectors);
                double dx = Math.sin(a) * 100;
                double dy = -Math.cos(a) * 100;
                assertEquals("центр сектора " + i + " из " + sectors, i, RadialSelection.sectorAt(dx, dy, sectors, 10));
                double half = Math.PI / sectors * 0.9; // чуть внутри границы
                assertEquals(i, RadialSelection.sectorAt(Math.sin(a + half) * 100, -Math.cos(a + half) * 100, sectors, 10));
                assertEquals(i, RadialSelection.sectorAt(Math.sin(a - half) * 100, -Math.cos(a - half) * 100, sectors, 10));
            }
        }
    }

    @Test
    public void badInputGivesNothing() {
        assertEquals(-1, RadialSelection.sectorAt(100, 100, 0, 10));
    }
}
