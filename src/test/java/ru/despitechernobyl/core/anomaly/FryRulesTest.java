package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FryRulesTest {

    @Test
    public void zoneIsTallBecauseTheFlameColumnIsTall() {
        assertTrue(FryRules.inZone(1.0, 0.0, 0.0, 2.0));
        assertTrue(FryRules.inZone(0.0, 3.4, 0.0, 2.0)); // выше, чем у других аномалий
        assertFalse(FryRules.inZone(0.0, 3.6, 0.0, 2.0));
        assertFalse(FryRules.inZone(2.1, 0.0, 0.0, 2.0));
        assertFalse(FryRules.inZone(0.0, -0.6, 0.0, 2.0));
    }

    @Test
    public void pulseCountMatchesTheBurnTime() {
        assertEquals(6, FryRules.pulses(26)); // 1.3 с: удары в тики 0, 5, 10, 15, 20, 25
        assertEquals(1, FryRules.pulses(1));
        assertEquals(1, FryRules.pulses(0));
        assertEquals(2, FryRules.pulses(6));
    }

    @Test
    public void allPulsesTogetherDealTheTotalWithoutProtection() {
        int pulses = FryRules.pulses(26);
        double sum = 0.0;
        for (int i = 0; i < pulses; i++) {
            sum += FryRules.pulseDamage(10.0, pulses, 0.0, 3);
        }
        assertEquals(10.0, sum, 1e-9);
    }

    @Test
    public void thermalProtectionCutsFireLikeOtherHazards() {
        // рейтинг 150 из 300 (уровень 3): проходит половина
        assertEquals(5.0, FryRules.pulseDamage(10.0, 1, 150.0, 3), 1e-9);
        assertEquals(0.0, FryRules.pulseDamage(10.0, 1, 300.0, 3), 1e-9);
        assertEquals(0.0, FryRules.pulseDamage(10.0, 1, 999.0, 3), 1e-9);
        // гермокостюм с жаром 100 против уровня 3: проходит две трети
        assertEquals(10.0 * (1.0 - 100.0 / 300.0), FryRules.pulseDamage(10.0, 1, 100.0, 3), 1e-9);
        assertEquals(0.0, FryRules.pulseDamage(0.0, 6, 0.0, 3), 1e-9);
    }

    @Test
    public void burnTimeShrinksWithProtectionAndVanishesWhenFullyProtected() {
        assertEquals(4, FryRules.burnSeconds(4.0, 0.0, 3));
        assertEquals(2, FryRules.burnSeconds(4.0, 150.0, 3));
        assertEquals(0, FryRules.burnSeconds(4.0, 300.0, 3));
        assertEquals(0, FryRules.burnSeconds(0.0, 0.0, 3));
        assertEquals(0, FryRules.burnSeconds(1.0, 250.0, 3)); // остаётся 1/6 секунды: округляется в ноль
    }
}
