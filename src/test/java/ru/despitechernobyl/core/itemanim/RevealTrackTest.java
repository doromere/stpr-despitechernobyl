package ru.despitechernobyl.core.itemanim;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RevealTrackTest {

    @Test
    public void countsFollowWholeFramesAndClampAtEdges() {
        RevealTrack r = new RevealTrack(new int[] {0, 0, 4, 10});
        assertEquals(0, r.visibleTriangles(-3));
        assertEquals(0, r.visibleTriangles(1.0));
        assertEquals(0, r.visibleTriangles(1.99)); // кадр 2 ещё не наступил
        assertEquals(4, r.visibleTriangles(2.0));
        assertEquals(4, r.visibleTriangles(2.7));
        assertEquals(10, r.visibleTriangles(3));
        assertEquals(10, r.visibleTriangles(250)); // после конца записи всё видно
        assertEquals(0, r.visibleTriangles(Double.NaN));
        assertEquals(10, r.maxVisible());
        assertEquals(4, r.frameCount());
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeCountsAreRejected() {
        new RevealTrack(new int[] {0, -1});
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyTrackIsRejected() {
        new RevealTrack(new int[0]);
    }
}
