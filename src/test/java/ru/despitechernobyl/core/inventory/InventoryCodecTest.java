package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.junit.Test;

public class InventoryCodecTest {

    private static final ItemSpec RIFLE = new ItemSpec("rifle", 5, 2, 1, 3.5, false, SlotKind.PRIMARY_WEAPON);
    private static final ItemSpec MEDKIT = new ItemSpec("medkit", 1, 1, 5, 0.5, false);
    private static final ItemSpec ARMOR = new ItemSpec("armor", 3, 3, 1, 6.0, false, SlotKind.ARMOR);
    private static final ItemCatalog CATALOG = new ItemCatalog(Arrays.asList(RIFLE, MEDKIT, ARMOR));

    @Test
    public void roundTripKeepsPositionsStacksAndEquipment() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(RIFLE, 1, 3, 2, false);
        inv.getGrid().place(MEDKIT, 4, 8, 5, false);
        inv.getLoadout().equip(ARMOR, SlotKind.ARMOR, 0);

        InventoryCodec.Decoded d = InventoryCodec.decode(InventoryCodec.encode(inv), CATALOG);

        assertTrue(d.getLost().isEmpty());
        PlayerInventory back = d.getInventory();
        assertEquals(3, back.getGrid().itemAt(7, 3).getX());
        assertEquals(2, back.getGrid().itemAt(7, 3).getY());
        assertEquals(4, back.getGrid().itemAt(8, 5).getCount());
        assertEquals("armor", back.getLoadout().get(SlotKind.ARMOR, 0).getId());
        assertEquals(inv.totalWeight(), back.totalWeight(), 1e-9);
    }

    @Test
    public void emptyInventoryRoundTrip() {
        InventoryCodec.Decoded d = InventoryCodec.decode(InventoryCodec.encode(new PlayerInventory()), CATALOG);
        assertTrue(d.getInventory().getGrid().items().isEmpty());
        assertNull(d.getInventory().getLoadout().get(SlotKind.ARMOR, 0));
    }

    @Test
    public void unknownItemSurvivesAsDefaultSpec() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(ItemSpec.simple("othermod:thing"), 1, 0, 0, false);
        InventoryCodec.Decoded d = InventoryCodec.decode(InventoryCodec.encode(inv), CATALOG);
        assertNotNull(d.getInventory().getGrid().itemAt(0, 0));
        assertEquals("othermod:thing", d.getInventory().getGrid().itemAt(0, 0).getSpec().getId());
    }

    @Test
    public void catalogSizeChangeRelocatesOrReportsLostItems() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(MEDKIT, 1, 0, 0, false);
        inv.getGrid().place(MEDKIT, 1, 1, 0, false);
        byte[] data = InventoryCodec.encode(inv);
        // Теперь медкит стал огромным (вся сетка): на старое место не встанет, перекладывается сам.
        ItemSpec huge = new ItemSpec("medkit", InventoryDefaults.GRID_WIDTH, InventoryDefaults.GRID_HEIGHT, 1, 0.5, false);
        InventoryCodec.Decoded d = InventoryCodec.decode(data, new ItemCatalog(Arrays.asList(huge)));
        assertEquals(1, d.getInventory().getGrid().totalCount("medkit")); // поместилась одна
        assertEquals(Integer.valueOf(1), d.getLost().get("medkit"));
    }

    @Test
    public void equippedItemNoLongerWearableGoesToGrid() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(ARMOR, SlotKind.ARMOR, 0);
        ItemSpec plainArmor = new ItemSpec("armor", 3, 3, 1, 6.0, false); // слот убрали
        InventoryCodec.Decoded d = InventoryCodec.decode(InventoryCodec.encode(inv), new ItemCatalog(Arrays.asList(plainArmor)));
        assertNull(d.getInventory().getLoadout().get(SlotKind.ARMOR, 0));
        assertEquals(1, d.getInventory().getGrid().totalCount("armor"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void garbageRejected() {
        InventoryCodec.decode(new byte[] {1, 2, 3}, CATALOG);
    }

    @Test(expected = IllegalArgumentException.class)
    public void wrongVersionRejected() {
        InventoryCodec.decode(new byte[] {99, 10, 6, 0, 0, 0, 0}, CATALOG);
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyDataRejected() {
        InventoryCodec.decode(new byte[0], CATALOG);
    }

    // --- запросы клиента

    private static InventoryAction roundTrip(InventoryAction a) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        a.write(new DataOutputStream(bytes));
        return InventoryAction.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test
    public void actionsSurviveTransport() throws IOException {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(ARMOR, 1, 0, 0, false);
        assertTrue(inv.apply(roundTrip(InventoryAction.move(1, 1, 5, 3))));
        assertEquals(5, inv.getGrid().itemAt(5, 3).getX());
        assertTrue(inv.apply(roundTrip(InventoryAction.equip(6, 4, SlotKind.ARMOR, 0))));
        assertNotNull(inv.getLoadout().get(SlotKind.ARMOR, 0));
        assertTrue(inv.apply(roundTrip(InventoryAction.unequip(SlotKind.ARMOR, 0))));
        assertNull(inv.getLoadout().get(SlotKind.ARMOR, 0));
    }

    @Test
    public void nonsenseActionsChangeNothing() throws IOException {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(ARMOR, 1, 0, 0, false);
        byte[] before = InventoryCodec.encode(inv);
        assertTrue(!inv.apply(InventoryAction.move(9, 5, 0, 0)));      // пустая клетка
        assertTrue(!inv.apply(InventoryAction.move(0, 0, 99, 99)));    // за сеткой
        assertTrue(!inv.apply(InventoryAction.move(0, 0, -5, 2)));
        assertTrue(!inv.apply(InventoryAction.equip(0, 0, SlotKind.KNIFE, 0)));   // не тот слот
        assertTrue(!inv.apply(InventoryAction.equip(0, 0, SlotKind.ARMOR, 7)));   // нет такого номера
        assertTrue(!inv.apply(InventoryAction.unequip(SlotKind.ARMOR, 0)));       // слот пуст
        assertTrue(!inv.apply(InventoryAction.unequip(SlotKind.ARTIFACT_CONTAINER, 0)));
        assertTrue(Arrays.equals(before, InventoryCodec.encode(inv)));
    }

    @Test(expected = IOException.class)
    public void badActionTypeRejected() throws IOException {
        InventoryAction.read(new DataInputStream(new ByteArrayInputStream(new byte[] {77, 0, 0, 0, 0, 0, 0, 0, 0, -1})));
    }

    @Test(expected = IOException.class)
    public void equipWithoutKindRejected() throws IOException {
        InventoryAction.read(new DataInputStream(new ByteArrayInputStream(new byte[] {1, 0, 0, 0, 0, 0, 0, 0, 0, -1})));
    }

    @Test
    public void catalogRejectsDuplicatesAndFallsBack() {
        assertEquals(1, ItemCatalog.empty().get("x").getWidth());
        assertTrue(CATALOG.contains("rifle"));
        try {
            new ItemCatalog(Arrays.asList(MEDKIT, MEDKIT));
            throw new AssertionError("expected failure");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }
}
