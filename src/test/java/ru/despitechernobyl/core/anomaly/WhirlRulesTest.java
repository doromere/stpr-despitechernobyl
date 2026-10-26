package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WhirlRulesTest {

    @Test
    public void zoneIsACylinderAroundTheMarker() {
        assertTrue(WhirlRules.inZone(1.0, 0.0, 0.0, 2.0));
        assertTrue(WhirlRules.inZone(0.0, 3.9, 0.0, 2.0)); // взлетевшего тоже держит
        assertFalse(WhirlRules.inZone(0.0, 4.1, 0.0, 2.0));
        assertFalse(WhirlRules.inZone(2.1, 0.0, 0.0, 2.0));
        assertFalse(WhirlRules.inZone(0.0, -0.6, 0.0, 2.0));
    }

    @Test
    public void spinningUpTakesAThirdOfTheTimeAndStaysFast() {
        assertEquals(0.8, WhirlRules.omega(0.0), 1e-9);
        assertEquals(3.2, WhirlRules.omega(0.35), 1e-9);
        assertEquals(3.2, WhirlRules.omega(1.0), 1e-9);
        double prev = WhirlRules.omega(0.0);
        for (double p = 0.01; p <= 1.0; p += 0.01) {
            double w = WhirlRules.omega(p);
            assertTrue(w >= prev - 1e-12 && w - prev < 0.15);
            prev = w;
        }
    }

    @Test
    public void bodyCirclesCounterClockwiseAroundTheCenter() {
        // тело справа от центра (+x): едет в сторону +z (против часовой, если смотреть сверху вдоль -y)
        double[] v = WhirlRules.spinVelocity(1.5, 0.0, 2.0, 1.0);
        assertEquals(0.0, v[0], 1e-9); // уже на радиусе вращения: к радиусу двигать не надо
        assertEquals(3.2 * 1.5 / 20.0, v[1], 1e-9);
        // тело сверху от центра (+z): едет в сторону -x
        double[] w = WhirlRules.spinVelocity(0.0, 1.5, 2.0, 1.0);
        assertEquals(-3.2 * 1.5 / 20.0, w[0], 1e-9);
        assertEquals(0.0, w[1], 1e-9);
    }

    @Test
    public void bodyIsPushedBackToTheOrbitFromBothSides() {
        double[] outer = WhirlRules.spinVelocity(1.95, 0.0, 2.0, 0.0); // дальше 85% радиуса зоны (1.7): тянет внутрь
        assertTrue(outer[0] < 0.0);
        double[] inner = WhirlRules.spinVelocity(0.2, 0.0, 2.0, 0.0); // слишком близко к центру: выталкивает наружу
        assertTrue(inner[0] > 0.0);
        double[] center = WhirlRules.spinVelocity(0.0, 0.0, 2.0, 0.5); // ровно в центре направление выбирается само, скорость не нулевая
        assertTrue(Math.hypot(center[0], center[1]) > 0.0);
    }

    @Test
    public void horizontalSpeedIsCapped() {
        double[] v = WhirlRules.spinVelocity(7.0, 0.0, 8.0, 1.0);
        assertTrue(Math.hypot(v[0], v[1]) <= WhirlRules.MAX_HORIZONTAL + 1e-9);
    }

    @Test
    public void liftRisesThenBobsAroundTheHeight() {
        assertEquals(0.0, WhirlRules.liftTarget(0.0, 0, 2.2), 1e-9);
        double min = 99;
        double max = -99;
        for (int t = 100; t < 300; t++) {
            double h = WhirlRules.liftTarget(0.5, t, 2.2);
            min = Math.min(min, h);
            max = Math.max(max, h);
        }
        assertTrue(min > 1.8 && min < 1.95);
        assertTrue(max > 2.45 && max < 2.6);
    }

    @Test
    public void bobbingMakesThePlayerFallFastEnoughNowAndThenToResetTheFlyKick() {
        // сервер считает игрока «летающим», если он 80 тиков подряд не падает быстрее 0.03125 блока за тик
        int worst = 0;
        int run = 0;
        double dy = 2.2;
        double vy = 0.0;
        for (int t = 0; t < 110; t++) {
            double target = WhirlRules.liftTarget(1.0, t, 2.2);
            double cmd = WhirlRules.liftVelocity(dy, target);
            vy = (cmd - WhirlRules.GRAVITY_COMPENSATION); // то, что остаётся после вычета тяжести
            dy += vy;
            if (vy >= -0.03125) {
                run++;
                worst = Math.max(worst, run);
            } else {
                run = 0;
            }
        }
        assertTrue("no fast fall for " + worst + " ticks", worst < 70);
    }

    @Test
    public void throwGoesOutwardWithASmallLift() {
        double[] v = WhirlRules.throwVelocity(1.5, 0.0, 0.8);
        assertEquals(0.8, Math.hypot(v[0], v[2]), 1e-9);
        assertTrue(v[0] > 0.0 && v[1] > 0.0); // наружу и вверх
        assertTrue(v[2] > 0.0); // и немного вдоль вращения
        assertEquals(0.8, Math.hypot(WhirlRules.throwVelocity(0.0, 0.0, 0.8)[0], WhirlRules.throwVelocity(0.0, 0.0, 0.8)[2]), 1e-9);
    }

    @Test
    public void spinAndThrowDamageAddUpToTheTotal() {
        int spinTicks = 110; // 5.5 с
        int pulses = WhirlRules.spinPulses(spinTicks);
        assertEquals(11, pulses);
        double sum = pulses * WhirlRules.spinPulseDamage(12.0, pulses) + WhirlRules.throwDamage(12.0);
        assertEquals(12.0, sum, 1e-9);
        assertTrue(WhirlRules.throwDamage(12.0) > WhirlRules.spinPulseDamage(12.0, pulses) * 3.0); // бросок бьёт сильнее одного удара кручения
        assertEquals(0.0, WhirlRules.spinPulseDamage(0.0, 5), 0.0);
        assertEquals(0.0, WhirlRules.throwDamage(0.0), 0.0);
        assertEquals(1, WhirlRules.spinPulses(0));
    }

    private static double drift(double progress, double dist) {
        double[] a = WhirlRules.pullAcceleration(dist, 0.0, WhirlRules.pullRadius(2.0), progress, 1.0);
        return Math.hypot(a[0], a[1]) / (1.0 - 0.546); // установившийся снос на земле
    }

    @Test
    public void pullStartsGentleAndGrowsUntilYouCannotWalkAwayAndThenCannotRun() {
        assertTrue("start " + drift(0.1, 1.0), drift(0.1, 1.0) < 0.06); // едва заметно
        assertTrue("walkable at 40%: " + drift(0.4, 1.0), drift(0.4, 1.0) < 0.216);
        assertTrue("walking fails at 80%: " + drift(0.8, 1.0), drift(0.8, 1.0) > 0.216);
        assertTrue("running fails at the end: " + drift(1.0, 1.0), drift(1.0, 1.0) > 0.28);
        double prev = 0.0;
        for (double p = 0.0; p <= 1.0; p += 0.05) {
            double d = drift(p, 1.0);
            assertTrue(d >= prev - 1e-12);
            prev = d;
        }
    }

    @Test
    public void pullPointsToTheCenterAndStopsOutsideTheRadius() {
        double[] a = WhirlRules.pullAcceleration(1.5, 0.0, 3.5, 1.0, 1.0);
        assertTrue(a[0] < 0.0); // к центру
        assertTrue(a[1] > 0.0); // с закруткой
        double[] out = WhirlRules.pullAcceleration(4.0, 0.0, 3.5, 1.0, 1.0);
        assertEquals(0.0, out[0], 0.0);
        assertEquals(0.0, out[1], 0.0);
        assertEquals(3.5, WhirlRules.pullRadius(2.0), 1e-9);
    }
}
