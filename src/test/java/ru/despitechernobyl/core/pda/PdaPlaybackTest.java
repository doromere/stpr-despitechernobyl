package ru.despitechernobyl.core.pda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PdaPlaybackTest {

    private PdaPlayback make() {
        return new PdaPlayback(60.0, 43.0);
    }

    @Test
    public void startsHidden() {
        PdaPlayback p = make();
        assertFalse(p.isVisible());
        assertEquals(0.0, p.getFrame(), 0.0);
    }

    @Test
    public void toggleTakesOutAndHoldsAtLastFrame() {
        PdaPlayback p = make();
        p.toggle();
        assertTrue(p.isVisible());
        assertTrue(p.isMoving());
        p.update(0.25); // 15 кадров
        assertEquals(15.0, p.getFrame(), 1e-9);
        p.update(10.0);
        assertEquals(43.0, p.getFrame(), 0.0);
        assertTrue(p.isHeld());
        assertFalse(p.isMoving());
        assertTrue(p.isVisible());
    }

    @Test
    public void secondToggleWhenHeldPutsAwayInReverseAndHides() {
        PdaPlayback p = make();
        p.toggle();
        p.update(5.0);
        p.toggle();
        p.update(30.0 / 60.0);
        assertEquals(13.0, p.getFrame(), 1e-9);
        assertTrue(p.isVisible());
        p.update(5.0);
        assertEquals(0.0, p.getFrame(), 0.0);
        assertFalse(p.isVisible());
        assertFalse(p.isMoving());
    }

    @Test
    public void toggleInTheMiddleReversesFromTheCurrentFrameWithoutJump() {
        PdaPlayback p = make();
        p.toggle();
        p.update(20.0 / 60.0);
        double before = p.getFrame();
        p.toggle();
        assertEquals(before, p.getFrame(), 0.0);
        assertEquals(-1, p.getDirection());
        p.update(5.0 / 60.0);
        assertEquals(before - 5.0, p.getFrame(), 1e-9);
        p.toggle();
        assertEquals(+1, p.getDirection());
    }

    @Test
    public void ignoresNonPositiveOrBrokenTime() {
        PdaPlayback p = make();
        p.toggle();
        p.update(-1.0);
        p.update(0.0);
        p.update(Double.NaN);
        assertEquals(0.0, p.getFrame(), 0.0);
    }

    @Test
    public void resetHidesImmediately() {
        PdaPlayback p = make();
        p.toggle();
        p.update(0.2);
        p.reset();
        assertFalse(p.isVisible());
        assertFalse(p.isMoving());
        assertEquals(0.0, p.getFrame(), 0.0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsBadConfiguration() {
        new PdaPlayback(0.0, 43.0);
    }
}
