package ru.despitechernobyl.core.emission;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EmissionDamageTest {

    private static final EmissionSettings S = EmissionSettings.defaults();
    private static final double MAX = 20.0;

    @Test
    public void firstTwoStagesTakeAPercentOfFullHealth() {
        assertEquals(2.0, EmissionDamage.pulseDamage(S, 1, 20.0, MAX), 1e-9); // 10% от 20
        assertEquals(5.0, EmissionDamage.pulseDamage(S, 2, 20.0, MAX), 1e-9); // 25% от 20
        assertFalse(EmissionDamage.kills(S, 1, 20.0, MAX));
        assertFalse(EmissionDamage.kills(S, 2, 20.0, MAX));
    }

    @Test
    public void damageGrowsWithTheStage() {
        double d1 = EmissionDamage.pulseDamage(S, 1, 20.0, MAX);
        double d2 = EmissionDamage.pulseDamage(S, 2, 20.0, MAX);
        double d3 = EmissionDamage.pulseDamage(S, 3, 20.0, MAX);
        assertTrue(d1 < d2 && d2 < d3);
    }

    @Test
    public void lethalStageLeavesFiveToTenPercentOfAHealthyPlayer() {
        double hit = EmissionDamage.pulseDamage(S, 3, 20.0, MAX);
        double left = 20.0 - hit;
        assertEquals(1.5, left, 1e-9); // 7.5% от 20
        double hud = Math.ceil(left / MAX * 100.0 - 1.0e-9); // число на панели здоровья
        assertTrue("на панели должно быть от 5 до 10: " + hud, hud >= 5.0 && hud <= 10.0);
        assertFalse(EmissionDamage.kills(S, 3, 20.0, MAX));
    }

    @Test
    public void secondLethalHitKillsEvenWithFloatNoise() {
        double after = 20.0 - EmissionDamage.pulseDamage(S, 3, 20.0, MAX);
        assertTrue(EmissionDamage.kills(S, 3, after, MAX));
        assertTrue(EmissionDamage.kills(S, 3, after + 0.01, MAX)); // дробный шум
        assertTrue(EmissionDamage.kills(S, 3, 1.0, MAX));
    }

    @Test
    public void hurtPlayerIsKilledByStrongHits() {
        assertTrue(EmissionDamage.kills(S, 2, 4.0, MAX)); // 5 урона при 4 здоровья
        assertFalse(EmissionDamage.kills(S, 2, 6.0, MAX));
        assertTrue(EmissionDamage.kills(S, 3, 1.4, MAX));
    }

    @Test
    public void damageNeverNegativeOrMoreThanHealth() {
        for (int stage = 1; stage <= 3; stage++) {
            for (double hp = 0.0; hp <= 20.0; hp += 0.5) {
                double d = EmissionDamage.pulseDamage(S, stage, hp, MAX);
                assertTrue(d >= 0.0 && d <= hp + 1e-9);
            }
        }
        assertEquals(0.0, EmissionDamage.pulseDamage(S, 2, Double.NaN, MAX), 1e-12);
    }

    @Test
    public void fullUncoveredWaveKillsAHealthyPlayer() {
        // идём по всем ударам волны без укрытия: игрок умирает до конца волны
        double hp = MAX;
        int pulses = 0;
        boolean dead = false;
        for (int stage = 1; stage <= 3 && !dead; stage++) {
            for (int p = 0; p < S.pulsesIn(stage) && !dead; p++) {
                pulses++;
                if (EmissionDamage.kills(S, stage, hp, MAX)) {
                    dead = true;
                } else {
                    hp -= EmissionDamage.pulseDamage(S, stage, hp, MAX);
                }
            }
        }
        assertTrue(dead);
        assertTrue("погибает на стадии 2 или в начале стадии 3, ударов " + pulses, pulses >= 4 && pulses <= 8);
    }

    @Test
    public void afterALethalHitTheNextOneKillsEvenIfHealthCameBack() {
        // здоровье успело вернуться до 14 из 20, но игрока уже било смертельным ударом в этой волне: убивает
        assertTrue(EmissionDamage.kills(S, 3, 14.0, MAX, true));
        assertEquals(14.0, EmissionDamage.pulseDamage(S, 3, 14.0, MAX, true), 1e-9);
        // без пометки тот же удар оставил бы 7.5% здоровья
        assertFalse(EmissionDamage.kills(S, 3, 14.0, MAX, false));
        // на первых стадиях пометка ничего не меняет
        assertEquals(EmissionDamage.pulseDamage(S, 1, 20.0, MAX), EmissionDamage.pulseDamage(S, 1, 20.0, MAX, true), 1e-12);
        assertEquals(EmissionDamage.pulseDamage(S, 2, 20.0, MAX), EmissionDamage.pulseDamage(S, 2, 20.0, MAX, true), 1e-12);
    }
}
