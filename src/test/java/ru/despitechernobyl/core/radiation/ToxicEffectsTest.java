package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ToxicEffectsTest {

    private static final RadiationSettings S = ToxicEffects.settings();

    private static ToxicEffects at(double percent) {
        return ToxicEffects.at(S, percent);
    }

    @Test
    public void belowFirstThresholdNothingHappens() {
        ToxicEffects e = at(5.0);
        assertEquals(0.0, e.getTint(), 1e-12);
        assertEquals(0.0, e.getDamagePerSecond(), 1e-12);
        assertFalse(e.blocksNaturalRegen());
    }

    @Test
    public void effectsGrowSmoothlyAndMonotonically() {
        double lastTint = -1, lastVignette = -1, lastMelt = -1, lastDamage = -1;
        for (double dose = 10.0; dose <= 100.0; dose += 1.0) {
            ToxicEffects e = at(dose);
            assertTrue(e.getTint() >= lastTint && e.getVignette() >= lastVignette && e.getMelt() >= lastMelt && e.getDamagePerSecond() >= lastDamage);
            assertTrue(e.getTint() <= 1.0 && e.getVignette() <= 1.0 && e.getMelt() <= 1.0);
            lastTint = e.getTint();
            lastVignette = e.getVignette();
            lastMelt = e.getMelt();
            lastDamage = e.getDamagePerSecond();
        }
        assertEquals(1.0, at(100.0).getVignette(), 1e-9);
        assertEquals(1.0, at(100.0).getTint(), 1e-9);
    }

    @Test
    public void thresholdsForRegenVisibleDamageHealingAndDeath() {
        assertFalse(at(25.0).blocksNaturalRegen());
        assertTrue(at(30.0).blocksNaturalRegen());
        assertFalse(at(59.0).isDamageVisible());
        assertTrue(at(60.0).isDamageVisible());
        assertFalse(at(89.0).blocksHealing());
        assertTrue(at(90.0).blocksHealing());
        assertFalse(at(99.0).isFatal());
        assertTrue(at(99.5).isFatal());
    }

    @Test
    public void damageNodesAndGentlerThanRadiation() {
        assertEquals(0.02, at(10.0).getDamagePerSecond(), 1e-9);
        assertEquals(0.06, at(30.0).getDamagePerSecond(), 1e-9);
        assertEquals(0.20, at(60.0).getDamagePerSecond(), 1e-9);
        assertEquals(1.00, at(100.0).getDamagePerSecond(), 1e-9);
        assertTrue(at(60.0).getDamagePerSecond() < RadiationEffects.at(RadiationSettings.defaults(), 60.0).getDamagePerSecond());
        assertTrue(at(100.0).getSprintSpeedMultiplier() >= 0.9 - 1e-9);
    }

    @Test
    public void zoneRatesGrowWithLevelAndProtectionHelps() {
        double lowRate = S.rawRate(1, 1.0);
        double highRate = S.rawRate(5, 1.0);
        assertTrue(highRate > lowRate * 10);
        assertTrue(S.dosePerSecond(3, 1.0, 100.0) < S.dosePerSecond(3, 1.0, 0.0));
        assertEquals(6.0, lowRate * ToxicEffects.DISPLAY_FACTOR, 1e-9);
    }
}
