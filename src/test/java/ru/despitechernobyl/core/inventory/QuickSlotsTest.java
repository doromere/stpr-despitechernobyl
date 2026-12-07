package ru.despitechernobyl.core.inventory;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Проверка 5 пользовательских быстрых слотов (F1..F5): изначально пустые,
 * назначаются только применяемые предметы, переносятся без дублей и сохраняются через InventoryCodec.
 */
public class QuickSlotsTest {

    @Test
    public void quickSlotsStartEmptyAndAssignUsableItems() {
        PlayerInventory inv = new PlayerInventory();
        for (int i = 0; i < PlayerInventory.QUICK_SLOT_COUNT; i++) {
            assertNull(inv.getQuickSlot(i));
        }

        ItemSpec medkit = new ItemSpec("despitechernobyl:medkit", 1, 1, 4, 0.3, false)
                .withUse(new UseProfile(0, 40, 0, 0, 2.0, 0, 0, 0, 25));
        ItemSpec junk = new ItemSpec("despitechernobyl:scrap", 1, 1, 10, 0.2, false);

        assertTrue(inv.getGrid().place(medkit, 2, 0, 0, false));
        assertTrue(inv.getGrid().place(junk, 1, 1, 0, false));

        // Неприменяемый предмет нельзя назначить в быстрый слот
        assertFalse(inv.apply(InventoryAction.setQuickSlot(1, 0, 0)));
        assertNull(inv.getQuickSlot(0));

        // Применяемый предмет назначается и переносится без дубля
        assertTrue(inv.apply(InventoryAction.setQuickSlot(0, 0, 0)));
        assertEquals("despitechernobyl:medkit", inv.getQuickSlot(0));
        assertEquals(2, inv.countInGrid("despitechernobyl:medkit"));

        assertTrue(inv.apply(InventoryAction.setQuickSlot(0, 0, 2)));
        assertNull(inv.getQuickSlot(0));
        assertEquals("despitechernobyl:medkit", inv.getQuickSlot(2));

        // Очистка слота
        assertTrue(inv.apply(InventoryAction.clearQuickSlot(2)));
        assertNull(inv.getQuickSlot(2));
        assertFalse(inv.apply(InventoryAction.clearQuickSlot(2)));
    }

    @Test
    public void quickSlotsSurviveCodecRoundTrip() {
        ItemSpec medkit = new ItemSpec("despitechernobyl:medkit", 1, 1, 4, 0.3, false)
                .withUse(new UseProfile(0, 40, 0, 0, 2.0, 0, 0, 0, 25));
        ItemSpec bandage = new ItemSpec("despitechernobyl:bandage", 1, 1, 8, 0.1, false)
                .withUse(new UseProfile(0, 10, 0, 0, 2.5, 0, 0, 0, 70));
        ItemCatalog catalog = new ItemCatalog(java.util.Arrays.asList(medkit, bandage));

        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().add(medkit, 2);
        inv.getGrid().add(bandage, 3);
        inv.setQuickSlot(0, "despitechernobyl:medkit");
        inv.setQuickSlot(4, "despitechernobyl:bandage");

        byte[] encoded = InventoryCodec.encode(inv);
        PlayerInventory decoded = InventoryCodec.decode(encoded, catalog).getInventory();

        assertEquals("despitechernobyl:medkit", decoded.getQuickSlot(0));
        assertNull(decoded.getQuickSlot(1));
        assertNull(decoded.getQuickSlot(2));
        assertNull(decoded.getQuickSlot(3));
        assertEquals("despitechernobyl:bandage", decoded.getQuickSlot(4));
    }
}
