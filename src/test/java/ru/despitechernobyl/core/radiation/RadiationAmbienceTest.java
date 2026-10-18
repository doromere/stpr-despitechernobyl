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
}
