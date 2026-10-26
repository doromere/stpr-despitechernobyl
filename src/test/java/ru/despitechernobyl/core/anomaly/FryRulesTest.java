package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FryRulesTest {

    /** Горение по умолчанию: 4 с в полную силу и 2.5 с угасания. */
    private static final int FLAME = 80;
    private static final int FADE = 50;

    @Test
    public void zoneIsTallBecauseTheFlameColumnIsTall() {
        assertTrue(FryRules.inZone(1.0, 0.0, 0.0, 2.0));
        assertTrue(FryRules.inZone(0.0, 3.4, 0.0, 2.0)); // выше, чем у других аномалий
        assertFalse(FryRules.inZone(0.0, 3.6, 0.0, 2.0));
        assertFalse(FryRules.inZone(2.1, 0.0, 0.0, 2.0));
        assertFalse(FryRules.inZone(0.0, -0.6, 0.0, 2.0));
    }

    @Test
    public void flameBurnsAtFullStrengthThenDiesDownSmoothly() {
        assertEquals(0.0, FryRules.strength(-0.1, 4.0, 2.5), 0.0);
        assertEquals(1.0, FryRules.strength(0.0, 4.0, 2.5), 0.0);
        assertEquals(1.0, FryRules.strength(4.0, 4.0, 2.5), 0.0);
        assertEquals(0.5, FryRules.strength(5.25, 4.0, 2.5), 1e-9); // середина угасания
        assertEquals(0.0, FryRules.strength(6.5, 4.0, 2.5), 0.0);
        assertEquals(0.0, FryRules.strength(9.0, 4.0, 2.5), 0.0);
        // без угасания пламя обрывается сразу после горения
        assertEquals(1.0, FryRules.strength(4.0, 4.0, 0.0), 0.0);
        assertEquals(0.0, FryRules.strength(4.01, 4.0, 0.0), 0.0);
        // спуск монотонный и без скачков
        double prev = 1.0;
        for (double t = 4.0; t <= 6.5; t += 1.0 / 60.0) {
            double s = FryRules.strength(t, 4.0, 2.5);
            assertTrue("rises at t=" + t, s <= prev + 1e-12);
            assertTrue("jump at t=" + t, prev - s < 0.06);
            prev = s;
        }
    }

    @Test
    public void pulseCountMatchesTheBurnTime() {
        assertEquals(26, FryRules.pulses(FLAME + FADE)); // 6.5 с: удары в тики 0, 5, ..., 125
        assertEquals(1, FryRules.pulses(1));
        assertEquals(1, FryRules.pulses(0));
        assertEquals(2, FryRules.pulses(6));
    }

    @Test
    public void pulsesAreEqualWhileBurningFullyAndWeakerWhileDyingDown() {
        assertEquals(1.0, FryRules.pulseStrength(0, FLAME, FADE), 0.0);
        assertEquals(1.0, FryRules.pulseStrength(15, FLAME, FADE), 0.0); // тик 75, ещё горит в полную силу
        assertEquals(1.0, FryRules.pulseStrength(16, FLAME, FADE), 0.0); // тик 80, конец полной силы
        double last = FryRules.pulseStrength(25, FLAME, FADE);
        assertTrue(last >= 0.0 && last < 0.05); // тик 125: пламя почти погасло
        assertTrue(FryRules.pulseStrength(20, FLAME, FADE) < FryRules.pulseStrength(18, FLAME, FADE));
    }

    @Test
    public void allPulsesTogetherDealTheTotalWithoutProtection() {
        int pulses = FryRules.pulses(FLAME + FADE);
        double weights = FryRules.weightSum(FLAME, FADE);
        double sum = 0.0;
        for (int i = 0; i < pulses; i++) {
            sum += FryRules.pulseDamage(10.0, FryRules.pulseStrength(i, FLAME, FADE), weights, 0.0, 3);
        }
        assertEquals(10.0, sum, 1e-9);
        // удар в полную силу сильнее последнего, догорающего
        assertTrue(FryRules.pulseDamage(10.0, 1.0, weights, 0.0, 3) > FryRules.pulseDamage(10.0, 0.2, weights, 0.0, 3) * 4.0);
    }

    @Test
    public void withoutFadeAllPulsesAreEqual() {
        int pulses = FryRules.pulses(26);
        double weights = FryRules.weightSum(26, 0);
        assertEquals(pulses, weights, 1e-9);
        assertEquals(10.0 / pulses, FryRules.pulseDamage(10.0, 1.0, weights, 0.0, 3), 1e-9);
    }

    @Test
    public void thermalProtectionCutsFireLikeOtherHazards() {
        // рейтинг 150 из 300 (уровень 3): проходит половина
        assertEquals(5.0, FryRules.pulseDamage(10.0, 1.0, 1.0, 150.0, 3), 1e-9);
        assertEquals(0.0, FryRules.pulseDamage(10.0, 1.0, 1.0, 300.0, 3), 1e-9);
        assertEquals(0.0, FryRules.pulseDamage(10.0, 1.0, 1.0, 999.0, 3), 1e-9);
        // гермокостюм с жаром 100 против уровня 3: проходит две трети
        assertEquals(10.0 * (1.0 - 100.0 / 300.0), FryRules.pulseDamage(10.0, 1.0, 1.0, 100.0, 3), 1e-9);
        assertEquals(0.0, FryRules.pulseDamage(0.0, 1.0, 6.0, 0.0, 3), 1e-9);
        assertEquals(0.0, FryRules.pulseDamage(10.0, 0.0, 6.0, 0.0, 3), 1e-9);
        assertEquals(0.0, FryRules.pulseDamage(10.0, 1.0, 0.0, 0.0, 3), 1e-9);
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
