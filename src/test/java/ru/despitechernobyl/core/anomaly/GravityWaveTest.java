package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GravityWaveTest {

    private static final double STEP = 1.0 / 60.0;

    @Test
    public void everythingStartsAndEndsAtZeroWithoutJumps() {
        assertEquals(0.0, GravityWave.ringGain(0.0), 1e-9);
        assertEquals(0.0, GravityWave.ringGain(1.0), 1e-9);
        assertEquals(0.0, GravityWave.boost(GravityWave.TOTAL_SECONDS), 1e-9);
        assertEquals(0.0, GravityWave.domeFlash(GravityWave.TOTAL_SECONDS), 1e-9);
        assertEquals(1.0, GravityWave.boost(0.0), 1e-9);
        assertEquals(1.0, GravityWave.domeFlash(0.0), 1e-9);
        assertEquals(0.0, GravityWave.swirlAfterDischarge(0.8, GravityWave.SWIRL_FADE_SECONDS), 1e-9);
        assertEquals(0.8, GravityWave.swirlAfterDischarge(0.8, 0.0), 1e-9);
    }

    @Test
    public void curvesAreContinuousFrameToFrame() {
        double prevBoost = 1.0;
        double prevDome = 1.0;
        double prevRing = 0.0;
        double prevSwirl = 0.9;
        for (double t = STEP; t <= GravityWave.TOTAL_SECONDS + 0.3; t += STEP) {
            double boost = GravityWave.boost(t);
            double dome = GravityWave.domeFlash(t);
            double ring = GravityWave.ringGain(GravityWave.ringPhase(t));
            double swirl = GravityWave.swirlAfterDischarge(0.9, t);
            assertTrue("boost " + t, Math.abs(boost - prevBoost) < 0.06);
            assertTrue("dome " + t, Math.abs(dome - prevDome) < 0.06);
            assertTrue("ring " + t, Math.abs(ring - prevRing) < 0.2);
            assertTrue("swirl " + t, Math.abs(swirl - prevSwirl) < 0.06);
            prevBoost = boost;
            prevDome = dome;
            prevRing = ring;
            prevSwirl = swirl;
        }
    }

    @Test
    public void ringIsGoneBeforeItReachesTheEdge() {
        // у края кольцо уже слабое (раньше пропадало на 40% силы и обрывалось)
        assertEquals(0.0, GravityWave.ringGain(0.9), 1e-9);
        assertTrue(GravityWave.ringGain(0.4) > 0.95);
    }

    @Test
    public void outsideTheWaveNothingHappens() {
        assertEquals(-1.0, GravityWave.ringPhase(-0.1), 0.0);
        assertEquals(-1.0, GravityWave.ringPhase(GravityWave.RING_SECONDS + 0.01), 0.0);
        assertEquals(0.0, GravityWave.boost(-1.0), 0.0);
        assertEquals(0.0, GravityWave.domeFlash(99.0), 0.0);
    }

    @Test
    public void domeShockHasNoJumpWhenChargeOrDischargeChangesIt() {
        // заряд растёт, потом после разряда утихает, вспышка идёт параллельно; время идёт кадрами по 1/60 с
        double now = 12.3;
        double prev = GravityWave.shock(0.0, now, 0.4, 0.0);
        double maxStep = 0.0;
        for (int frame = 1; frame < 60 * 12; frame++) {
            double t = frame * STEP;
            now += STEP;
            double charge;
            double flash = 0.0;
            if (t < 2.5) {
                charge = t / 2.5;
            } else if (t < 4.0) {
                charge = 1.0;
            } else {
                double since = t - 4.0;
                charge = GravityWave.swirlAfterDischarge(1.0, since);
                flash = GravityWave.domeFlash(since);
            }
            double v = GravityWave.shock(charge, now, 0.4, flash);
            if (t > 4.0 + STEP) { // сама вспышка в момент разряда резкая по замыслу; проверяем всё остальное
                maxStep = Math.max(maxStep, Math.abs(v - prev));
            } else if (t < 4.0 - STEP) {
                maxStep = Math.max(maxStep, Math.abs(v - prev));
            }
            prev = v;
        }
        // сам импульс нарастает за 0.06 с (шаг до 0.25 за кадр), больше этого скачков быть не должно
        assertTrue("шаг " + maxStep, maxStep < 0.30);
    }

    @Test
    public void domeShockSettlesToIdleRhythm() {
        double now = 6.0;
        assertTrue(GravityWave.shock(0.0, now + 0.07, 0.0, 0.0) <= 0.85);
        assertEquals(0.0, GravityWave.shock(0.0, now, 0.0, 0.0), 1e-9);
    }
}
