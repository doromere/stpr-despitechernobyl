package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlayerInventoryTest {

    private static final ItemSpec ARMOR = new ItemSpec("armor", 3, 3, 1, 6.0, false, SlotKind.ARMOR);
    private static final ItemSpec PACK = new ItemSpec("pack", 3, 3, 1, 2.0, false, SlotKind.BACKPACK).withBonuses(15.0, 20.0);
    private static final ItemSpec ART_BOX = new ItemSpec("artbox", 2, 2, 1, 1.0, false, SlotKind.ARTIFACT_CONTAINER);
    private static final ItemSpec MEDKIT = new ItemSpec("medkit", 1, 1, 5, 0.5, false);

    @Test
    public void defaultGridIs9x12WithoutRotation() {
        PlayerInventory inv = new PlayerInventory();
        assertEquals(9, inv.getGrid().getWidth());
        assertEquals(12, inv.getGrid().getHeight());
        assertFalse(inv.getGrid().isRotationAllowed());
    }

    @Test
    public void equipFromGridMovesItem() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(ARMOR, 1, 4, 2, false);
        assertTrue(inv.equipFromGrid(5, 3, SlotKind.ARMOR, 0));
        assertNull(inv.getGrid().itemAt(4, 2));
        assertEquals("armor", inv.getLoadout().get(SlotKind.ARMOR, 0).getId());
    }

    @Test
    public void equipFailureChangesNothing() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(ARMOR, 1, 0, 0, false);
        assertFalse(inv.equipFromGrid(0, 0, SlotKind.KNIFE, 0)); // не тот слот
        assertFalse(inv.equipFromGrid(9, 5, SlotKind.ARMOR, 0)); // пустая клетка
        assertNotNull(inv.getGrid().itemAt(0, 0));
    }

    @Test
    public void cannotEquipIntoOccupiedSlotAndItemStaysInGrid() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(ARMOR, 1, 0, 0, false);
        inv.getGrid().place(ARMOR, 1, 4, 0, false);
        assertTrue(inv.equipFromGrid(0, 0, SlotKind.ARMOR, 0));
        assertFalse(inv.equipFromGrid(4, 0, SlotKind.ARMOR, 0));
        assertNotNull(inv.getGrid().itemAt(4, 0));
    }

    @Test
    public void unequipNeedsRoomInGrid() {
        PlayerInventory full = new PlayerInventory(new InventoryGrid(3, 3, false), new EquipmentLoadout(), EncumbranceSettings.defaults());
        full.getLoadout().equip(ARMOR, SlotKind.ARMOR, 0);
        full.getGrid().place(MEDKIT, 1, 1, 1, false); // середина занята: 3×3 не поместится
        assertFalse(full.unequipToGrid(SlotKind.ARMOR, 0));
        assertNotNull(full.getLoadout().get(SlotKind.ARMOR, 0)); // осталось надето
        full.getGrid().remove(1, 1, 1);
        assertTrue(full.unequipToGrid(SlotKind.ARMOR, 0));
        assertNull(full.getLoadout().get(SlotKind.ARMOR, 0));
        assertEquals(1, full.getGrid().totalCount("armor"));
    }

    @Test
    public void backpackAndModulesRaiseCapacityButPlainContainerDoesNot() {
        PlayerInventory inv = new PlayerInventory();
        assertEquals(60.0, inv.carryProfile().getCapacity(), 1e-9);
        inv.getLoadout().equip(PACK, SlotKind.BACKPACK, 0);
        assertEquals(75.0, inv.carryProfile().getCapacity(), 1e-9);
        assertEquals(120.0, inv.carryProfile().getMaxStamina(), 1e-9);
        inv.getLoadout().unequip(SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(ART_BOX, SlotKind.BACKPACK, 0);
        assertEquals(60.0, inv.carryProfile().getCapacity(), 1e-9);
    }

    @Test
    public void weightIncludesGridAndEquipmentAndDrivesEncumbrance() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(ARMOR, SlotKind.ARMOR, 0); // 6
        inv.getGrid().add(new ItemSpec("ore", 1, 1, 50, 1.0, false), 56); // 56 + 6 = 62 > 60
        assertEquals(62.0, inv.totalWeight(), 1e-9);
        assertEquals(Encumbrance.Level.HEAVY, inv.encumbrance().getLevel());
        assertFalse(inv.encumbrance().canSprint());
        inv.getLoadout().unequip(SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(PACK, SlotKind.BACKPACK, 0); // вместимость 75, вес 64
        assertEquals(Encumbrance.Level.NORMAL, inv.encumbrance().getLevel());
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeBonusRejected() {
        MEDKIT.withBonuses(-1.0, 0.0);
    }

    @Test
    public void takeStackRemovesWholeStack() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(MEDKIT, 3, 2, 2, false);
        PlacedItem taken = inv.takeStack(2, 2);
        assertEquals(3, taken.getCount());
        assertEquals("medkit", taken.getSpec().getId());
        assertNull(inv.getGrid().itemAt(2, 2));
        assertNull(inv.takeStack(2, 2));
        assertNull(inv.takeStack(99, 99));
    }

    @Test
    public void dropIsNotHandledByCore() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(MEDKIT, 3, 0, 0, false);
        assertFalse(inv.apply(InventoryAction.drop(0, 0)));
        assertNotNull(inv.getGrid().itemAt(0, 0));
    }

    @Test
    public void hardLimitIsCapacityPlusBuffer() {
        PlayerInventory inv = new PlayerInventory();
        assertEquals(80.0, inv.hardLimit(), 1e-9);
        inv.getLoadout().equip(PACK, SlotKind.BACKPACK, 0);
        assertEquals(95.0, inv.hardLimit(), 1e-9);
    }

    @Test
    public void protectionRatingComesFromEquipment() {
        PlayerInventory inv = new PlayerInventory();
        ItemSpec suit = new ItemSpec("suit", 3, 4, 1, 4.0, false, SlotKind.ARMOR)
                .withProtection(ru.despitechernobyl.core.radiation.HazardType.RADIATION, 200.0);
        assertEquals(0.0, inv.protectionRating(ru.despitechernobyl.core.radiation.HazardType.RADIATION), 1e-9);
        inv.getLoadout().equip(suit, SlotKind.ARMOR, 0);
        assertEquals(200.0, inv.protectionRating(ru.despitechernobyl.core.radiation.HazardType.RADIATION), 1e-9);
    }

    @Test
    public void moduleBonusAddsToCapacity() {
        PlayerInventory inv = new PlayerInventory();
        ItemSpec mesh = new ItemSpec("mesh", 2, 2, 1, 1.0, false, SlotKind.DEVICE).withBonuses(10.0, 0.0);
        inv.getLoadout().equip(PACK, SlotKind.BACKPACK, 0);
        inv.getLoadout().equipFirstFree(mesh);
        assertEquals(85.0, inv.carryProfile().getCapacity(), 1e-9); // 60 + 15 + 10
        assertEquals(120.0, inv.carryProfile().getMaxStamina(), 1e-9);
    }

    @Test
    public void takeStackWithCountTakesPartAndClampsToWhatThereIs() {
        PlayerInventory inv = new PlayerInventory();
        ItemSpec can = new ItemSpec("can", 1, 1, 4, 0.4, false);
        inv.getGrid().place(can, 4, 0, 0, false);
        assertEquals(1, inv.takeStack(0, 0, 1).getCount());
        assertEquals(3, inv.getGrid().totalCount("can"));
        assertEquals(3, inv.takeStack(0, 0, 0).getCount()); // 0: вся стопка
        assertEquals(0, inv.getGrid().totalCount("can"));
        assertNull(inv.takeStack(0, 0, 1));
        inv.getGrid().place(can, 2, 0, 0, false);
        assertEquals(2, inv.takeStack(0, 0, 99).getCount()); // больше, чем есть: всё
    }

    @Test
    public void dropActionCarriesCount() throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        InventoryAction.drop(3, 2, 1).write(new java.io.DataOutputStream(bytes));
        InventoryAction read = InventoryAction.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())));
        assertEquals(1, read.getDropCount());
        assertEquals(3, read.getCellX());
        assertEquals(0, InventoryAction.drop(0, 0).getDropCount());
    }
}
