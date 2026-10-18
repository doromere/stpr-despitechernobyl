package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RadiationAmbienceTest {

    @Test
    public void clipFollowsTone() {
        assertEquals(1, RadiationAmbience.clipFor(RadiationReadout.Tone.GREEN));
        assertEquals(2, RadiationAmbience.clipFor(RadiationReadout.Tone.YELLOW));
        assertEquals(3, RadiationAmbience.clipFor(RadiationReadout.Tone.RED));
    }

    @Test
    public void silentOutsideZonesAndLouderDeeper() {
        assertEquals(0.0, RadiationAmbience.targetVolume(0), 1e-12);
        double prev = 0.0;
        for (int seg = 1; seg <= RadiationReadout.GAUGE_SEGMENTS; seg++) {
            double v = RadiationAmbience.targetVolume(seg);
            assertTrue(v > prev && v >= RadiationAmbience.MIN_VOLUME && v <= 1.0);
            prev = v;
        }
        assertEquals(1.0, RadiationAmbience.targetVolume(10), 1e-12);
        assertEquals(1.0, RadiationAmbience.targetVolume(99), 1e-12);
    }

    @Test
    public void fadeRisesAndFallsAtTheGivenSpeed() {
        assertEquals(0.5, RadiationAmbience.fade(0.0, 1.0, 0.25, 0.5, 1.0), 1e-9); // 0.25 / 0.5 = 0.5
        assertEquals(0.75, RadiationAmbience.fade(1.0, 0.0, 0.25, 0.5, 1.0), 1e-9); // 0.25 / 1.0 = 0.25 вниз
    }

    @Test
    public void fadeNeverOvershootsTheTarget() {
        assertEquals(0.4, RadiationAmbience.fade(0.39, 0.4, 5.0, 0.5, 1.0), 1e-12);
        assertEquals(0.4, RadiationAmbience.fade(0.41, 0.4, 5.0, 0.5, 1.0), 1e-12);
    }

    @Test
    public void badTimeStepKeepsVolume() {
        assertEquals(0.3, RadiationAmbience.fade(0.3, 1.0, 0.0, 0.5, 1.0), 1e-12);
        assertEquals(0.3, RadiationAmbience.fade(0.3, 1.0, -1.0, 0.5, 1.0), 1e-12);
        assertEquals(0.3, RadiationAmbience.fade(0.3, 1.0, Double.NaN, 0.5, 1.0), 1e-12);
    }

    @Test
    public void reminderBurstsAreIntermittentAndNotFullVolume() {
        for (RadiationReadout.Tone tone : RadiationReadout.Tone.values()) {
            double period = RadiationAmbience.reminderPeriod(tone);
            assertTrue(RadiationAmbience.BURST_SECONDS < period); // между всплесками есть тишина
            assertTrue(RadiationAmbience.reminderBurstVolume(tone) < 1.0);
            assertEquals(RadiationAmbience.reminderBurstVolume(tone), RadiationAmbience.reminderVolume(tone, 0.0), 1e-12); // сразу после выхода всплеск
            assertEquals(RadiationAmbience.reminderBurstVolume(tone), RadiationAmbience.reminderVolume(tone, 1.0), 1e-12);
            assertEquals(0.0, RadiationAmbience.reminderVolume(tone, RadiationAmbience.BURST_SECONDS + 0.1), 1e-12);
            assertEquals(0.0, RadiationAmbience.reminderVolume(tone, period - 0.01), 1e-12);
            assertEquals(RadiationAmbience.reminderBurstVolume(tone), RadiationAmbience.reminderVolume(tone, period + 0.5), 1e-12); // следующий всплеск
        }
    }

    @Test
    public void higherDoseRemindsMoreOftenAndLouder() {
        assertTrue(RadiationAmbience.reminderPeriod(RadiationReadout.Tone.GREEN) > RadiationAmbience.reminderPeriod(RadiationReadout.Tone.YELLOW));
        assertTrue(RadiationAmbience.reminderPeriod(RadiationReadout.Tone.YELLOW) > RadiationAmbience.reminderPeriod(RadiationReadout.Tone.RED));
        assertTrue(RadiationAmbience.reminderBurstVolume(RadiationReadout.Tone.GREEN) < RadiationAmbience.reminderBurstVolume(RadiationReadout.Tone.YELLOW));
        assertTrue(RadiationAmbience.reminderBurstVolume(RadiationReadout.Tone.YELLOW) < RadiationAmbience.reminderBurstVolume(RadiationReadout.Tone.RED));
    }

    @Test
    public void reminderIsQuieterThanBeingInsideAZone() {
        double quietestInZone = RadiationAmbience.targetVolume(1);
        for (RadiationReadout.Tone tone : RadiationReadout.Tone.values()) {
            assertTrue(RadiationAmbience.reminderBurstVolume(tone) <= 0.55);
        }
        assertTrue(quietestInZone >= RadiationAmbience.MIN_VOLUME);
    }

    @Test
    public void badTimeGivesSilence() {
        assertEquals(0.0, RadiationAmbience.reminderVolume(RadiationReadout.Tone.RED, -1.0), 1e-12);
        assertEquals(0.0, RadiationAmbience.reminderVolume(RadiationReadout.Tone.RED, Double.NaN), 1e-12);
    }
}
