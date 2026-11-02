package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThermalEffectsTest {

    private static final RadiationSettings S = ThermalEffects.settings();

    private static ThermalEffects at(double percent) {
        return ThermalEffects.at(S, percent);
    }

    @Test
    public void belowFirstThresholdNothingHappens() {
        ThermalEffects e = at(5.0);
        assertEquals(0.0, e.getTint(), 1e-12);
        assertEquals(0.0, e.getHaze(), 1e-12);
        assertEquals(0.0, e.getDamagePerSecond(), 1e-12);
        assertFalse(e.blocksNaturalRegen());
        assertEquals(1.0, e.getStaminaRegenMultiplier(), 1e-12);
    }

    @Test
    public void effectsGrowSmoothlyAndMonotonically() {
        double lastTint = -1, lastVignette = -1, lastHaze = -1, lastGlare = -1, lastDamage = -1;
        for (double dose = 10.0; dose <= 100.0; dose += 1.0) {
            ThermalEffects e = at(dose);
            assertTrue(e.getTint() >= lastTint && e.getVignette() >= lastVignette && e.getHaze() >= lastHaze
                    && e.getGlare() >= lastGlare && e.getDamagePerSecond() >= lastDamage);
            assertTrue(e.getTint() <= 1.0 && e.getVignette() <= 1.0 && e.getHaze() <= 1.0 && e.getGlare() <= 1.0);
            lastTint = e.getTint();
            lastVignette = e.getVignette();
            lastHaze = e.getHaze();
            lastGlare = e.getGlare();
            lastDamage = e.getDamagePerSecond();
        }
        assertEquals(1.0, at(100.0).getVignette(), 1e-9);
        assertEquals(1.0, at(100.0).getTint(), 1e-9);
        assertEquals(1.0, at(100.0).getHaze(), 1e-9);
        assertEquals(1.0, at(100.0).getGlare(), 1e-9);
    }

    @Test
    public void glareStartsOnlyAtYellowLevel() {
        assertEquals(0.0, at(29.0).getGlare(), 1e-12);
        assertTrue(at(45.0).getGlare() > 0.0);
        assertTrue(at(45.0).getGlare() < at(80.0).getGlare());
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
    public void damageNodesBetweenChemistryAndRadiation() {
        assertEquals(0.025, at(10.0).getDamagePerSecond(), 1e-9);
        assertEquals(0.08, at(30.0).getDamagePerSecond(), 1e-9);
        assertEquals(0.25, at(60.0).getDamagePerSecond(), 1e-9);
        assertEquals(0.60, at(90.0).getDamagePerSecond(), 1e-9);
        assertEquals(1.10, at(100.0).getDamagePerSecond(), 1e-9);
        for (double dose : new double[] {10.0, 30.0, 60.0, 90.0, 100.0}) {
            double toxic = ToxicEffects.at(ToxicEffects.settings(), dose).getDamagePerSecond();
            double radiation = RadiationEffects.at(RadiationSettings.defaults(), dose).getDamagePerSecond();
            assertTrue("жар сильнее химии при дозе " + dose, at(dose).getDamagePerSecond() > toxic);
            assertTrue("жар слабее радиации при дозе " + dose, at(dose).getDamagePerSecond() < radiation);
        }
    }

    @Test
    public void staminaRegenFallsToAboutHalfAndMaxToEightyPercent() {
        assertEquals(1.0, at(5.0).getStaminaMaxMultiplier(), 1e-12);
        assertEquals(1.0, at(10.0).getStaminaRegenMultiplier(), 1e-12);
        assertEquals(0.45, at(100.0).getStaminaRegenMultiplier(), 1e-9);
        assertEquals(0.80, at(100.0).getStaminaMaxMultiplier(), 1e-9);
        assertEquals(0.90, at(100.0).getSprintSpeedMultiplier(), 1e-9);
        double lastMax = 2.0, lastRegen = 2.0, lastSprint = 2.0;
        for (double dose = 10.0; dose <= 100.0; dose += 1.0) {
            ThermalEffects e = at(dose);
            assertTrue(e.getStaminaMaxMultiplier() <= lastMax && e.getStaminaRegenMultiplier() <= lastRegen
                    && e.getSprintSpeedMultiplier() <= lastSprint);
            lastMax = e.getStaminaMaxMultiplier();
            lastRegen = e.getStaminaRegenMultiplier();
            lastSprint = e.getSprintSpeedMultiplier();
        }
    }

    @Test
    public void bodyCoolsDownFasterThanOtherContaminations() {
        assertEquals(0.05, S.getDecayPerSecond(), 1e-12);
        assertTrue(S.getDecayPerSecond() > ToxicEffects.settings().getDecayPerSecond());
        assertTrue(S.getDecayPerSecond() > PsiEffects.settings().getDecayPerSecond());
    }

    @Test
    public void zoneRatesGrowWithLevelAndProtectionHelps() {
        double lowRate = S.rawRate(1, 1.0);
        double highRate = S.rawRate(5, 1.0);
        assertTrue(highRate > lowRate * 10);
        assertTrue(S.dosePerSecond(3, 1.0, 100.0) < S.dosePerSecond(3, 1.0, 0.0));
        assertTrue(lowRate > 0.0);
    }

    @Test
    public void temperatureStartsAtAmbientAndGrowsWithZoneStrength() {
        assertEquals(ThermalEffects.AMBIENT_CELSIUS, ThermalEffects.temperatureCelsius(0.0), 1e-12);
        assertEquals(ThermalEffects.AMBIENT_CELSIUS, ThermalEffects.temperatureCelsius(Double.NaN), 1e-12);
        assertEquals(ThermalEffects.AMBIENT_CELSIUS, ThermalEffects.temperatureCelsius(-3.0), 1e-12);
        double last = 0.0;
        for (int level = 1; level <= 5; level++) {
            double t = ThermalEffects.temperatureCelsius(S.rawRate(level, 1.0));
            assertTrue(t > last);
            last = t;
        }
        double level1 = ThermalEffects.temperatureCelsius(S.rawRate(1, 1.0));
        double level5 = ThermalEffects.temperatureCelsius(S.rawRate(5, 1.0));
        assertTrue("уровень 1 это заметно тепло, около 50°C: " + level1, level1 > 45.0 && level1 < 60.0);
        assertTrue("уровень 5 это сотни градусов: " + level5, level5 > 180.0 && level5 < 260.0);
    }
}
