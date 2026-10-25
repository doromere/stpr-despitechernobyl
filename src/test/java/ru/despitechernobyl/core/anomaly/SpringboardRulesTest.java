package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpringboardRulesTest {

    @Test
    public void radiusIsClampedAndCycles() {
        assertEquals(1, SpringboardRules.clampRadius(-5));
        assertEquals(8, SpringboardRules.clampRadius(99));
        assertEquals(3, SpringboardRules.nextRadius(2));
        assertEquals(1, SpringboardRules.nextRadius(8));
    }

    @Test
    public void zoneIsACylinderOnTheGround() {
        assertTrue(SpringboardRules.inside(0, 0, 0, 2));
        assertTrue(SpringboardRules.inside(1.4, 1.0, 1.4, 2)); // по диагонали 1.98 < 2
        assertFalse(SpringboardRules.inside(2.1, 0, 0, 2));
        assertFalse(SpringboardRules.inside(0, 2.5, 0, 2)); // слишком высоко
        assertFalse(SpringboardRules.inside(0, -1.0, 0, 2)); // глубоко под маркером
        assertTrue(SpringboardRules.inside(0, -0.4, 0, 2));
    }

    @Test
    public void cooldownInTicks() {
        assertEquals(40, SpringboardRules.cooldownTicks(2.0));
        assertEquals(1, SpringboardRules.cooldownTicks(0.0));
    }

    @Test
    public void fasterThrowGoesHigher() {
        double low = SpringboardRules.apexHeight(0.6);
        double mid = SpringboardRules.apexHeight(1.0);
        double high = SpringboardRules.apexHeight(1.4);
        assertTrue(low > 1.0 && low < mid && mid < high);
        assertTrue(mid > 5.0 && mid < 12.0); // скорость 1.0 это примерно 8 блоков
    }
}
