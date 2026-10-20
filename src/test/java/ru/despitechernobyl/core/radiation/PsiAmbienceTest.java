package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PsiAmbienceTest {

    @Test
    public void steadyVolumeIsAudibleAndGrowsWithLevel() {
        double green = PsiAmbience.steadyVolume(RadiationReadout.Tone.GREEN);
        double yellow = PsiAmbience.steadyVolume(RadiationReadout.Tone.YELLOW);
        double red = PsiAmbience.steadyVolume(RadiationReadout.Tone.RED);
        assertTrue(green >= RadiationAmbience.MIN_VOLUME);
        assertTrue(yellow > green && red > yellow && red <= 1.0);
    }
}
