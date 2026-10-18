package ru.despitechernobyl.core.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SlidePanelTest {

    @Test
    public void startsHidden() {
        SlidePanel p = new SlidePanel(0.5, 3.0);
        assertFalse(p.isVisible());
        assertEquals(0.0, p.eased(), 1e-12);
    }

    @Test
    public void slidesOutOverTheGivenTime() {
        SlidePanel p = new SlidePanel(0.5, 3.0);
        p.update(0.25, true);
        assertEquals(0.5, p.getProgress(), 1e-9);
        assertTrue(p.eased() > 0.5); // сглаживание: в середине пути уже дальше половины
        p.update(0.25, true);
        assertEquals(1.0, p.getProgress(), 1e-9);
        assertEquals(1.0, p.eased(), 1e-9);
        p.update(5.0, true);
        assertEquals(1.0, p.getProgress(), 1e-9); // дальше не уезжает
    }

    @Test
    public void staysForLingerTimeThenHides() {
        SlidePanel p = new SlidePanel(0.5, 3.0);
        p.update(1.0, true);
        p.update(2.9, false);
        assertEquals(1.0, p.getProgress(), 1e-9); // ещё держится
        p.update(0.2, false);                      // задержка кончилась, началось уезжание
        assertTrue(p.getProgress() < 1.0);
        p.update(1.0, false);
        assertEquals(0.0, p.getProgress(), 1e-9);
        assertFalse(p.isVisible());
    }

    @Test
    public void returningDuringLingerKeepsItOut() {
        SlidePanel p = new SlidePanel(0.5, 3.0);
        p.update(1.0, true);
        p.update(2.0, false);
        p.update(0.1, true);
        p.update(2.9, false);
        assertEquals(1.0, p.getProgress(), 1e-9); // задержка началась заново
    }

    @Test
    public void reentryWhileHidingTurnsAround() {
        SlidePanel p = new SlidePanel(0.5, 0.0);
        p.update(1.0, true);
        p.update(0.25, false);
        double mid = p.getProgress();
        assertEquals(0.5, mid, 1e-9);
        p.update(0.1, true);
        assertTrue(p.getProgress() > mid);
    }

    @Test
    public void badTimeStepsAreIgnored() {
        SlidePanel p = new SlidePanel(0.5, 1.0);
        p.update(0.0, true);
        p.update(-1.0, true);
        p.update(Double.NaN, true);
        assertEquals(0.0, p.getProgress(), 1e-12);
    }

    @Test
    public void resetHidesImmediately() {
        SlidePanel p = new SlidePanel(0.5, 1.0);
        p.update(1.0, true);
        p.reset();
        assertFalse(p.isVisible());
    }

    @Test(expected = IllegalArgumentException.class)
    public void slideTimeMustBePositive() {
        new SlidePanel(0.0, 1.0);
    }

    @Test
    public void hidesFasterThanItSlidesOutWhenAsked() {
        SlidePanel p = new SlidePanel(0.4, 0.1, 0.0);
        p.update(0.4, true);
        assertEquals(1.0, p.getProgress(), 1e-9);
        p.update(0.05, false);
        assertEquals(0.5, p.getProgress(), 1e-9); // убирается за 0.1 с
        p.update(0.05, false);
        assertEquals(0.0, p.getProgress(), 1e-9);
        assertFalse(p.isVisible());
    }

    @Test(expected = IllegalArgumentException.class)
    public void hideTimeMustBePositive() {
        new SlidePanel(0.4, 0.0, 0.0);
    }
}
