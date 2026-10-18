package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RadiationTest {

    private static final RadiationSettings S = RadiationSettings.defaults(); // предел 100, пороги 10/30/60/90, скорости 0.1/0.4/1/2.5/6

    // --- уровни болезни

    @Test
    public void sicknessLevelsFollowThresholds() {
        assertEquals(RadiationLevel.NONE, S.levelFor(0.0));
        assertEquals(RadiationLevel.NONE, S.levelFor(9.99));
        assertEquals(RadiationLevel.LOW, S.levelFor(10.0));
        assertEquals(RadiationLevel.MEDIUM, S.levelFor(30.0));
        assertEquals(RadiationLevel.HIGH, S.levelFor(60.0));
        assertEquals(RadiationLevel.LETHAL, S.levelFor(90.0));
        assertEquals(RadiationLevel.LETHAL, S.levelFor(100.0));
    }

    @Test(expected = IllegalArgumentException.class)
    public void thresholdsMustIncrease() {
        new RadiationSettings(100.0, 0.5, 0.3, 0.6, 0.9, 0.0, new double[] {1, 2, 3, 4, 5});
    }

    @Test(expected = IllegalArgumentException.class)
    public void badMaxDoseRejected() {
        new RadiationSettings(0.0, 0.1, 0.3, 0.6, 0.9, 0.0, new double[] {1, 2, 3, 4, 5});
    }

    @Test(expected = IllegalArgumentException.class)
    public void rateListMustHaveFiveValues() {
        new RadiationSettings(100.0, 0.1, 0.3, 0.6, 0.9, 0.0, new double[] {1, 2, 3});
    }

    @Test(expected = IllegalArgumentException.class)
    public void ratesMustNotDecreaseWithLevel() {
        new RadiationSettings(100.0, 0.1, 0.3, 0.6, 0.9, 0.0, new double[] {1, 2, 1, 4, 5});
    }

    // --- рейтинг защиты и уровни опасности

    @Test
    public void ratingOf100ClosesLevel1ButNotLevel2() {
        assertEquals(0.0, HazardLevels.passFraction(100.0, 1), 1e-12);
        assertEquals(0.5, HazardLevels.passFraction(100.0, 2), 1e-12); // нужно 200, есть 100: проходит половина
    }

    @Test
    public void ratingOf200ClosesLevelsUpTo2() {
        assertEquals(0.0, HazardLevels.passFraction(200.0, 1), 1e-12);
        assertEquals(0.0, HazardLevels.passFraction(200.0, 2), 1e-12);
        assertEquals(1.0 / 3.0, HazardLevels.passFraction(200.0, 3), 1e-12);
    }

    @Test
    public void partialRatingPassesPartOfHazard() {
        assertEquals(0.55, HazardLevels.passFraction(45.0, 1), 1e-12); // как «РАД 45» в макете против уровня 1
        assertEquals(1.0, HazardLevels.passFraction(0.0, 4), 1e-12);
    }

    @Test
    public void badRatingMeansNoProtection() {
        assertEquals(1.0, HazardLevels.passFraction(-5.0, 1), 1e-12);
        assertEquals(1.0, HazardLevels.passFraction(Double.NaN, 3), 1e-12);
    }

    @Test
    public void levelsAreClamped() {
        assertEquals(1, HazardLevels.clamp(-4));
        assertEquals(5, HazardLevels.clamp(99));
        assertEquals(0.0, HazardLevels.passFraction(500.0, 99), 1e-12); // 99 считается уровнем 5
    }

    @Test
    public void ratingNeverMakesDangerWorse() {
        for (int level = 1; level <= 5; level++) {
            double prev = 2.0;
            for (double rating = 0; rating <= 600; rating += 10) {
                double pass = HazardLevels.passFraction(rating, level);
                assertEquals(true, pass <= prev + 1e-12);
                assertEquals(true, pass >= 0.0 && pass <= 1.0);
                prev = pass;
            }
        }
    }

    // --- скорость набора дозы

    @Test
    public void higherLevelMeansFasterDose() {
        double prev = -1.0;
        for (int level = 1; level <= 5; level++) {
            double rate = S.dosePerSecond(level, 1.0, 0.0);
            assertEquals(true, rate > prev);
            prev = rate;
        }
        assertEquals(0.1, S.dosePerSecond(1, 1.0, 0.0), 1e-12);
        assertEquals(6.0, S.dosePerSecond(5, 1.0, 0.0), 1e-12);
    }

    @Test
    public void suitOfMatchingRatingBlocksZoneCompletely() {
        assertEquals(0.0, S.dosePerSecond(1, 1.0, 100.0), 1e-12);
        assertEquals(0.0, S.dosePerSecond(3, 1.0, 300.0), 1e-12);
        assertEquals(1.0 * 0.5, S.dosePerSecond(3, 1.0, 150.0), 1e-12); // уровень 3 нужно 300, есть 150: проходит половина
    }

    @Test
    public void falloffScalesDose() {
        assertEquals(0.5, S.dosePerSecond(3, 0.5, 0.0), 1e-12);
        assertEquals(0.0, S.dosePerSecond(3, 0.0, 0.0), 1e-12);
        assertEquals(1.0, S.dosePerSecond(3, 7.0, 0.0), 1e-12); // множитель обрезается до 1
    }

    // --- накопление дозы

    @Test
    public void doseGrowsAndBodyClears() {
        RadiationState state = new RadiationState(S);
        double change = state.tick(10.0, 1.0); // +10, минус выведение 0.2
        assertEquals(9.8, state.getDose(), 1e-9);
        assertEquals(9.8, change, 1e-9);
        assertEquals(RadiationLevel.NONE, state.getLevel());
    }

    @Test
    public void bodySlowlyClearsDoseOutsideZones() {
        RadiationState state = new RadiationState(S, 5.0);
        state.tick(100.0, 0.0); // выведет 2.0
        assertEquals(3.0, state.getDose(), 1e-9);
    }

    @Test
    public void doseNeverGoesBelowZeroOrAboveMax() {
        RadiationState state = new RadiationState(S, 0.5);
        state.tick(1000.0, 0.0);
        assertEquals(0.0, state.getDose(), 1e-12);
        state.tick(1000.0, 10.0);
        assertEquals(100.0, state.getDose(), 1e-12);
        assertEquals(RadiationLevel.LETHAL, state.getLevel());
    }

    @Test
    public void badInputsDoNothing() {
        RadiationState state = new RadiationState(S, 20.0);
        assertEquals(0.0, state.tick(0.0, 5.0), 1e-12);
        assertEquals(0.0, state.tick(-3.0, 5.0), 1e-12);
        assertEquals(0.0, state.tick(Double.NaN, 5.0), 1e-12);
        assertEquals(20.0, state.getDose(), 1e-12);
        assertEquals(0.0, new RadiationState(S, Double.NaN).getDose(), 1e-12);
    }

    @Test
    public void negativeRateIsTreatedAsZero() {
        RadiationState state = new RadiationState(S, 10.0);
        state.tick(10.0, -50.0); // только выведение: -0.2
        assertEquals(9.8, state.getDose(), 1e-9);
    }

    @Test
    public void contaminationThreshold() {
        assertEquals(false, S.isContaminated(0.0));
        assertEquals(false, S.isContaminated(0.49));
        assertEquals(true, S.isContaminated(0.5));
        assertEquals(true, S.isContaminated(80.0));
    }

    // --- лечение

    @Test
    public void cureReducesAndReportsActualAmount() {
        RadiationState state = new RadiationState(S, 30.0);
        assertEquals(20.0, state.cure(20.0), 1e-9);
        assertEquals(10.0, state.getDose(), 1e-9);
        assertEquals(10.0, state.cure(50.0), 1e-9);
        assertEquals(0.0, state.getDose(), 1e-9);
        assertEquals(0.0, state.cure(-5.0), 1e-9);
    }

    @Test
    public void setDoseIsClamped() {
        RadiationState state = new RadiationState(S);
        state.setDose(42.0);
        assertEquals(42.0, state.getDose(), 1e-12);
        state.setDose(500.0);
        assertEquals(100.0, state.getDose(), 1e-12);
        state.setDose(-3.0);
        assertEquals(0.0, state.getDose(), 1e-12);
        state.setDose(Double.NaN);
        assertEquals(0.0, state.getDose(), 1e-12);
    }

    @Test
    public void resetClearsDose() {
        RadiationState state = new RadiationState(S, 80.0);
        state.reset();
        assertEquals(0.0, state.getDose(), 1e-12);
    }

    // --- зона

    @Test
    public void zoneIsFullInCoreAndFadesToZero() {
        RadiationZone zone = new RadiationZone(0, 64, 0, 20.0, 3);
        assertEquals(1.0, zone.falloffAt(0, 64, 0), 1e-9);
        assertEquals(1.0, zone.falloffAt(10, 64, 0), 1e-9);
        assertEquals(0.5, zone.falloffAt(15, 64, 0), 1e-9);
        assertEquals(0.0, zone.falloffAt(20, 64, 0), 1e-9);
        assertEquals(0.0, zone.falloffAt(100, 64, 0), 1e-9);
        assertEquals(3, zone.getLevel());
    }

    @Test
    public void zoneIsSphericalIn3d() {
        RadiationZone zone = new RadiationZone(0, 0, 0, 10.0, 1);
        assertEquals(zone.falloffAt(7, 0, 0), zone.falloffAt(0, 7, 0), 1e-12);
        assertEquals(zone.falloffAt(7, 0, 0), zone.falloffAt(0, 0, -7), 1e-12);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zoneRadiusMustBePositive() {
        new RadiationZone(0, 0, 0, 0.0, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zoneRadiusAboveMaximumRejected() {
        new RadiationZone(0, 0, 0, RadiationZone.MAX_RADIUS + 1.0, 1);
    }

    @Test
    public void zoneAtMaximumRadiusAllowed() {
        assertEquals(RadiationZone.MAX_RADIUS, new RadiationZone(0, 0, 0, RadiationZone.MAX_RADIUS, 1).getRadius(), 1e-12);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zoneLevelMustBeInRange() {
        new RadiationZone(0, 0, 0, 5.0, 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zoneLevelTooHighRejected() {
        new RadiationZone(0, 0, 0, 5.0, 6);
    }

    // --- вместе: сценарий «вошёл в зону»

    @Test
    public void minuteInLevel3ZoneBareVersusSuited() {
        RadiationZone zone = new RadiationZone(0, 0, 0, 20.0, 3);
        RadiationState bare = new RadiationState(S);
        RadiationState suit150 = new RadiationState(S);
        RadiationState suit300 = new RadiationState(S);
        for (int second = 0; second < 60; second++) {
            double falloff = zone.falloffAt(0, 0, 0);
            bare.tick(1.0, S.dosePerSecond(zone.getLevel(), falloff, 0.0));
            suit150.tick(1.0, S.dosePerSecond(zone.getLevel(), falloff, 150.0));
            suit300.tick(1.0, S.dosePerSecond(zone.getLevel(), falloff, 300.0));
        }
        assertEquals(60 * (1.0 - 0.02), bare.getDose(), 1e-9);        // 58.8, уровень MEDIUM
        assertEquals(RadiationLevel.MEDIUM, bare.getLevel());
        assertEquals(60 * (0.5 - 0.02), suit150.getDose(), 1e-9);      // 28.8, LOW
        assertEquals(0.0, suit300.getDose(), 1e-9);                    // защита закрывает уровень 3 полностью
    }
}
