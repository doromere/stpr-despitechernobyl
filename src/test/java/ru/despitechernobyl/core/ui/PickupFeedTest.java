package ru.despitechernobyl.core.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PickupFeedTest {

    @Test
    public void sameItemAddsUpAndRefreshesTheLine() {
        PickupFeed feed = new PickupFeed(3.0, 0.6, 5);
        feed.addPickup("bandage", "Бинт", 2);
        feed.update(2.0);
        feed.addPickup("bandage", "Бинт", 1);
        assertEquals(1, feed.entries().size());
        assertEquals(3, feed.entries().get(0).getCount());
        feed.update(2.0); // строка обновилась, ещё жива
        assertEquals(1, feed.entries().size());
    }

    @Test
    public void linesFadeAndDisappear() {
        PickupFeed feed = new PickupFeed(3.0, 0.6, 5);
        feed.addPickup("a", "A", 1);
        assertEquals(1.0, feed.alpha(feed.entries().get(0)), 1e-9);
        feed.update(2.7);
        double alpha = feed.alpha(feed.entries().get(0));
        assertTrue(alpha > 0.0 && alpha < 1.0);
        feed.update(0.5);
        assertTrue(feed.entries().isEmpty());
    }

    @Test
    public void onlyTheNewestLinesStayAndWarningsDoNotDuplicate() {
        PickupFeed feed = new PickupFeed(3.0, 0.6, 3);
        for (int i = 0; i < 5; i++) {
            feed.addPickup("item" + i, "Предмет " + i, 1);
        }
        assertEquals(3, feed.entries().size());
        assertEquals("Предмет 4", feed.entries().get(2).getLabel());
        feed.addWarning("no_space", "Нет места");
        feed.addWarning("no_space", "Нет места");
        int warnings = 0;
        for (PickupFeed.Entry e : feed.entries()) {
            warnings += e.isWarning() ? 1 : 0;
        }
        assertEquals(1, warnings);
        assertEquals("Нет места", feed.entries().get(feed.entries().size() - 1).getLabel());
    }

    @Test
    public void refreshedLineMovesToTheBottom() {
        PickupFeed feed = new PickupFeed(3.0, 0.6, 5);
        feed.addPickup("a", "A", 1);
        feed.addPickup("b", "B", 1);
        feed.addPickup("a", "A", 1);
        assertEquals("A", feed.entries().get(1).getLabel());
    }
}
