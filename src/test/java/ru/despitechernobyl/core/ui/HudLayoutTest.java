package ru.despitechernobyl.core.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Тесты адаптивной разметки и авто-масштабирования HUD под разные разрешения и форматы экрана. */
public class HudLayoutTest {

    private static final double EPS = 1.0e-4;

    @Test
    public void fullHdDefaultMatchesAuthorMockupExactly() {
        HudLayout.Frame f = HudLayout.compute(1920, 1080, 2, 1.0, true);
        assertEquals(1920.0, f.width, EPS);
        assertEquals(1080.0, f.height, EPS);
        assertEquals(1.0, f.pixelScale, EPS);
        assertEquals(0.5, f.guiScale, EPS);
        assertEquals(48.0, f.marginX, EPS);
        assertEquals(48.0, f.marginY, EPS);
        assertEquals(48.0, f.leftX(), EPS);
        assertEquals(1872.0, f.rightX(), EPS);
        assertEquals(960.0, f.centerX(), EPS);
        assertEquals(1032.0, f.bottomY(), EPS);
        assertEquals(22.0, f.topY(22.0), EPS);
        assertFalse(f.clamped);
    }

    @Test
    public void ultrawide21x9PinsWidgetsToTrueEdgesWithoutLetterbox() {
        HudLayout.Frame f = HudLayout.compute(2560, 1080, 2, 1.0, true);
        assertEquals(1.0, f.pixelScale, EPS);
        assertEquals(2560.0, f.width, EPS);
        assertEquals(1080.0, f.height, EPS);
        assertEquals(48.0, f.leftX(), EPS);
        assertEquals(2512.0, f.rightX(), EPS);
        assertEquals(1280.0, f.centerX(), EPS);
        assertFalse(f.clamped);
    }

    @Test
    public void laptop16x10PinsTopAndBottomEdgesCleanly() {
        HudLayout.Frame f = HudLayout.compute(2560, 1600, 3, 1.0, true);
        assertEquals(2560.0 / 1920.0, f.pixelScale, EPS);
        assertEquals(1920.0, f.width, EPS);
        assertEquals(1200.0, f.height, EPS);
        assertEquals(1152.0, f.bottomY(), EPS);
        assertFalse(f.clamped);
    }

    @Test
    public void qhdAnd4kScaleProportionally() {
        HudLayout.Frame qhd = HudLayout.compute(2560, 1440, 3, 1.0, true);
        assertEquals(2560.0 / 1920.0, qhd.pixelScale, EPS);
        assertEquals(1920.0, qhd.width, EPS);
        assertEquals(1080.0, qhd.height, EPS);

        HudLayout.Frame uhd = HudLayout.compute(3840, 2160, 4, 1.0, true);
        assertEquals(2.0, uhd.pixelScale, EPS);
        assertEquals(1920.0, uhd.width, EPS);
        assertEquals(1080.0, uhd.height, EPS);
        assertEquals(0.5, uhd.guiScale, EPS);
    }

    @Test
    public void hd720pAndSmallWindowLiftReadabilityWithoutOverlap() {
        HudLayout.Frame hd = HudLayout.compute(1280, 720, 2, 1.0, true);
        HudLayout.Frame hdLinear = HudLayout.compute(1280, 720, 2, 1.0, false);
        assertTrue("Auto-scale should lift readability on 720p", hd.pixelScale > hdLinear.pixelScale);
        assertTrue(hd.width >= HudLayout.AUTO_MIN_VIRTUAL_W - EPS);
        assertTrue(hd.height >= HudLayout.AUTO_MIN_VIRTUAL_H - EPS);

        HudLayout.Frame mcWindow = HudLayout.compute(854, 480, 2, 1.0, true);
        assertTrue("Small MC window keeps safe virtual width", mcWindow.width >= HudLayout.AUTO_MIN_VIRTUAL_W - EPS);
        assertTrue("Small MC window keeps safe virtual height", mcWindow.height >= HudLayout.AUTO_MIN_VIRTUAL_H - EPS);
        assertTrue(mcWindow.marginX >= HudLayout.MIN_MARGIN && mcWindow.marginX <= HudLayout.BASE_MARGIN);
    }

    @Test
    public void userScaleMultipliesAndClampsSafely() {
        HudLayout.Frame bigger = HudLayout.compute(1920, 1080, 2, 1.4, true);
        assertEquals(1.4, bigger.pixelScale, EPS);
        assertFalse(bigger.clamped);

        HudLayout.Frame huge = HudLayout.compute(1920, 1080, 2, 2.5, true);
        assertTrue("Extreme manual scale on 1080p clamps to hard floor", huge.clamped);
        assertEquals(HudLayout.HARD_MIN_VIRTUAL_W, huge.width, 0.5);
        assertEquals(HudLayout.HARD_MIN_VIRTUAL_H, huge.height, 0.5);

        HudLayout.Frame smaller = HudLayout.compute(1920, 1080, 2, 0.8, true);
        assertEquals(0.8, smaller.pixelScale, EPS);
        assertFalse(smaller.clamped);
    }

    @Test
    public void squareAnd4x3ResolutionsStaySafe() {
        HudLayout.Frame r43 = HudLayout.compute(1024, 768, 2, 1.0, true);
        assertTrue(r43.width >= HudLayout.AUTO_MIN_VIRTUAL_W - EPS);
        assertTrue(r43.height >= HudLayout.AUTO_MIN_VIRTUAL_H - EPS);

        HudLayout.Frame tiny = HudLayout.compute(400, 300, 1, 1.0, true);
        assertTrue(tiny.pixelScale >= 0.25);
        assertTrue(tiny.width > 0 && tiny.height > 0);
    }
}
