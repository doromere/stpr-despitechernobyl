package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KisselRulesTest {

    @Test
    public void zoneIsAFlatCylinder() {
        assertTrue(KisselRules.inZone(0.0, 0.0, 0.0, 2));
        assertTrue(KisselRules.inZone(1.9, 0.9, 0.0, 2));
        assertFalse(KisselRules.inZone(2.1, 0.0, 0.0, 2));
        assertFalse(KisselRules.inZone(0.0, 1.2, 0.0, 2)); // стоящий на ящике выше лужи не вязнет
        assertFalse(KisselRules.inZone(0.0, -0.6, 0.0, 2));
    }

    @Test
    public void damagePerSecondAddsUpAndProtectionCutsIt() {
        double sum = 0.0;
        for (int i = 0; i < 20 / KisselRules.PULSE_TICKS; i++) {
            sum += KisselRules.pulseDamage(2.0, 0.0, 3);
        }
        assertEquals(2.0, sum, 1e-9);
        assertEquals(1.0, KisselRules.pulseDamage(2.0, 0.0, 3), 1e-9); // половина секунды: половина урона секунды
        assertEquals(0.0, KisselRules.pulseDamage(2.0, 300.0, 3), 1e-9); // полная защита
        double part = KisselRules.pulseDamage(2.0, 150.0, 3);
        assertTrue(part > 0.0 && part < 1.0);
        assertEquals(0.0, KisselRules.pulseDamage(0.0, 0.0, 3), 0.0);
    }

    @Test
    public void cyanPuddleBitesHarderThanYellowWithTheSameDefaultsGiven() {
        assertTrue(KisselRules.pulseDamage(4.0, 200.0, 4) > KisselRules.pulseDamage(2.0, 200.0, 3));
    }
}
