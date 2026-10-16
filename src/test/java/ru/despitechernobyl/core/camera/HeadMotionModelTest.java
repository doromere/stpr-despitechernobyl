package ru.despitechernobyl.core.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HeadMotionModelTest {

    private static final double WALK = HeadMotionModel.WALK_SPEED;

    private final HeadMotionSettings settings = new HeadMotionSettings();

    private static HeadMotionInput walking(double speed) {
        HeadMotionInput in = new HeadMotionInput();
        in.horizontalSpeed = speed;
        return in;
    }

    private CameraOffset run(HeadMotionModel m, HeadMotionInput in, int ticks) {
        CameraOffset last = CameraOffset.ZERO;
        for (int i = 0; i < ticks; i++) {
            last = m.tick(in, settings);
        }
        return last;
    }

    /** Размах (максимум по модулю) каждой оси в окне тиков [from, to). */
    private float[] peaks(HeadMotionModel m, HeadMotionInput in, int from, int to) {
        float[] p = new float[3];
        for (int i = 0; i < to; i++) {
            CameraOffset o = m.tick(in, settings);
            if (i >= from) {
                p[0] = Math.max(p[0], Math.abs(o.pitch));
                p[1] = Math.max(p[1], Math.abs(o.yaw));
                p[2] = Math.max(p[2], Math.abs(o.roll));
            }
        }
        return p;
    }

    @Test
    public void zeroIntensityGivesZeroOffset() {
        settings.intensity = 0.0;
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(WALK);
        in.strafeSpeed = WALK;
        in.yawDelta = 8;
        for (int i = 0; i < 200; i++) {
            CameraOffset o = m.tick(in, settings);
            assertEquals(0f, o.pitch, 1e-6);
            assertEquals(0f, o.yaw, 1e-6);
            assertEquals(0f, o.roll, 1e-6);
        }
    }

    @Test
    public void standingStillBreathesGentlyAndAveragesToZero() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(0);
        double sum = 0;
        float peak = 0;
        for (int i = 0; i < 800; i++) {
            CameraOffset o = m.tick(in, settings);
            sum += o.pitch;
            peak = Math.max(peak, Math.abs(o.pitch));
        }
        assertTrue("дыхание должно быть заметно", peak > 0.05f);
        assertTrue("но очень слабым: " + peak, peak < 0.3f);
        assertEquals(0.0, sum / 800, 0.02);
    }

    @Test
    public void walkingCycleFollowsDistanceTravelled() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(WALK);
        run(m, in, 100);
        int crossings = 0;
        float prev = m.tick(in, settings).yaw;
        for (int i = 0; i < 300; i++) {
            float y = m.tick(in, settings).yaw;
            if ((prev < 0 && y >= 0) || (prev > 0 && y <= 0)) {
                crossings++;
            }
            prev = y;
        }
        double expectedCycles = 300 * WALK / 3.3;
        assertEquals(expectedCycles * 2, crossings, 3.0);
    }

    @Test
    public void walkingSwingsMoreThanStandingAndSprintMoreThanWalkAndSneakLess() {
        float stand = peaks(new HeadMotionModel(), walking(0), 100, 400)[2];
        float walk = peaks(new HeadMotionModel(), walking(WALK), 100, 400)[2];
        HeadMotionInput sprintIn = walking(WALK * 1.3);
        sprintIn.sprinting = true;
        float sprint = peaks(new HeadMotionModel(), sprintIn, 100, 400)[2];
        HeadMotionInput sneakIn = walking(WALK * 0.3);
        sneakIn.sneaking = true;
        float sneak = peaks(new HeadMotionModel(), sneakIn, 100, 400)[2];
        assertTrue(walk > stand);
        assertTrue(sprint > walk);
        assertTrue(sneak < walk);
    }

    @Test
    public void strafingLeansTowardsTheDirectionOfMovement() {
        HeadMotionInput right = walking(WALK);
        right.strafeSpeed = WALK;
        CameraOffset r = run(new HeadMotionModel(), right, 60);
        HeadMotionModel mm = new HeadMotionModel();
        HeadMotionInput left = walking(WALK);
        left.strafeSpeed = -WALK;
        double sumLeft = 0;
        double sumRight = 0;
        HeadMotionModel mr = new HeadMotionModel();
        for (int i = 0; i < 400; i++) {
            sumRight += mr.tick(right, settings).roll;
            sumLeft += mm.tick(left, settings).roll;
        }
        assertTrue("вправо наклон положительный", sumRight / 400 > 0.5);
        assertTrue("влево наклон отрицательный", sumLeft / 400 < -0.5);
        assertTrue(Math.abs(r.roll) <= HeadMotionModel.MAX_ROLL);
    }

    @Test
    public void turningRightLeansRightAndCameraLagsBehindThenSettles() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(0);
        in.yawDelta = 5.0;
        CameraOffset turning = run(m, in, 30);
        assertTrue("наклон в сторону поворота", turning.roll > 0.3f);
        assertTrue("камера отстаёт от поворота", turning.yaw < -0.3f);
        in.yawDelta = 0.0;
        CameraOffset after = run(m, in, 120);
        assertEquals(0.0, after.yaw, 0.2);
        assertEquals(0.0, after.roll, 0.3);
    }

    @Test
    public void landingKicksPitchDownThenSettles() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(0);
        in.onGround = false;
        in.verticalVelocity = -0.6;
        run(m, in, 5);
        in.onGround = true;
        in.verticalVelocity = 0.0;
        float peak = 0;
        for (int i = 0; i < 40; i++) {
            peak = Math.max(peak, m.tick(in, settings).pitch);
        }
        assertTrue("удар вниз заметен: " + peak, peak > 1.5f);
        assertTrue("но не чрезмерен: " + peak, peak < HeadMotionModel.MAX_PITCH + 0.01f);
        CameraOffset later = run(m, in, 100);
        assertEquals(0.0, later.pitch, 0.2);
    }

    @Test
    public void softLandingBarelyMovesTheCamera() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(0);
        in.onGround = false;
        in.verticalVelocity = -0.1;
        run(m, in, 3);
        in.onGround = true;
        in.verticalVelocity = 0.0;
        float peak = 0;
        for (int i = 0; i < 40; i++) {
            peak = Math.max(peak, m.tick(in, settings).pitch);
        }
        assertTrue("мягкое приземление: " + peak, peak < 0.4f);
    }

    /** Наибольшее изменение каждой оси за один тик, градусы или блоки (признак «рывка» в анимации). */
    private float[] maxStepDelta(HeadMotionModel m, HeadMotionInput in, int warmup, int ticks) {
        float[] d = new float[4];
        CameraOffset prev = null;
        for (int i = 0; i < warmup + ticks; i++) {
            CameraOffset o = m.tick(in, settings);
            if (i >= warmup && prev != null) {
                d[0] = Math.max(d[0], Math.abs(o.pitch - prev.pitch));
                d[1] = Math.max(d[1], Math.abs(o.yaw - prev.yaw));
                d[2] = Math.max(d[2], Math.abs(o.roll - prev.roll));
                d[3] = Math.max(d[3], Math.abs(o.down - prev.down));
            }
            prev = o;
        }
        return d;
    }

    @Test
    public void idleBreathingIsSeamlessAcrossManyBreathCycles() {
        // 5000 тиков = больше 60 «вдохов»: любой разрыв фазы на стыке цикла даст рывок.
        float[] d = maxStepDelta(new HeadMotionModel(), walking(0), 200, 5000);
        assertTrue("pitch: " + d[0], d[0] < 0.02f);
        assertTrue("yaw: " + d[1], d[1] < 0.02f);
        assertTrue("roll: " + d[2], d[2] < 0.02f);
        assertTrue("down: " + d[3], d[3] < 0.001f);
    }

    @Test
    public void walkingIsSeamlessAcrossManyStrides() {
        float[] d = maxStepDelta(new HeadMotionModel(), walking(WALK), 200, 5000);
        // Границы чуть выше естественной скорости изменения синуса (амплитуда * частота): 0,37 / 0,12 / 0,21 / 0,012.
        assertTrue("pitch: " + d[0], d[0] < 0.42f);
        assertTrue("yaw: " + d[1], d[1] < 0.16f);
        assertTrue("roll: " + d[2], d[2] < 0.24f);
        assertTrue("down: " + d[3], d[3] < 0.014f);
    }

    @Test
    public void shortHopOrStairStepDoesNotTriggerLandingKick() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(WALK);
        run(m, in, 20);
        in.onGround = false;
        in.verticalVelocity = -0.35;
        run(m, in, 1);
        in.onGround = true;
        in.verticalVelocity = 0.0;
        float peak = 0;
        for (int i = 0; i < 30; i++) {
            peak = Math.max(peak, m.tick(in, settings).pitch);
        }
        assertTrue("ступенька не должна бить камерой: " + peak, peak < 0.8f);
    }

    @Test
    public void verticalBobExistsWhileWalkingIsTinyWhileStandingAndBounded() {
        HeadMotionModel walk = new HeadMotionModel();
        HeadMotionInput in = walking(WALK);
        run(walk, in, 100);
        float walkPeak = 0;
        for (int i = 0; i < 200; i++) {
            walkPeak = Math.max(walkPeak, Math.abs(walk.tick(in, settings).down));
        }
        HeadMotionModel stand = new HeadMotionModel();
        HeadMotionInput idle = walking(0);
        run(stand, idle, 100);
        float standPeak = 0;
        for (int i = 0; i < 400; i++) {
            standPeak = Math.max(standPeak, Math.abs(stand.tick(idle, settings).down));
        }
        assertTrue("при ходьбе заметно: " + walkPeak, walkPeak > 0.008f);
        assertTrue("но в пределе: " + walkPeak, walkPeak <= HeadMotionModel.MAX_DOWN);
        assertTrue("в покое почти незаметно: " + standPeak, standPeak < 0.006f);
    }

    @Test
    public void jumpGivesShortKickUp() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(0);
        run(m, in, 10);
        in.onGround = false;
        in.verticalVelocity = 0.42;
        float min = 0;
        for (int i = 0; i < 20; i++) {
            min = Math.min(min, m.tick(in, settings).pitch);
        }
        assertTrue("толчок вверх: " + min, min < -0.2f);
    }

    @Test
    public void extremeAndBrokenInputsStayFiniteAndLimited() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(100);
        in.strafeSpeed = 100;
        in.yawDelta = 1e9;
        in.pitchDelta = -1e9;
        in.verticalVelocity = -50;
        in.onGround = false;
        for (int i = 0; i < 100; i++) {
            check(m.tick(in, settings));
            in.onGround = (i % 7 == 0);
        }
        in.horizontalSpeed = Double.NaN;
        CameraOffset o = m.tick(in, settings);
        assertEquals(0f, o.pitch, 0f);
        in.horizontalSpeed = Double.POSITIVE_INFINITY;
        assertEquals(0f, m.tick(in, settings).roll, 0f);
    }

    @Test
    public void inactiveStateFadesOut() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(WALK);
        in.strafeSpeed = WALK;
        run(m, in, 100);
        in.active = false;
        CameraOffset o = run(m, in, 150);
        assertEquals(0.0, o.pitch, 0.05);
        assertEquals(0.0, o.yaw, 0.05);
        assertEquals(0.0, o.roll, 0.05);
    }

    @Test
    public void sameInputsGiveSameOutputs() {
        HeadMotionModel a = new HeadMotionModel();
        HeadMotionModel b = new HeadMotionModel();
        HeadMotionInput in = walking(WALK);
        in.yawDelta = 2;
        for (int i = 0; i < 300; i++) {
            CameraOffset x = a.tick(in, settings);
            CameraOffset y = b.tick(in, settings);
            assertEquals(x.pitch, y.pitch, 0f);
            assertEquals(x.yaw, y.yaw, 0f);
            assertEquals(x.roll, y.roll, 0f);
        }
    }

    @Test
    public void resetClearsState() {
        HeadMotionModel m = new HeadMotionModel();
        HeadMotionInput in = walking(WALK);
        in.strafeSpeed = WALK;
        in.yawDelta = 10;
        run(m, in, 100);
        m.reset();
        CameraOffset fresh = new HeadMotionModel().tick(walking(0), settings);
        CameraOffset reset = m.tick(walking(0), settings);
        assertEquals(fresh.pitch, reset.pitch, 1e-6);
        assertEquals(fresh.roll, reset.roll, 1e-6);
    }

    @Test
    public void lerpInterpolatesLinearly() {
        CameraOffset mid = CameraOffset.lerp(new CameraOffset(0, 0, 0), new CameraOffset(2, -4, 6), 0.5f);
        assertEquals(1f, mid.pitch, 1e-6);
        assertEquals(-2f, mid.yaw, 1e-6);
        assertEquals(3f, mid.roll, 1e-6);
        CameraOffset d = CameraOffset.lerp(new CameraOffset(0, 0, 0, 0.02f), new CameraOffset(0, 0, 0, 0.04f), 0.5f);
        assertEquals(0.03f, d.down, 1e-6);
    }

    private static void check(CameraOffset o) {
        assertTrue(Math.abs(o.pitch) <= HeadMotionModel.MAX_PITCH + 1e-4);
        assertTrue(Math.abs(o.yaw) <= HeadMotionModel.MAX_YAW + 1e-4);
        assertTrue(Math.abs(o.roll) <= HeadMotionModel.MAX_ROLL + 1e-4);
        assertTrue(Math.abs(o.down) <= HeadMotionModel.MAX_DOWN + 1e-5);
    }
}
