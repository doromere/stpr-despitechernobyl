package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EncumbranceTest {

    private static final CarryProfile BODY = new CarryProfile(40.0, 100.0);
    private static final EncumbranceSettings SET = new EncumbranceSettings(10.0, 0.4); // вместимость 40, предел 50

    @Test
    public void normalUpToCapacity() {
        Encumbrance e = Encumbrance.evaluate(40.0, BODY, SET);
        assertEquals(Encumbrance.Level.NORMAL, e.getLevel());
        assertEquals(1.0, e.getSpeedMultiplier(), 1e-9);
        assertTrue(e.canSprint());
        assertTrue(e.canMove());
    }

    @Test
    public void heavySlowsDownLinearlyAndStopsSprint() {
        Encumbrance mid = Encumbrance.evaluate(45.0, BODY, SET); // середина зоны: (1 + 0.4) / 2
        assertEquals(Encumbrance.Level.HEAVY, mid.getLevel());
        assertEquals(0.7, mid.getSpeedMultiplier(), 1e-9);
        assertFalse(mid.canSprint());
        assertTrue(mid.canMove());
    }

    @Test
    public void speedNeverIncreasesWithWeight() {
        double prev = 2.0;
        for (double w = 0; w <= 60; w += 0.5) {
            double s = Encumbrance.evaluate(w, BODY, SET).getSpeedMultiplier();
            assertTrue(s <= prev + 1e-12);
            prev = s;
        }
    }

    @Test
    public void immobileAtHardLimit() {
        Encumbrance e = Encumbrance.evaluate(50.0, BODY, SET);
        assertEquals(Encumbrance.Level.IMMOBILE, e.getLevel());
        assertEquals(0.0, e.getSpeedMultiplier(), 1e-9);
        assertFalse(e.canMove());
        assertFalse(e.canSprint());
    }

    @Test
    public void backpackRaisesCapacityAndStamina() {
        CarryProfile withPack = CarryProfile.of(40.0, 100.0, 15.0, 20.0);
        assertEquals(55.0, withPack.getCapacity(), 1e-9);
        assertEquals(120.0, withPack.getMaxStamina(), 1e-9);
        assertEquals(Encumbrance.Level.NORMAL, Encumbrance.evaluate(50.0, withPack, SET).getLevel());
    }

    @Test
    public void negativeBackpackBonusIgnored() {
        assertEquals(40.0, CarryProfile.of(40.0, 100.0, -5.0, -5.0).getCapacity(), 1e-9);
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeWeightRejected() {
        Encumbrance.evaluate(-1.0, BODY, SET);
    }

    @Test(expected = IllegalArgumentException.class)
    public void badCapacityRejected() {
        new CarryProfile(0.0, 10.0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void badSettingsRejected() {
        new EncumbranceSettings(10.0, 0.0);
    }

    @Test
    public void defaultsGiveBaseCapacity60AndLimit80() {
        EncumbranceSettings d = EncumbranceSettings.defaults();
        assertEquals(80.0, d.hardLimit(InventoryDefaults.BASE_CAPACITY), 1e-9);
        CarryProfile body = new CarryProfile(InventoryDefaults.BASE_CAPACITY, InventoryDefaults.BASE_STAMINA);
        assertEquals(Encumbrance.Level.NORMAL, Encumbrance.evaluate(60.0, body, d).getLevel());
        assertEquals(Encumbrance.Level.HEAVY, Encumbrance.evaluate(60.1, body, d).getLevel());
        assertEquals(Encumbrance.Level.IMMOBILE, Encumbrance.evaluate(80.0, body, d).getLevel());
    }

    @Test
    public void biggerCapacityRaisesLimitByTheSameAmount() {
        EncumbranceSettings d = EncumbranceSettings.defaults();
        assertEquals(95.0, d.hardLimit(75.0), 1e-9);
    }

    @Test(expected = IllegalArgumentException.class)
    public void bufferMustBePositive() {
        new EncumbranceSettings(0.0, 0.4);
    }
}
