package ru.despitechernobyl.core.weapon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import ru.despitechernobyl.core.weapon.WeaponAnimator.State;

public class WeaponAnimatorTest {

    private static final double STEP = 1.0 / 120.0;

    private static WeaponAnimator hk(double rpm, boolean auto, int capacity) {
        return new WeaponAnimator(WeaponTestData.clips(), rpm, 0, auto, capacity);
    }

    private static void run(WeaponAnimator a, double seconds) {
        for (double t = 0; t < seconds - 1e-9; t += STEP) {
            a.update(STEP);
        }
    }

    @Test
    public void idleShowsRestPose() {
        WeaponAnimator a = hk(450, true, 30);
        a.update(0.1);
        assertEquals(State.IDLE, a.getState());
        assertEquals(100.0, a.mainFrame(), 0);
        assertEquals(100.0, a.boltFrame(), 0);
        assertEquals(100.0, a.casingFrame(), 0);
        assertEquals(30, a.getAmmo());
    }

    @Test
    public void oneShotPlaysOneCycleOfTheRecording() {
        WeaponAnimator a = hk(450, false, 30);
        a.setTrigger(true);
        a.update(STEP);
        assertEquals(1, a.getShotsFired());
        assertEquals(29, a.getAmmo());
        assertEquals(State.FIRING, a.getState());
        assertTrue(a.mainFrame() >= 166 && a.mainFrame() <= 174);
        a.setTrigger(false);
        run(a, 0.2);
        assertEquals(State.IDLE, a.getState());
        assertEquals(100.0, a.mainFrame(), 0);
        assertEquals(1, a.getShotsFired());
    }

    @Test
    public void semiAutoNeedsNewPressForEachShot() {
        WeaponAnimator a = hk(450, false, 30);
        a.setTrigger(true);
        run(a, 1.0); // держим: один выстрел
        assertEquals(1, a.getShotsFired());
        a.setTrigger(false);
        a.update(STEP);
        a.setTrigger(true);
        a.update(STEP);
        assertEquals(2, a.getShotsFired());
    }

    @Test
    public void autoFireKeepsTheRateOfFire() {
        WeaponAnimator a = hk(600, true, 100); // 10 выстрелов в секунду
        a.setTrigger(true);
        run(a, 2.0);
        assertTrue("выстрелов: " + a.getShotsFired(), a.getShotsFired() >= 19 && a.getShotsFired() <= 21);
    }

    @Test
    public void fastFireSpeedsTheCycleUp() {
        WeaponAnimator a = hk(1200, true, 100); // такт 0.05 с, запись 0.133 с
        a.setTrigger(true);
        a.update(STEP);
        a.update(0.05);
        // за 0.05 с такт уже дошёл до конца записи
        assertTrue(a.mainFrame() >= 166 && a.mainFrame() <= 174);
        a.setTrigger(false);
        run(a, 0.06);
        assertEquals(State.IDLE, a.getState());
    }

    @Test
    public void lastRoundLeavesBoltBackAndDryFireDoesNothing() {
        WeaponAnimator a = hk(450, false, 2);
        for (int i = 0; i < 2; i++) {
            a.setTrigger(true);
            a.update(STEP);
            if (i == 1) {
                // последний выстрел: в первой половине такта затвор ещё едет вместе с оружием
                assertEquals(a.mainFrame(), a.boltFrame(), 0);
                assertTrue(a.isBoltBack());
            }
            a.setTrigger(false);
            run(a, 0.2);
        }
        assertEquals(0, a.getAmmo());
        assertEquals(State.IDLE, a.getState());
        assertEquals(170.0, a.boltFrame(), 0);
        assertEquals(100.0, a.mainFrame(), 0);
        a.setTrigger(true);
        a.update(STEP);
        assertEquals(2, a.getShotsFired());
        assertTrue(a.getDryFires() >= 1);
    }

    @Test
    public void emptyReloadFollowsTheRecordAndReleasesBolt() {
        WeaponAnimator a = hk(450, false, 2);
        a.setAmmo(0);
        assertTrue(a.isBoltBack());
        assertTrue(a.reload());
        assertFalse(a.isTacticalReload());
        a.update(STEP);
        assertEquals(State.RELOADING, a.getState());
        assertEquals(a.mainFrame(), a.boltFrame(), 0);
        assertTrue(a.mainFrame() >= 248 && a.mainFrame() < 252);
        run(a, 3.6);
        assertEquals(State.IDLE, a.getState());
        assertEquals(2, a.getAmmo());
        assertFalse(a.isBoltBack());
        assertEquals(1, a.getReloadsDone());
        assertEquals(100.0, a.boltFrame(), 0);
    }

    @Test
    public void tacticalReloadKeepsBoltForward() {
        WeaponAnimator a = hk(450, false, 30);
        a.setAmmo(10);
        assertTrue(a.reload());
        assertTrue(a.isTacticalReload());
        run(a, 1.0);
        assertEquals(100.0, a.boltFrame(), 0);
        assertTrue(a.mainFrame() > 248);
        run(a, 3.0);
        assertEquals(30, a.getAmmo());
        assertEquals(State.IDLE, a.getState());
    }

    @Test
    public void reloadIsRefusedWhenNotNeededOrBusy() {
        WeaponAnimator a = hk(450, false, 30);
        assertFalse(a.reload()); // полный магазин
        a.setAmmo(5);
        assertTrue(a.reload());
        assertFalse(a.reload()); // уже идёт
        assertFalse(a.inspect());
    }

    @Test
    public void reloadSecondsOverrideSpeedsTheClip() {
        WeaponAnimator a = new WeaponAnimator(WeaponTestData.clips(), 450, 2.0, false, 30);
        a.setAmmo(1);
        a.reload();
        run(a, 2.05);
        assertEquals(State.IDLE, a.getState());
        assertEquals(30, a.getAmmo());
    }

    @Test
    public void cannotShootWhileReloadingOrInspecting() {
        WeaponAnimator a = hk(450, true, 30);
        a.setAmmo(20);
        a.reload();
        a.setTrigger(true);
        run(a, 1.0);
        assertEquals(0, a.getShotsFired());
        a.setTrigger(false);
        run(a, 3.0);
        assertEquals(State.IDLE, a.getState());
        assertTrue(a.inspect());
        a.setTrigger(true);
        run(a, 1.0);
        assertEquals(0, a.getShotsFired());
        assertEquals(State.INSPECTING, a.getState());
        assertTrue(a.mainFrame() > 491 && a.mainFrame() < 720);
    }

    @Test
    public void inspectEndsAtTheRestPose() {
        WeaponAnimator a = hk(450, false, 30);
        assertTrue(a.inspect());
        run(a, 229.0 / 60.0 + 0.1);
        assertEquals(State.IDLE, a.getState());
        assertEquals(100.0, a.mainFrame(), 0);
    }

    @Test
    public void inspectOfEmptyWeaponKeepsBoltBack() {
        WeaponAnimator a = hk(450, false, 30);
        a.setAmmo(0);
        a.inspect();
        run(a, 1.0);
        assertEquals(170.0, a.boltFrame(), 0);
    }

    @Test
    public void casingFliesThenRestsInChamber() {
        WeaponAnimator a = hk(450, false, 30);
        a.setTrigger(true);
        a.update(STEP);
        a.setTrigger(false);
        a.update(0.2);
        double f = a.casingFrame();
        assertTrue("кадр гильзы " + f, f > 160 && f < 205);
        run(a, 0.9);
        assertEquals(100.0, a.casingFrame(), 0);
    }

    @Test
    public void breathComesInIdleAndLeavesWhenBusy() {
        WeaponAnimator a = hk(450, false, 30);
        a.update(0.05);
        assertTrue(a.breathWeight() > 0);
        run(a, 0.5);
        assertEquals(1.0, a.breathWeight(), 1e-9);
        a.setTrigger(true);
        a.update(0.05);
        a.setTrigger(false);
        run(a, 0.2);
        assertTrue(a.breathWeight() < 1.0);
        assertTrue(a.inspect() || a.getState() != State.IDLE);
        run(a, 0.2);
        assertEquals(0.0, a.breathWeight(), 1e-9);
    }

    @Test
    public void capacityChangeClampsAmmo() {
        WeaponAnimator a = hk(450, false, 60);
        assertEquals(60, a.getAmmo());
        a.setCapacity(30);
        assertEquals(30, a.getAmmo());
        assertEquals(30, a.getCapacity());
    }

    @Test
    public void holsterCancelsEverything() {
        WeaponAnimator a = hk(450, true, 30);
        a.setAmmo(10);
        a.reload();
        run(a, 1.0);
        a.holster();
        assertEquals(State.IDLE, a.getState());
        assertEquals(100.0, a.mainFrame(), 0);
        assertEquals(0.0, a.breathWeight(), 0);
        assertEquals(10, a.getAmmo());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsZeroRateOfFire() {
        new WeaponAnimator(WeaponTestData.clips(), 0, 0, true, 30);
    }
}
