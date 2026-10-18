package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RadiationReadoutTest {

    private static final RadiationSettings S = RadiationSettings.defaults(); // скорости 0.1 / 0.4 / 1 / 2.5 / 6

    private static RadiationReadout read(int level, double falloff, double dose, double rating) {
        return RadiationReadout.compute(S, level, falloff, dose, rating);
    }

    @Test
    public void outsideZoneEverythingIsZero() {
        RadiationReadout r = read(0, 0.0, 0.0, 0.0);
        assertEquals(0.0, r.getDisplayRate(), 1e-12);
        assertEquals(0, r.getGaugeSegments());
        assertEquals(0, r.getDosePercent());
    }

    @Test
    public void displayRateScalesWithLevelAndFalloff() {
        assertEquals(1.0, read(1, 1.0, 0, 0).getDisplayRate(), 1e-9);
        assertEquals(60.0, read(5, 1.0, 0, 0).getDisplayRate(), 1e-9);
        assertEquals(5.0, read(3, 0.5, 0, 0).getDisplayRate(), 1e-9);
    }

    @Test
    public void gaugeFillsAsLevelIncreases() {
        int prev = 0;
        for (int level = 1; level <= 5; level++) {
            int seg = read(level, 1.0, 0, 0).getGaugeSegments();
            assertTrue("level " + level, seg > prev);
            prev = seg;
        }
        assertEquals(10, read(5, 1.0, 0, 0).getGaugeSegments());
        assertTrue(read(1, 1.0, 0, 0).getGaugeSegments() >= 1);
    }

    @Test
    public void gaugeFillsAsPlayerWalksTowardTheCore() {
        int edge = read(3, 0.1, 0, 0).getGaugeSegments();
        int mid = read(3, 0.5, 0, 0).getGaugeSegments();
        int core = read(3, 1.0, 0, 0).getGaugeSegments();
        assertTrue(edge < mid && mid < core);
    }

    @Test
    public void gaugeNeverLeavesRange() {
        for (int level = 1; level <= 5; level++) {
            for (double f = 0.0; f <= 1.5; f += 0.05) {
                int seg = read(level, f, 0, 0).getGaugeSegments();
                assertTrue(seg >= 0 && seg <= RadiationReadout.GAUGE_SEGMENTS);
            }
        }
    }

    @Test
    public void toneFollowsPlayersDose() {
        assertEquals(RadiationReadout.Tone.GREEN, read(1, 1, 0, 0).getTone());
        assertEquals(RadiationReadout.Tone.GREEN, read(1, 1, 15, 0).getTone());   // LOW
        assertEquals(RadiationReadout.Tone.YELLOW, read(1, 1, 40, 0).getTone());  // MEDIUM
        assertEquals(RadiationReadout.Tone.RED, read(1, 1, 70, 0).getTone());     // HIGH
        assertEquals(RadiationReadout.Tone.RED, read(1, 1, 95, 0).getTone());     // LETHAL
    }

    @Test
    public void flashGetsFasterWithDose() {
        double prev = 0.0;
        for (double dose : new double[] {0, 15, 40, 70, 95}) {
            double hz = read(1, 1, dose, 0).getFlashHz();
            assertTrue(hz > prev);
            prev = hz;
        }
    }

    @Test
    public void flashBrightnessStaysInRangeAndActuallyBlinks() {
        RadiationReadout r = read(1, 1, 70, 0);
        double min = 9, max = -9;
        for (double t = 0; t < 2.0; t += 0.01) {
            double b = r.flashBrightness(t);
            assertTrue(b >= 0.25 - 1e-9 && b <= 1.0 + 1e-9);
            min = Math.min(min, b);
            max = Math.max(max, b);
        }
        assertTrue(min < 0.3 && max > 0.95);
    }

    @Test
    public void dosePercentIsClamped() {
        assertEquals(18, read(1, 1, 18.0, 0).getDosePercent());
        assertEquals(100, read(1, 1, 500.0, 0).getDosePercent());
        assertEquals(0, read(1, 1, -5.0, 0).getDosePercent());
        assertEquals(0, read(1, 1, Double.NaN, 0).getDosePercent());
    }

    @Test
    public void protectionPercentMatchesRatingAgainstZoneLevel() {
        assertEquals(0, read(3, 1, 0, 0).getProtectionPercent());
        assertEquals(50, read(3, 1, 0, 150).getProtectionPercent());   // нужно 300, есть 150
        assertEquals(100, read(3, 1, 0, 300).getProtectionPercent());
        assertEquals(45, read(1, 1, 0, 45).getProtectionPercent());    // как «РАД 45» против уровня 1
        assertEquals(100, read(0, 0, 0, 100).getProtectionPercent());  // вне зон считаем против уровня 1
    }
}
