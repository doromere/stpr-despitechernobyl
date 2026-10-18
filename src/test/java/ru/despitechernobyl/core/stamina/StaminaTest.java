package ru.despitechernobyl.core.stamina;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StaminaTest {

    private static final StaminaSettings S = StaminaSettings.defaults();

    private static void run(Stamina st, double seconds, boolean sprinting, double max, double regen) {
        for (int i = 0; i < Math.round(seconds * 20); i++) {
            st.tick(0.05, sprinting, max, regen);
        }
    }

    @Test
    public void sprintingDrainsAtConfiguredRate() {
        Stamina st = new Stamina(S, 100);
        run(st, 2.0, true, 100, 1.0);
        assertEquals(100 - 2 * S.getDrainPerSecond(), st.getValue(), 1e-6);
        assertTrue(st.canSprint());
    }

    @Test
    public void emptyStaminaExhaustsAndBlocksSprint() {
        Stamina st = new Stamina(S, 100);
        run(st, 8.4, true, 100, 1.0); // 100 / 12 = 8.33 с
        assertEquals(0.0, st.getValue(), 1e-9);
        assertTrue(st.isExhausted());
        assertFalse(st.canSprint());
        // пока выдохся, нажатая клавиша бега ничего не тратит; восстановление ещё ждёт задержку
        run(st, 0.5, true, 100, 1.0);
        assertEquals(0.0, st.getValue(), 1e-9);
        assertTrue(st.isExhausted());
    }

    @Test
    public void regenWaitsForDelayThenRestoresAndExhaustionEndsAtThreshold() {
        Stamina st = new Stamina(S, 100);
        run(st, 8.4, true, 100, 1.0);
        run(st, 1.0, false, 100, 1.0); // задержка 1.2 с (часть её уже прошла за 0.07 с нажатого бега): ещё почти не растёт
        assertTrue(st.getValue() < 1.5);
        run(st, 1.0, false, 100, 1.0);
        assertEquals(10.0, st.getValue(), 3.0);
        assertTrue(st.isExhausted());
        run(st, 2.0, false, 100, 1.0); // выше 25
        assertFalse(st.isExhausted());
        assertTrue(st.canSprint());
        run(st, 20.0, false, 100, 1.0);
        assertEquals(100.0, st.getValue(), 1e-9); // не выше предела
    }

    @Test
    public void sicknessSlowsRegenAndLowersTheCap() {
        Stamina healthy = new Stamina(S, 0);
        Stamina sick = new Stamina(S, 0);
        run(healthy, 4.0, false, 100, 1.0);
        run(sick, 4.0, false, 60, 0.5);
        assertTrue(sick.getValue() < healthy.getValue());
        run(sick, 30.0, false, 60, 0.5);
        assertEquals(60.0, sick.getValue(), 1e-9);
        // предел упал ниже текущего запаса: запас подрезается
        Stamina full = new Stamina(S, 100);
        full.tick(0.05, false, 60, 1.0);
        assertEquals(60.0, full.getValue(), 1e-9);
    }

    @Test
    public void jumpCostsAndCanExhaust() {
        Stamina st = new Stamina(S, 100);
        st.spend(S.getJumpCost());
        assertEquals(96.0, st.getValue(), 1e-9);
        st.spend(500.0);
        assertEquals(0.0, st.getValue(), 1e-9);
        assertTrue(st.isExhausted());
        st.spend(-5.0);
        st.spend(Double.NaN);
        assertEquals(0.0, st.getValue(), 1e-9);
    }

    @Test
    public void refillRestoresEverything() {
        Stamina st = new Stamina(S, 100);
        st.spend(500.0);
        st.refill(100);
        assertEquals(100.0, st.getValue(), 1e-9);
        assertFalse(st.isExhausted());
    }

    @Test
    public void badTimeStepIsIgnored() {
        Stamina st = new Stamina(S, 50);
        st.tick(0.0, true, 100, 1.0);
        st.tick(-1.0, true, 100, 1.0);
        st.tick(Double.NaN, true, 100, 1.0);
        assertEquals(50.0, st.getValue(), 1e-9);
    }
}
