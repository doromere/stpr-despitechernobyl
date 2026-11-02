package ru.despitechernobyl.core.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NotificationQueueTest {

    private static NotificationQueue.Entry add(NotificationQueue q, String key, String title, double seconds) {
        return q.add(key, NotificationKind.INFO, "Внимание · КПК", "Инфо", title, "текст", "14:32", seconds);
    }

    @Test
    public void newOnesGoOnTopAndExpireAfterLifetimeAndFade() {
        NotificationQueue q = new NotificationQueue(4);
        add(q, null, "первое", 5.0);
        add(q, null, "второе", 5.0);
        assertEquals("второе", q.entries().get(0).getTitle());
        assertEquals("первое", q.entries().get(1).getTitle());
        q.update(5.0);
        assertEquals(2, q.entries().size()); // ещё гаснут
        q.update(NotificationQueue.FADE_OUT_SECONDS + 0.01);
        assertTrue(q.isEmpty());
    }

    @Test
    public void alphaFadesInHoldsAndFadesOut() {
        NotificationQueue q = new NotificationQueue(4);
        NotificationQueue.Entry e = add(q, null, "a", 4.0);
        assertEquals(0.0, e.alpha(), 1e-9);
        q.update(NotificationQueue.FADE_IN_SECONDS / 2.0);
        assertEquals(0.5, e.alpha(), 1e-9);
        q.update(NotificationQueue.FADE_IN_SECONDS / 2.0);
        assertEquals(1.0, e.alpha(), 1e-9);
        q.update(3.0);
        assertEquals(1.0, e.alpha(), 1e-9);
        q.update(0.7 + NotificationQueue.FADE_OUT_SECONDS / 2.0 - 0.0);
        assertTrue(e.alpha() < 0.6 && e.alpha() > 0.4);
    }

    @Test
    public void remainingFallsFromOneToZeroAndSlideInEnds() {
        NotificationQueue q = new NotificationQueue(4);
        NotificationQueue.Entry e = add(q, null, "a", 10.0);
        assertEquals(1.0, e.remaining(), 1e-9);
        assertEquals(1.0, e.slideIn(), 1e-9);
        q.update(5.0);
        assertEquals(0.5, e.remaining(), 1e-9);
        assertEquals(0.0, e.slideIn(), 1e-9);
        q.update(5.0);
        assertEquals(0.0, e.remaining(), 1e-9);
    }

    @Test
    public void tooManyAtOnceSendsTheOldestToFade() {
        NotificationQueue q = new NotificationQueue(3);
        add(q, null, "1", 8.0);
        add(q, null, "2", 8.0);
        add(q, null, "3", 8.0);
        add(q, null, "4", 8.0);
        q.update(0.05);
        // самое старое («1») уже гаснет: за время гашения оно пропадёт, остальные живут
        q.update(NotificationQueue.FADE_OUT_SECONDS);
        assertEquals(3, q.entries().size());
        assertEquals("4", q.entries().get(0).getTitle());
        assertEquals("2", q.entries().get(2).getTitle());
    }

    @Test
    public void sameKeyReplacesInPlaceAndRestartsTheCountdown() {
        NotificationQueue q = new NotificationQueue(4);
        NotificationQueue.Entry first = add(q, "radiation", "фон 10", 6.0);
        add(q, null, "другое", 6.0);
        q.update(4.0);
        NotificationQueue.Entry again = add(q, "radiation", "фон 20", 6.0);
        assertSame(first, again);
        assertEquals(2, q.entries().size());
        assertEquals("фон 20", first.getTitle());
        assertTrue(first.remaining() > 0.9);
        assertEquals(1.0, first.alpha(), 1e-9); // не мигает заново
    }

    @Test
    public void sameKeyAfterTheOldOneIsFadingMakesANewOne() {
        NotificationQueue q = new NotificationQueue(4);
        NotificationQueue.Entry first = add(q, "k", "a", 2.0);
        q.update(2.1); // уже гаснет
        NotificationQueue.Entry second = add(q, "k", "b", 2.0);
        assertFalse(first == second);
        assertEquals(2, q.entries().size());
    }

    @Test
    public void dismissStartsFadeAndClearEmptiesEverything() {
        NotificationQueue q = new NotificationQueue(4);
        NotificationQueue.Entry e = add(q, null, "a", 30.0);
        q.update(1.0);
        q.dismiss(e.getId());
        assertTrue(e.alpha() >= 0.99);
        q.update(NotificationQueue.FADE_OUT_SECONDS + 0.01);
        assertTrue(q.isEmpty());
        add(q, null, "b", 30.0);
        q.clear();
        assertTrue(q.isEmpty());
    }

    @Test
    public void lifetimeIsAtLeastOneSecondAndNullsBecomeEmptyText() {
        NotificationQueue q = new NotificationQueue(2);
        NotificationQueue.Entry e = q.add(null, null, null, null, null, null, null, 0.1);
        assertEquals(1.0, e.getLifetime(), 1e-9);
        assertEquals(NotificationKind.INFO, e.getKind());
        assertEquals("", e.getTitle());
        assertEquals("", e.getBody());
    }

    @Test
    public void kindFromNetworkNumberIsSafe() {
        assertEquals(NotificationKind.EMISSION, NotificationKind.fromOrdinal(NotificationKind.EMISSION.ordinal()));
        assertEquals(NotificationKind.INFO, NotificationKind.fromOrdinal(-1));
        assertEquals(NotificationKind.INFO, NotificationKind.fromOrdinal(99));
    }

    @Test(expected = IllegalArgumentException.class)
    public void needsAtLeastOneSlot() {
        new NotificationQueue(0);
    }
}
