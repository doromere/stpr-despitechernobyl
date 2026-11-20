package ru.despitechernobyl.core.itemanim;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ItemAnimClipTest {

    @Test
    public void progressMapsOntoTheWholeClip() {
        ItemAnimClip c = new ItemAnimClip(60, 1, 200);
        assertEquals(1.0, c.frameAt(0), 0);
        assertEquals(200.0, c.frameAt(1), 0);
        assertEquals(100.5, c.frameAt(0.5), 1e-9);
        assertEquals(1.0, c.frameAt(-3), 0);
        assertEquals(200.0, c.frameAt(7), 0);
        assertEquals(1.0, c.frameAt(Double.NaN), 0);
    }

    @Test
    public void clipIsStretchedToTheUseTime() {
        ItemAnimClip c = new ItemAnimClip(60, 1, 200);
        assertEquals(199.0 / 60.0, c.nativeSeconds(), 1e-9);
        // антирад: ролик 3.32 с играется за 2.5 с, то есть в 1.33 раза быстрее
        assertEquals(199.0 / 60.0 / 2.5, c.speedFor(2.5), 1e-9);
        assertEquals(1.0, c.speedFor(0), 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEmptyClip() {
        new ItemAnimClip(60, 10, 10);
    }
}
