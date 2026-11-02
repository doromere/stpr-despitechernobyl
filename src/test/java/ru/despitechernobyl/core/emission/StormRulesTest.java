package ru.despitechernobyl.core.emission;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StormRulesTest {

    @Test
    public void intensityGrowsWithPhaseAndStage() {
        assertEquals(0.0, StormRules.intensity(EmissionPhase.CALM, 0), 1e-12);
        double w1 = StormRules.intensity(EmissionPhase.WARNING_1, 0);
        double w2 = StormRules.intensity(EmissionPhase.WARNING_2, 0);
        double s1 = StormRules.intensity(EmissionPhase.WAVE, 1);
        double s2 = StormRules.intensity(EmissionPhase.WAVE, 2);
        double s3 = StormRules.intensity(EmissionPhase.WAVE, 3);
        assertTrue(0.0 < w1 && w1 < w2 && w2 < s1 && s1 < s2 && s2 < s3);
        assertEquals(1.0, s3, 1e-12);
    }

    @Test
    public void strikesGetMoreFrequentWithTheStage() {
        assertEquals(-1.0, StormRules.strikeDelayRange(EmissionPhase.CALM, 0)[0], 1e-12);
        assertEquals(-1.0, StormRules.strikeDelayRange(EmissionPhase.WARNING_1, 0)[0], 1e-12);
        double[] w2 = StormRules.strikeDelayRange(EmissionPhase.WARNING_2, 0);
        double[] s1 = StormRules.strikeDelayRange(EmissionPhase.WAVE, 1);
        double[] s2 = StormRules.strikeDelayRange(EmissionPhase.WAVE, 2);
        double[] s3 = StormRules.strikeDelayRange(EmissionPhase.WAVE, 3);
        assertTrue(w2[0] > s1[0] && s1[0] > s2[0] && s2[0] > s3[0]);
        assertTrue(w2[1] > s1[1] && s1[1] > s2[1] && s2[1] > s3[1]);
        for (double[] r : new double[][] {w2, s1, s2, s3}) {
            assertTrue(r[0] > 0.0 && r[1] >= r[0]);
        }
    }

    @Test
    public void moreBoltsAndBiggerBurstsOnHigherStages() {
        assertEquals(1, StormRules.boltsPerStrike(EmissionPhase.WARNING_2, 0)[1]);
        assertTrue(StormRules.boltsPerStrike(EmissionPhase.WAVE, 3)[1] > StormRules.boltsPerStrike(EmissionPhase.WAVE, 1)[1]);
        assertEquals(3, StormRules.burstBolts(1));
        assertEquals(4, StormRules.burstBolts(2));
        assertEquals(5, StormRules.burstBolts(3));
    }

    @Test
    public void strikeFlashHasBlinkShape() {
        assertEquals(0.0, StormRules.strikeBrightness(-0.1), 1e-12);
        assertEquals(1.0, StormRules.strikeBrightness(0.02), 1e-12);
        double dip = StormRules.strikeBrightness(0.10);
        double second = StormRules.strikeBrightness(0.14);
        assertTrue("провал между вспышками", dip < 0.3 && second > dip + 0.5);
        assertTrue(StormRules.strikeBrightness(0.4) < second);
        assertEquals(0.0, StormRules.strikeBrightness(StormRules.LIFE_SECONDS + 0.01), 1e-12);
        for (double t = 0.0; t <= StormRules.LIFE_SECONDS; t += 0.01) {
            double b = StormRules.strikeBrightness(t);
            assertTrue(b >= 0.0 && b <= 1.0);
        }
    }

    @Test
    public void blackoutComesAfterTheFlashAndPasses() {
        assertEquals(0.0, StormRules.blackout(0.1), 1e-12);
        assertEquals(0.0, StormRules.blackout(2.0), 1e-12);
        double peak = 0.0;
        for (double t = 0.25; t <= 1.2; t += 0.01) {
            peak = Math.max(peak, StormRules.blackout(t));
        }
        assertTrue(peak > 0.9 && peak <= 1.0 + 1e-9);
    }

    @Test
    public void thunderIsLaterAndQuieterWhenFarAndBurstsAreLouder() {
        assertEquals(0.3, StormRules.thunderDelay(0.0), 1e-12);
        assertEquals(2.8, StormRules.thunderDelay(1.0), 1e-12);
        assertTrue(StormRules.thunderVolume(0.3, false) > StormRules.thunderVolume(2.8, false));
        assertTrue(StormRules.thunderVolume(1.0, true) > StormRules.thunderVolume(1.0, false));
        assertTrue(StormRules.thunderVolume(0.3, true) <= 1.0 && StormRules.thunderVolume(2.8, false) > 0.0);
    }

    @Test
    public void breathIsFasterOnHigherStagesAndStaysInRange() {
        assertTrue(StormRules.breathPeriod(EmissionPhase.WAVE, 3) < StormRules.breathPeriod(EmissionPhase.WAVE, 1));
        assertEquals(0.0, StormRules.breath(0.0, 5.0), 1e-12);
        assertEquals(1.0, StormRules.breath(2.5, 5.0), 1e-12);
        assertEquals(0.0, StormRules.breath(5.0, 5.0), 1e-9);
    }

    @Test
    public void fogGetsThickerAndDarkerWithIntensity() {
        assertEquals(1.0, StormRules.fogEndScale(0.0), 1e-12);
        assertTrue(StormRules.fogEndScale(0.45) > StormRules.fogEndScale(0.70));
        assertTrue(StormRules.fogEndScale(0.70) > StormRules.fogEndScale(0.85));
        assertTrue(StormRules.fogEndScale(0.85) > StormRules.fogEndScale(1.0));
        assertEquals(0.38, StormRules.fogEndScale(1.0), 1e-12);
        assertTrue(StormRules.fogStartScale(1.0) < StormRules.fogStartScale(0.45));
        assertEquals(0.1, StormRules.fogStartScale(1.0), 1e-12);
        double[] amber = StormRules.fogColor(0.45);
        double[] blood = StormRules.fogColor(1.0);
        assertTrue(blood[0] < amber[0] && blood[1] < amber[1]);
        assertTrue(blood[0] > blood[1] && blood[0] > blood[2]); // всегда красный
    }

    @Test
    public void gradeKeepsRedAndRemovesBlueFirst() {
        double[] g0 = StormRules.gradeMultiply(0.0);
        assertEquals(1.0, g0[0], 1e-12);
        assertEquals(1.0, g0[1], 1e-12);
        assertEquals(1.0, g0[2], 1e-12);
        double[] g1 = StormRules.gradeMultiply(1.0);
        assertEquals(1.0, g1[0], 1e-12);
        assertTrue(g1[2] < g1[1] && g1[1] < g1[0]);
        assertTrue(StormRules.veilAlpha(1.0) > StormRules.veilAlpha(0.0));
        assertTrue(StormRules.vignetteAlpha(1.0, 1.0) > StormRules.vignetteAlpha(1.0, 0.0));
        assertTrue(StormRules.vignetteAlpha(1.0, 1.0) <= 1.0);
    }

    @Test
    public void sheetFlickersAppearInStrongStormsAndGetMoreFrequent() {
        assertEquals(-1.0, StormRules.sheetDelayRange(0.0)[0], 1e-12);
        assertEquals(-1.0, StormRules.sheetDelayRange(0.1)[0], 1e-12);
        assertEquals(-1.0, StormRules.sheetDelayRange(Double.NaN)[0], 1e-12);
        double[] mid = StormRules.sheetDelayRange(0.45);
        double[] full = StormRules.sheetDelayRange(1.0);
        assertTrue(mid[0] > 0.0 && mid[1] >= mid[0]);
        assertTrue(full[0] > 0.0 && full[1] >= full[0]);
        assertTrue(mid[0] > full[0] && mid[1] > full[1]);
        assertEquals(full[0], StormRules.sheetDelayRange(5.0)[0], 1e-12);
    }

    @Test
    public void flashLightsUpTheWorldColorGrade() {
        double[] base = StormRules.gradeMultiply(1.0);
        double[] calm = StormRules.gradeMultiply(1.0, 0.0);
        double[] flash = StormRules.gradeMultiply(1.0, 1.0);
        for (int i = 0; i < 3; i++) {
            assertEquals(base[i], calm[i], 1e-12);
            assertTrue(flash[i] >= base[i] && flash[i] <= 1.0);
        }
        assertEquals(1.0, flash[0], 1e-12);
        assertTrue("синий налёт при полной вспышке заметно слабеет", flash[2] > 0.75 && flash[2] < 0.9);
        assertEquals(StormRules.gradeMultiply(1.0, 1.0)[1], StormRules.gradeMultiply(1.0, 7.0)[1], 1e-12);
    }
}
