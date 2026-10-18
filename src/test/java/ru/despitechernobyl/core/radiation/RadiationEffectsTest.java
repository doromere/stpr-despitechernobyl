package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RadiationEffectsTest {

    private static final RadiationSettings S = RadiationSettings.defaults();

    private static RadiationEffects at(double dose) {
        return RadiationEffects.at(S, dose);
    }

    @Test
    public void healthyPlayerHasNoEffects() {
        RadiationEffects e = at(0.0);
        assertEquals(1.0, e.getStaminaRegenMultiplier(), 1e-9);
        assertEquals(1.0, e.getStaminaMaxMultiplier(), 1e-9);
        assertEquals(1.0, e.getSprintSpeedMultiplier(), 1e-9);
        assertEquals(0.0, e.getNoise(), 1e-9);
        assertEquals(0.0, e.getSway(), 1e-9);
        assertEquals(0.0, e.getVignette(), 1e-9);
        assertEquals(0.0, e.getDarkness(), 1e-9);
        assertEquals(0.0, e.getPulse(), 1e-9);
        assertEquals(0.0, at(9.9).getNoise(), 1e-9); // ещё ниже порога
    }

    @Test
    public void eachLevelAddsItsOwnEffects() {
        RadiationEffects low = at(15.0);
        assertTrue(low.getStaminaRegenMultiplier() < 1.0);
        assertTrue(low.getNoise() > 0.0);
        assertEquals(1.0, low.getStaminaMaxMultiplier(), 1e-9);
        assertEquals(0.0, low.getSway(), 1e-9);

        RadiationEffects medium = at(40.0);
        assertTrue(medium.getSway() > 0.0);
        assertTrue(medium.getStaminaMaxMultiplier() < 1.0);
        assertEquals(1.0, medium.getSprintSpeedMultiplier(), 1e-9);
        assertEquals(0.0, medium.getVignette(), 1e-9);

        RadiationEffects high = at(70.0);
        assertTrue(high.getSprintSpeedMultiplier() < 1.0);
        assertTrue(high.getVignette() > 0.0);
        assertEquals(0.0, high.getDarkness(), 1e-9);
        assertEquals(0.0, high.getPulse(), 1e-9);

        RadiationEffects lethal = at(95.0);
        assertTrue(lethal.getDarkness() > 0.0);
        assertTrue(lethal.getPulse() >= 0.5);
    }

    @Test
    public void effectsNeverGetBetterWithMoreDose() {
        RadiationEffects prev = at(0.0);
        for (double dose = 0.0; dose <= 100.0; dose += 0.5) {
            RadiationEffects e = at(dose);
            assertTrue(e.getStaminaRegenMultiplier() <= prev.getStaminaRegenMultiplier() + 1e-12);
            assertTrue(e.getStaminaMaxMultiplier() <= prev.getStaminaMaxMultiplier() + 1e-12);
            assertTrue(e.getSprintSpeedMultiplier() <= prev.getSprintSpeedMultiplier() + 1e-12);
            assertTrue(e.getNoise() >= prev.getNoise() - 1e-12);
            assertTrue(e.getSway() >= prev.getSway() - 1e-12);
            assertTrue(e.getVignette() >= prev.getVignette() - 1e-12);
            assertTrue(e.getDarkness() >= prev.getDarkness() - 1e-12);
            assertTrue(e.getPulse() >= prev.getPulse() - 1e-12);
            prev = e;
        }
    }

    @Test
    public void valuesStayInRangeAtTheLimit() {
        RadiationEffects e = at(100.0);
        assertEquals(0.5, e.getStaminaRegenMultiplier(), 1e-9);
        assertEquals(0.6, e.getStaminaMaxMultiplier(), 1e-9);
        assertEquals(0.75, e.getSprintSpeedMultiplier(), 1e-9);
        assertEquals(1.0, e.getNoise(), 1e-9);
        assertEquals(1.0, e.getDarkness(), 1e-9);
        assertEquals(125.0, e.getPulseBpm(), 1e-9);
        RadiationEffects over = at(500.0);
        assertEquals(1.0, over.getDarkness(), 1e-9); // больше предела то же, что предел
        assertEquals(0.0, at(Double.NaN).getNoise(), 1e-9);
    }

    @Test
    public void pulseStartsAt70BpmOnTheLethalThreshold() {
        assertEquals(70.0, at(90.0).getPulseBpm(), 1e-6);
        assertEquals(0.0, at(80.0).getPulseBpm(), 1e-9);
    }

    @Test
    public void effectsAreContinuousAcrossThresholds() {
        // сразу за порогом эффект ещё почти нулевой: никаких скачков, кроме пульса, который начинается как «удар» с половинной силы
        assertTrue(at(30.5).getSway() < 0.01);
        assertTrue(at(60.5).getVignette() < 0.01);
        assertTrue(at(90.5).getDarkness() < 0.01);
        assertTrue(at(10.5).getStaminaRegenMultiplier() > 0.99);
    }

    @Test
    public void pulseEnvelopeHasTwoBeatsPerPeriodAndFades() {
        assertEquals(1.0, RadiationEffects.pulseEnvelope(0.0), 1e-9);
        double quiet = RadiationEffects.pulseEnvelope(0.2);
        double second = RadiationEffects.pulseEnvelope(0.30);
        assertTrue(second > quiet); // второй толчок
        assertTrue(RadiationEffects.pulseEnvelope(0.95) < 0.1);
        assertEquals(RadiationEffects.pulseEnvelope(0.1), RadiationEffects.pulseEnvelope(1.1), 1e-9);
    }

    @Test
    public void healthDrainsFromTheFirstLevelAndGrowsWithTheDose() {
        assertEquals(0.0, at(9.9).getDamagePerSecond(), 1e-9); // ниже 10% здоровью ничего не мешает
        assertEquals(0.03, at(10.0).getDamagePerSecond(), 1e-9); // зелёный: едва заметно (единица за полминуты)
        assertEquals(0.10, at(30.0).getDamagePerSecond(), 1e-9); // жёлтый: потихоньку (единица за 10 секунд)
        assertEquals(0.30, at(60.0).getDamagePerSecond(), 1e-9); // красный: заметно
        assertEquals(0.70, at(90.0).getDamagePerSecond(), 1e-9);
        assertEquals(1.20, at(100.0).getDamagePerSecond(), 1e-9);
        double prev = 0.0;
        for (double dose = 0.0; dose <= 100.0; dose += 0.5) {
            double d = at(dose).getDamagePerSecond();
            assertTrue("урон не убывает с дозой: " + dose, d >= prev - 1e-12);
            prev = d;
        }
    }

    @Test
    public void damageIsQuietUntilRedAndRegenStopsFromTheFirstLevel() {
        assertFalse(at(9.0).blocksNaturalRegen());
        assertTrue(at(10.0).blocksNaturalRegen());
        assertFalse(at(25.0).isDamageVisible()); // зелёный: тихо
        assertFalse(at(45.0).isDamageVisible()); // жёлтый: тихо
        assertTrue(at(60.0).isDamageVisible()); // красный: бьёт
        assertEquals(0.0, at(59.0).getDamageTint(), 1e-9);
        assertTrue(at(75.0).getDamageTint() > 0.0);
        assertEquals(1.0, at(100.0).getDamageTint(), 1e-9);
    }

    @Test
    public void healingItemsStopWorkingOnlyOnTheLethalDose() {
        assertFalse(at(89.0).blocksHealing());
        assertTrue(at(90.0).blocksHealing());
        assertFalse(at(99.0).isFatal());
        assertTrue(at(99.5).isFatal());
        assertTrue(at(100.0).isFatal());
        assertFalse(at(0.0).isFatal());
    }
}
