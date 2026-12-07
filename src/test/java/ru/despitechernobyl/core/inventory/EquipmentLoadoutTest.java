package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EquipmentLoadoutTest {

    private static ItemSpec item(String id, SlotKind kind, double weight) {
        return new ItemSpec(id, 1, 1, 1, weight, false, kind);
    }

    @Test
    public void slotCounts() {
        EquipmentLoadout l = new EquipmentLoadout();
        assertEquals(6, l.slotCount(SlotKind.DEVICE));
        assertEquals(1, l.slotCount(SlotKind.ARMOR));
        assertEquals(1, l.slotCount(SlotKind.BACKPACK));
        assertEquals(0, l.slotCount(SlotKind.ARTIFACT_CONTAINER)); // отдельного слота нет, он делит слот рюкзака
        assertEquals(1, l.slotCount(SlotKind.GRENADE));
    }

    @Test
    public void equipOnlyMatchingKind() {
        EquipmentLoadout l = new EquipmentLoadout();
        ItemSpec armor = item("armor", SlotKind.ARMOR, 5);
        assertFalse(l.equip(armor, SlotKind.KNIFE, 0));
        assertTrue(l.equip(armor, SlotKind.ARMOR, 0));
        assertSame(armor, l.get(SlotKind.ARMOR, 0));
    }

    @Test
    public void occupiedSlotRejectsSecondItem() {
        EquipmentLoadout l = new EquipmentLoadout();
        assertTrue(l.equip(item("a", SlotKind.ARMOR, 1), SlotKind.ARMOR, 0));
        assertFalse(l.equip(item("b", SlotKind.ARMOR, 1), SlotKind.ARMOR, 0));
        assertEquals("a", l.get(SlotKind.ARMOR, 0).getId());
    }

    @Test
    public void devicesFillSixSlotsThenFail() {
        EquipmentLoadout l = new EquipmentLoadout();
        assertEquals(0, l.equipFirstFree(item("plate", SlotKind.DEVICE, 2)));
        assertEquals(1, l.equipFirstFree(item("mesh", SlotKind.DEVICE, 1)));
        assertEquals(2, l.equipFirstFree(item("x", SlotKind.DEVICE, 1)));
        assertEquals(3, l.equipFirstFree(item("y", SlotKind.DEVICE, 1)));
        assertEquals(4, l.equipFirstFree(item("z", SlotKind.DEVICE, 1)));
        assertEquals(5, l.equipFirstFree(item("v", SlotKind.DEVICE, 1)));
        assertEquals(-1, l.equipFirstFree(item("w", SlotKind.DEVICE, 1)));
    }

    @Test
    public void badIndexAndNullAreSafe() {
        EquipmentLoadout l = new EquipmentLoadout();
        ItemSpec dev = item("d", SlotKind.DEVICE, 1);
        assertFalse(l.equip(dev, SlotKind.DEVICE, 6));
        assertFalse(l.equip(dev, SlotKind.DEVICE, -1));
        assertFalse(l.equip(null, SlotKind.DEVICE, 0));
        assertNull(l.get(SlotKind.DEVICE, 9));
        assertNull(l.unequip(SlotKind.DEVICE, 9));
        assertEquals(-1, l.equipFirstFree(ItemSpec.simple("plain")));
        assertEquals(-1, l.equipFirstFree(null));
    }

    @Test
    public void unequipReturnsItemAndFreesSlot() {
        EquipmentLoadout l = new EquipmentLoadout();
        ItemSpec nv = item("nvg", SlotKind.NIGHT_VISION, 0.8);
        l.equip(nv, SlotKind.NIGHT_VISION, 0);
        assertSame(nv, l.unequip(SlotKind.NIGHT_VISION, 0));
        assertNull(l.get(SlotKind.NIGHT_VISION, 0));
        assertNull(l.unequip(SlotKind.NIGHT_VISION, 0));
    }

    @Test
    public void weightCountsEquippedItems() {
        EquipmentLoadout l = new EquipmentLoadout();
        l.equip(item("armor", SlotKind.ARMOR, 5), SlotKind.ARMOR, 0);
        l.equipFirstFree(item("plate", SlotKind.DEVICE, 2));
        assertEquals(7.0, l.totalWeight(), 1e-9);
    }

    @Test
    public void plainItemsHaveNoSlotKind() {
        assertNull(ItemSpec.simple("junk").getSlotKind());
    }

    @Test(expected = IllegalArgumentException.class)
    public void tooManyDeviceSlotsRejected() {
        new EquipmentLoadout(9);
    }

    @Test
    public void backpackAndArtifactContainerShareOneSlot() {
        EquipmentLoadout l = new EquipmentLoadout();
        ItemSpec pack = item("pack", SlotKind.BACKPACK, 2);
        ItemSpec box = item("artbox", SlotKind.ARTIFACT_CONTAINER, 1);
        assertTrue(l.equip(box, SlotKind.BACKPACK, 0));
        assertFalse(l.equip(pack, SlotKind.BACKPACK, 0)); // занято контейнером
        assertSame(box, l.unequip(SlotKind.BACKPACK, 0));
        assertTrue(l.equip(pack, SlotKind.BACKPACK, 0));
        assertFalse(l.equip(box, SlotKind.BACKPACK, 0)); // занято рюкзаком
        assertFalse(l.equip(box, SlotKind.ARTIFACT_CONTAINER, 0)); // отдельного слота нет
        assertEquals(-1, l.equipFirstFree(item("artbox2", SlotKind.ARTIFACT_CONTAINER, 1))); // слот рюкзака занят
    }

    @Test
    public void protectionSumsOverSuitAndModules() {
        EquipmentLoadout l = new EquipmentLoadout();
        l.equip(item("suit", SlotKind.ARMOR, 5).withProtection(ru.despitechernobyl.core.radiation.HazardType.RADIATION, 100.0),
                SlotKind.ARMOR, 0);
        l.equipFirstFree(item("module", SlotKind.DEVICE, 1).withProtection(ru.despitechernobyl.core.radiation.HazardType.RADIATION, 50.0));
        assertEquals(150.0, l.totalProtection(ru.despitechernobyl.core.radiation.HazardType.RADIATION), 1e-9);
        assertEquals(0.0, l.totalProtection(ru.despitechernobyl.core.radiation.HazardType.THERMAL), 1e-9);
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeProtectionRejected() {
        item("x", SlotKind.ARMOR, 1).withProtection(ru.despitechernobyl.core.radiation.HazardType.CHEMICAL, -1.0);
    }
}
