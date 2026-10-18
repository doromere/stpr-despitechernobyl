package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RadiationTest {

    private static final RadiationSettings S = RadiationSettings.defaults(); // предел 100, пороги 10/30/60/90

    // --- уровни

    @Test
    public void levelsFollowThresholds() {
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
        new RadiationSettings(100.0, 0.5, 0.3, 0.6, 0.9, 0.0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void badMaxDoseRejected() {
        new RadiationSettings(0.0, 0.1, 0.3, 0.6, 0.9, 0.0);
    }

    // --- защита

    @Test
    public void noLayersNoProtection() {
        assertEquals(0.0, Protection.combine(), 1e-12);
    }

    @Test
    public void layersMultiplyNotAdd() {
        assertEquals(0.75, Protection.combine(0.5, 0.5), 1e-12);
        assertEquals(0.9, Protection.combine(0.9), 1e-12);
    }

    @Test
    public void protectionIsCappedAndClamped() {
        assertEquals(Protection.MAX, Protection.combine(0.99, 0.99), 1e-12);
        assertEquals(Protection.MAX, Protection.combine(5.0), 1e-12);
        assertEquals(0.0, Protection.combine(-1.0), 1e-12);
    }

    // --- накопление дозы

    @Test
    public void doseGrowsInZoneWithoutProtection() {
        RadiationState state = new RadiationState(S);
        double change = state.tick(10.0, 1.0, 0.0); // +10, минус выведение 0.2
        assertEquals(9.8, state.getDose(), 1e-9);
        assertEquals(9.8, change, 1e-9);
        assertEquals(RadiationLevel.NONE, state.getLevel());
    }

    @Test
    public void protectionReducesGain() {
        RadiationState bare = new RadiationState(S);
        RadiationState suited = new RadiationState(S);
        bare.tick(10.0, 2.0, 0.0);
        suited.tick(10.0, 2.0, 0.75);
        assertEquals(19.8, bare.getDose(), 1e-9);
        assertEquals(4.8, suited.getDose(), 1e-9);
    }

    @Test
    public void bodySlowlyClearsDoseOutsideZones() {
        RadiationState state = new RadiationState(S, 5.0);
        state.tick(100.0, 0.0, 0.0); // выведет 2.0
        assertEquals(3.0, state.getDose(), 1e-9);
    }

    @Test
    public void doseNeverGoesBelowZeroOrAboveMax() {
        RadiationState state = new RadiationState(S, 0.5);
        state.tick(1000.0, 0.0, 0.0);
        assertEquals(0.0, state.getDose(), 1e-12);
        state.tick(1000.0, 10.0, 0.0);
        assertEquals(100.0, state.getDose(), 1e-12);
        assertEquals(RadiationLevel.LETHAL, state.getLevel());
    }

    @Test
    public void badInputsDoNothing() {
        RadiationState state = new RadiationState(S, 20.0);
        assertEquals(0.0, state.tick(0.0, 5.0, 0.0), 1e-12);
        assertEquals(0.0, state.tick(-3.0, 5.0, 0.0), 1e-12);
        assertEquals(0.0, state.tick(Double.NaN, 5.0, 0.0), 1e-12);
        assertEquals(20.0, state.getDose(), 1e-12);
        assertEquals(0.0, new RadiationState(S, Double.NaN).getDose(), 1e-12);
    }

    @Test
    public void negativeIntensityIsTreatedAsZero() {
        RadiationState state = new RadiationState(S, 10.0);
        state.tick(10.0, -50.0, 0.0); // только выведение: -0.2
        assertEquals(9.8, state.getDose(), 1e-9);
    }

    // --- лечение

    @Test
    public void cureReducesAndReportsActualAmount() {
        RadiationState state = new RadiationState(S, 30.0);
        assertEquals(20.0, state.cure(20.0), 1e-9);
        assertEquals(10.0, state.getDose(), 1e-9);
        assertEquals(10.0, state.cure(50.0), 1e-9); // больше дозы не снять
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
        RadiationZone zone = new RadiationZone(0, 64, 0, 20.0, 4.0);
        assertEquals(4.0, zone.intensityAt(0, 64, 0), 1e-9);   // центр
        assertEquals(4.0, zone.intensityAt(10, 64, 0), 1e-9);  // край ядра (половина радиуса)
        assertEquals(2.0, zone.intensityAt(15, 64, 0), 1e-9);  // середина спада
        assertEquals(0.0, zone.intensityAt(20, 64, 0), 1e-9);  // край
        assertEquals(0.0, zone.intensityAt(100, 64, 0), 1e-9); // далеко
    }

    @Test
    public void zoneIsSphericalIn3d() {
        RadiationZone zone = new RadiationZone(0, 0, 0, 10.0, 1.0);
        assertEquals(zone.intensityAt(7, 0, 0), zone.intensityAt(0, 7, 0), 1e-12);
        assertEquals(zone.intensityAt(7, 0, 0), zone.intensityAt(0, 0, -7), 1e-12);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zoneRadiusMustBePositive() {
        new RadiationZone(0, 0, 0, 0.0, 1.0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zoneIntensityMustNotBeNegative() {
        new RadiationZone(0, 0, 0, 5.0, -1.0);
    }

    // --- вместе: сценарий «вошёл в зону»

    @Test
    public void walkingThroughZoneWithAndWithoutSuit() {
        RadiationZone zone = new RadiationZone(0, 0, 0, 20.0, 2.0);
        RadiationState bare = new RadiationState(S);
        RadiationState suited = new RadiationState(S);
        double suit = Protection.combine(0.5, 0.5); // 0.75
        for (int second = 0; second < 60; second++) {
            double power = zone.intensityAt(0, 0, 0); // стоим в центре минуту
            bare.tick(1.0, power, 0.0);
            suited.tick(1.0, power, suit);
        }
        // без костюма: 60 × (2.0 − 0.02) = 118.8, упирается в предел 100
        assertEquals(RadiationLevel.LETHAL, bare.getLevel());
        assertEquals(100.0, bare.getDose(), 1e-9);
        // в костюме: 60 × (2.0 × 0.25 − 0.02) = 28.8
        assertEquals(28.8, suited.getDose(), 1e-9);
        assertEquals(RadiationLevel.LOW, suited.getLevel());
    }
}
