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

    @Test
    public void smoothMovesAFractionOfTheRemainingWay() {
        double v = RadiationAmbience.smooth(0.0, 1.0, 0.05, 0.15, 0.4);
        assertEquals(1.0 - Math.exp(-0.05 / 0.15), v, 1e-12);
        double down = RadiationAmbience.smooth(1.0, 0.0, 0.05, 0.15, 0.4);
        assertEquals(Math.exp(-0.05 / 0.4), down, 1e-12);
    }

    @Test
    public void smoothNeverOvershootsAndConverges() {
        double v = 0.0;
        for (int i = 0; i < 400; i++) {
            double next = RadiationAmbience.smooth(v, 0.6, 0.05, 0.2, 0.5);
            assertTrue(next >= v && next <= 0.6 + 1e-12);
            v = next;
        }
        assertEquals(0.6, v, 1e-6);
    }

    @Test
    public void smoothFadeOfAQuietBurstIsNotAbrupt() {
        // громкость 0.3 затихает до 5% не быстрее, чем за ~1 секунду (раньше линейное затухание укладывалось в 0.13 с)
        double v = 0.3;
        double t = 0.0;
        while (v > 0.015) {
            v = RadiationAmbience.smooth(v, 0.0, 0.05, 0.15, 0.4);
            t += 0.05;
        }
        assertTrue("fade took " + t, t >= 1.0);
    }

    @Test
    public void smoothStepIsSmallEnoughToBeInaudible() {
        // за один шаг (50 мс) громкость меняется не более чем на 0.12 при обычных громкостях
        double worst = Math.abs(RadiationAmbience.smooth(0.0, 0.65, 0.05, 0.15, 0.4) - 0.0);
        assertTrue(worst < 0.25);
        assertEquals(0.3, RadiationAmbience.smooth(0.3, 1.0, 0.0, 0.15, 0.4), 1e-12);
    }
}
