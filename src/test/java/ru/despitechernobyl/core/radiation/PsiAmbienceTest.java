package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PsiAmbienceTest {

    @Test
    public void burstsAreSeparatedByLongSilence() {
        for (RadiationReadout.Tone tone : RadiationReadout.Tone.values()) {
            assertTrue(PsiAmbience.reminderVolume(tone, 0.0) > 0.0);
            assertTrue(PsiAmbience.reminderVolume(tone, PsiAmbience.BURST_SECONDS - 0.01) > 0.0);
            assertEquals(0.0, PsiAmbience.reminderVolume(tone, PsiAmbience.BURST_SECONDS + 0.01), 1e-12);
            // тишина не короче 5 секунд, чтобы затухание успело закончиться
            assertTrue(PsiAmbience.period(tone) - PsiAmbience.BURST_SECONDS >= 5.0);
            assertTrue(PsiAmbience.reminderVolume(tone, PsiAmbience.period(tone) + 0.1) > 0.0);
        }
    }

    @Test
    public void higherDoseIsLouderAndMoreFrequent() {
        assertTrue(PsiAmbience.burstVolume(RadiationReadout.Tone.RED) > PsiAmbience.burstVolume(RadiationReadout.Tone.GREEN));
        assertTrue(PsiAmbience.period(RadiationReadout.Tone.RED) < PsiAmbience.period(RadiationReadout.Tone.GREEN));
    }
}
