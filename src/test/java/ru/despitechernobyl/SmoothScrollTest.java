package ru.despitechernobyl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;

public class SmoothScrollTest {

    @Test
    public void movesGraduallyAndArrivesExactly() {
        SmoothScroll s = new SmoothScroll();
        s.by(1, 5);
        s.advance(0.016, 5);
        assertTrue(s.offset() > 0.0 && s.offset() < 1.0);
        for (int i = 0; i < 100; i++) {
            s.advance(0.016, 5);
        }
        assertEquals(1.0, s.offset(), 1e-9);
    }

    @Test
    public void targetStaysInsideRangeAndShrinksWithTheList() {
        SmoothScroll s = new SmoothScroll();
        s.by(10, 3);
        assertEquals(3, s.target());
        s.by(-10, 3);
        assertEquals(0, s.target());
        s.jumpTo(3, 3);
        s.advance(0.016, 1); // список стал короче: цель ограничивается
        assertEquals(1, s.target());
    }

    @Test
    public void severalNotchesAddUpAndLongPauseDoesNotOvershoot() {
        SmoothScroll s = new SmoothScroll();
        s.by(1, 9);
        s.by(1, 9);
        s.by(1, 9);
        assertEquals(3, s.target());
        s.advance(5.0, 9); // очень долгий кадр
        assertTrue(s.offset() <= 3.0);
        assertEquals(3.0, s.offset(), 1e-6);
        assertEquals(192, s.pixels(64));
    }
}
