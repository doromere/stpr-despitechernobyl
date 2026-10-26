package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ElectraLookTest {

    @Test
    public void randomIsDeterministicAndInRange() {
        assertEquals(ElectraLook.rand(5L, 3L, 1L), ElectraLook.rand(5L, 3L, 1L), 0.0);
        boolean different = false;
        for (long i = 0; i < 200; i++) {
            double v = ElectraLook.rand(42L, i, 7L);
            assertTrue(v >= 0.0 && v < 1.0);
            if (v != ElectraLook.rand(42L, i + 1, 7L)) {
                different = true;
            }
        }
        assertTrue(different);
    }

    @Test
    public void envelopesRiseAndFall() {
        assertEquals(0.0, ElectraLook.ballEnvelope(-0.1), 0.0);
        assertEquals(0.0, ElectraLook.ballEnvelope(0.0), 1e-9);
        assertEquals(1.0, ElectraLook.ballEnvelope(0.1), 1e-9);
        assertTrue(ElectraLook.ballEnvelope(0.5) < ElectraLook.ballEnvelope(0.1));
        assertEquals(0.0, ElectraLook.ballEnvelope(ElectraLook.BALL_SECONDS), 1e-9);
        // длинные молнии живут дольше клубка
        assertTrue(ElectraLook.boltEnvelope(ElectraLook.BALL_SECONDS + 0.1) > 0.0);
        assertEquals(0.0, ElectraLook.boltEnvelope(ElectraLook.TOTAL_SECONDS), 1e-9);
        // свет держится ещё дольше и затухает до нуля
        assertTrue(ElectraLook.lightEnvelope(ElectraLook.TOTAL_SECONDS + 0.1) > 0.0);
        assertEquals(0.0, ElectraLook.lightEnvelope(ElectraLook.TOTAL_SECONDS + 0.4), 1e-9);
    }

    @Test
    public void attackIsFastAndDecayIsSmooth() {
        // вспышка нарастает за 1-2 кадра (как в референсе)
        assertTrue(ElectraLook.ballEnvelope(2.0 / ElectraLook.SLOTS_PER_SECOND) > 0.9);
        // а спад гладкий: между соседними кадрами яркость меняется не больше чем на 0.12
        double prev = ElectraLook.ballEnvelope(0.1);
        for (int i = 4; i <= 40; i++) {
            double t = i / ElectraLook.SLOTS_PER_SECOND;
            double e = ElectraLook.ballEnvelope(t);
            assertTrue("jump at t=" + t, Math.abs(e - prev) < 0.12);
            prev = e;
        }
    }

    @Test
    public void ballShrinksAndThinsOut() {
        assertEquals(1.25, ElectraLook.ballScale(0.0), 1e-9);
        assertEquals(0.8, ElectraLook.ballScale(1.0), 1e-9);
        assertTrue(ElectraLook.primaries(0.0, 3) > ElectraLook.primaries(ElectraLook.BALL_SECONDS, 3));
        assertTrue(ElectraLook.primaries(0.0, 8) > ElectraLook.primaries(0.0, 1));
        assertTrue(ElectraLook.primaries(ElectraLook.BALL_SECONDS, 1) >= 4);
    }

    @Test
    public void longBoltsStrikeFirstAndRemainInTail() {
        assertEquals(3, ElectraLook.longBolts(0.1, 1L, 3L));
        assertEquals(2, ElectraLook.longBolts(0.8, 1L, 24L));
        assertEquals(1, ElectraLook.longBolts(1.1, 1L, 33L));
        assertEquals(0, ElectraLook.longBolts(2.0, 1L, 60L));
        assertEquals(0, ElectraLook.longBolts(-1.0, 1L, 0L));
    }

    @Test
    public void flickerStaysInRangeAndJumps() {
        double min = 10.0;
        double max = 0.0;
        boolean jumped = false;
        double prev = ElectraLook.flicker(9L, 0L);
        for (long s = 1; s < 500; s++) {
            double f = ElectraLook.flicker(9L, s);
            min = Math.min(min, f);
            max = Math.max(max, f);
            if (Math.abs(f - prev) > 0.2) {
                jumped = true; // рваное мерцание, а не плавное
            }
            prev = f;
        }
        assertTrue(min >= 0.55 - 1e-9);
        assertTrue(max <= 1.8 + 1e-9);
        assertTrue("some spikes expected", max > 1.2);
        assertTrue(jumped);
    }

    @Test
    public void darknessGrowsWithChargeAndFadesAfterBlast() {
        assertEquals(0.0, ElectraLook.darkness(0.0, -1.0), 1e-9);
        assertEquals(0.6, ElectraLook.darkness(1.0, -1.0), 1e-9);
        assertTrue(ElectraLook.darkness(0.5, -1.0) < ElectraLook.darkness(0.9, -1.0));
        assertEquals(1.0, ElectraLook.darkness(0.0, 0.3), 1e-9);
        assertTrue(ElectraLook.darkness(0.0, 1.0) < 1.0);
        assertEquals(0.0, ElectraLook.darkness(0.0, 3.0), 1e-9);
    }

    @Test
    public void coreAndChargeLightRamp() {
        assertTrue(ElectraLook.coreGlow(1.0) > ElectraLook.coreGlow(0.0));
        assertEquals(1.0, ElectraLook.coreGlow(1.0), 1e-9);
        assertTrue(ElectraLook.chargeLight(1.0) > ElectraLook.chargeLight(0.2));
    }

    @Test
    public void flickerMixIsContinuousAndOnlyForStrongLight() {
        assertEquals(0.0, ElectraLook.flickerMix(0.1), 1e-9); // тихий свет покоя не мерцает
        assertEquals(1.0, ElectraLook.flickerMix(0.5), 1e-9);
        double prev = ElectraLook.flickerMix(0.0);
        for (int i = 1; i <= 100; i++) {
            double m = ElectraLook.flickerMix(i / 100.0);
            assertTrue(m >= prev - 1e-12 && m - prev < 0.07); // крутизна склона 6: на шаг 0.01 не больше 0.06
            prev = m;
        }
    }
}
