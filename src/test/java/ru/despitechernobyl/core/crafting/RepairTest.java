package ru.despitechernobyl.core.crafting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.SlotKind;

public class RepairTest {

    private static final ItemSpec LIGHT = new ItemSpec("light_suit", 3, 3, 1, 4.0, false, SlotKind.ARMOR).withRepairClass("armor_light");
    private static final ItemSpec HEAVY = new ItemSpec("heavy_suit", 4, 4, 1, 8.0, false, SlotKind.ARMOR).withRepairClass("armor_heavy");
    private static final ItemSpec NOKIT = new ItemSpec("rag_suit", 3, 3, 1, 2.0, false, SlotKind.ARMOR);
    private static final ItemSpec KIT_LIGHT = new ItemSpec("kit_light", 2, 1, 1, 0.5, false).withRepairKit("armor_light", 4, 4.0);
    private static final ItemSpec KIT_HEAVY = new ItemSpec("kit_heavy", 2, 1, 1, 0.5, false).withRepairKit("armor_heavy", 4, 6.0);

    private static PlayerInventory withKit(float kitCondition) {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(KIT_LIGHT, 1, 6, 5, false, kitCondition);
        return inv;
    }

    @Test
    public void kitsMatchOnlyTheirClass() {
        assertTrue(Repair.kitFits(LIGHT, KIT_LIGHT));
        assertFalse(Repair.kitFits(LIGHT, KIT_HEAVY));
        assertFalse(Repair.kitFits(HEAVY, KIT_LIGHT));
        assertFalse(Repair.kitFits(NOKIT, KIT_LIGHT));
        assertFalse(Repair.kitFits(KIT_LIGHT, KIT_LIGHT)); // ремнабор сам не чинится
    }

    @Test
    public void kitHasFourUsesOfTwentyFivePercent() {
        assertTrue(KIT_LIGHT.isRepairKit());
        assertTrue(KIT_LIGHT.isDurable());
        assertEquals(25.0F, Repair.amountPerUse(KIT_LIGHT), 0.0F);
        assertEquals(4, Repair.usesLeft(KIT_LIGHT, 100.0F));
        assertEquals(3, Repair.usesLeft(KIT_LIGHT, 75.0F));
        assertEquals(1, Repair.usesLeft(KIT_LIGHT, 25.0F));
        assertEquals(0, Repair.usesLeft(KIT_LIGHT, 0.0F));
    }

    @Test
    public void repairTakesItemAndKitThenReturnsRepaired() {
        PlayerInventory inv = withKit(100.0F);
        inv.getGrid().place(LIGHT, 1, 0, 0, false, 40.0F);
        Repair.Ticket t = Repair.begin(inv, Repair.Target.grid(0, 0), null);
        assertNotNull(t);
        assertEquals(0, inv.getGrid().items().size()); // всё у верстака
        assertFalse(t.advance(3.9));
        assertTrue(t.advance(0.1));
        assertEquals(65.0F, t.repairedCondition(), 0.0F);
        List<Repair.Leftover> left = Repair.finish(inv, t);
        assertTrue(left.isEmpty());
        assertEquals(65.0F, inv.getGrid().itemAt(0, 0).getCondition(), 0.0F);
        assertEquals(75.0F, inv.getGrid().itemAt(6, 5).getCondition(), 0.0F);
    }

    @Test
    public void lastUseConsumesKit() {
        PlayerInventory inv = withKit(25.0F);
        inv.getGrid().place(LIGHT, 1, 0, 0, false, 10.0F);
        Repair.Ticket t = Repair.begin(inv, Repair.Target.grid(0, 0), null);
        Repair.finish(inv, t);
        assertNull(inv.getGrid().itemAt(6, 5));
        assertEquals(35.0F, inv.getGrid().itemAt(0, 0).getCondition(), 0.0F);
    }

    @Test
    public void repairCapsAtHundred() {
        PlayerInventory inv = withKit(100.0F);
        inv.getGrid().place(LIGHT, 1, 0, 0, false, 90.0F);
        Repair.Ticket t = Repair.begin(inv, Repair.Target.grid(0, 0), null);
        Repair.finish(inv, t);
        assertEquals(100.0F, inv.getGrid().itemAt(0, 0).getCondition(), 0.0F);
    }

    @Test
    public void brokenItemCanBeRepaired() {
        PlayerInventory inv = withKit(100.0F);
        inv.getGrid().place(LIGHT, 1, 0, 0, false, 0.0F);
        Repair.Ticket t = Repair.begin(inv, Repair.Target.grid(0, 0), null);
        assertNotNull(t);
        Repair.finish(inv, t);
        assertEquals(25.0F, inv.getGrid().itemAt(0, 0).getCondition(), 0.0F);
    }

    @Test
    public void equippedItemGoesBackToItsSlot() {
        PlayerInventory inv = withKit(100.0F);
        inv.getLoadout().equip(LIGHT, SlotKind.ARMOR, 0, 20.0F);
        Repair.Ticket t = Repair.begin(inv, Repair.Target.equipped(SlotKind.ARMOR, 0), null);
        assertNotNull(t);
        assertNull(inv.getLoadout().get(SlotKind.ARMOR, 0));
        Repair.finish(inv, t);
        assertEquals(45.0F, inv.getLoadout().getCondition(SlotKind.ARMOR, 0), 0.0F);
    }

    @Test
    public void cancelReturnsEverythingUnchanged() {
        PlayerInventory inv = withKit(50.0F);
        inv.getGrid().place(LIGHT, 1, 0, 0, false, 40.0F);
        Repair.Ticket t = Repair.begin(inv, Repair.Target.grid(0, 0), null);
        assertTrue(Repair.cancel(inv, t).isEmpty());
        assertEquals(40.0F, inv.getGrid().itemAt(0, 0).getCondition(), 0.0F);
        assertEquals(50.0F, inv.getGrid().itemAt(6, 5).getCondition(), 0.0F);
    }

    @Test
    public void failuresChangeNothing() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(LIGHT, 1, 0, 0, false, 40.0F);
        Repair.Failure[] why = new Repair.Failure[1];
        assertNull(Repair.begin(inv, Repair.Target.grid(0, 0), why));
        assertEquals(Repair.Failure.NO_KIT, why[0]);
        assertNull(Repair.begin(inv, Repair.Target.grid(5, 5), why));
        assertEquals(Repair.Failure.NO_TARGET, why[0]);
        inv.getGrid().place(KIT_HEAVY, 1, 6, 5, false, 100.0F); // чужой класс не подходит
        assertNull(Repair.begin(inv, Repair.Target.grid(0, 0), why));
        assertEquals(Repair.Failure.NO_KIT, why[0]);
        inv.getGrid().place(KIT_LIGHT, 1, 6, 4, false, 100.0F);
        inv.getGrid().setCondition(0, 0, 100.0F);
        assertNull(Repair.begin(inv, Repair.Target.grid(0, 0), why));
        assertEquals(Repair.Failure.FULL, why[0]);
        assertEquals(3, inv.getGrid().items().size());
    }

    @Test
    public void usesTheMostWornKitFirst() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(KIT_LIGHT, 1, 6, 5, false, 100.0F);
        inv.getGrid().place(KIT_LIGHT, 1, 6, 4, false, 50.0F);
        PlacedItem kit = Repair.findKit(inv, LIGHT);
        assertEquals(50.0F, kit.getCondition(), 0.0F);
    }

    @Test
    public void candidatesListEquippedThenPack() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(LIGHT, SlotKind.ARMOR, 0, 60.0F);
        inv.getGrid().place(HEAVY, 1, 0, 0, false, 30.0F);
        inv.getGrid().place(KIT_LIGHT, 1, 6, 5, false);
        List<Repair.Candidate> c = Repair.candidates(inv);
        assertEquals(2, c.size());
        assertTrue(c.get(0).getTarget().isEquipped());
        assertEquals("heavy_suit", c.get(1).getSpec().getId());
    }
}
