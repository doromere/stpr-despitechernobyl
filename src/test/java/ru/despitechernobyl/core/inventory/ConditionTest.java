package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;
import ru.despitechernobyl.core.radiation.HazardType;

public class ConditionTest {

    private static final ItemSpec SUIT = new ItemSpec("suit", 3, 3, 1, 6.0, false, SlotKind.ARMOR).withProtection(HazardType.RADIATION, 200.0);
    private static final ItemSpec BANDAGE = new ItemSpec("bandage", 1, 1, 8, 0.1, false);
    private static final ItemSpec BACKPACK = new ItemSpec("pack", 3, 3, 1, 2.0, false, SlotKind.BACKPACK);
    private static final ItemCatalog CATALOG = new ItemCatalog(Arrays.asList(SUIT, BANDAGE, BACKPACK));

    @Test
    public void durableByKindAndOverride() {
        assertTrue(SUIT.isDurable());
        assertFalse(BANDAGE.isDurable());
        assertFalse(BACKPACK.isDurable());
        assertFalse(SUIT.withDurable(false).isDurable());
        assertTrue(BANDAGE.withDurable(true).isDurable());
    }

    @Test
    public void nonDurableItemsAlwaysFull() {
        InventoryGrid grid = new InventoryGrid(6, 6, true);
        grid.add(BANDAGE, 3, 20.0F);
        assertEquals(Condition.MAX, grid.items().get(0).getCondition(), 0.0F);
    }

    @Test
    public void differentConditionsDoNotMerge() {
        ItemSpec stackable = new ItemSpec("plate", 1, 1, 4, 1.0, false).withDurable(true);
        InventoryGrid grid = new InventoryGrid(6, 6, true);
        grid.add(stackable, 1, 100.0F);
        grid.add(stackable, 1, 40.0F);
        grid.add(stackable, 1, 40.0F);
        assertEquals(2, grid.items().size());
        assertEquals(3, grid.totalCount("plate"));
    }

    @Test
    public void moveKeepsConditionAndRefusesMergeOfDifferent() {
        ItemSpec stackable = new ItemSpec("plate", 1, 1, 4, 1.0, false).withDurable(true);
        InventoryGrid grid = new InventoryGrid(6, 6, true);
        grid.place(stackable, 1, 0, 0, false, 70.0F);
        grid.place(stackable, 1, 1, 0, false, 30.0F);
        assertEquals(MoveResult.BLOCKED, grid.move(0, 0, 1, 0, false));
        assertEquals(MoveResult.MOVED, grid.move(0, 0, 2, 2, false));
        assertEquals(70.0F, grid.itemAt(2, 2).getCondition(), 0.0F);
    }

    @Test
    public void equipAndUnequipKeepCondition() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(SUIT, 1, 0, 0, false, 35.0F);
        assertTrue(inv.equipFromGrid(0, 0, SlotKind.ARMOR, 0));
        assertEquals(35.0F, inv.getLoadout().getCondition(SlotKind.ARMOR, 0), 0.0F);
        assertTrue(inv.unequipToGrid(SlotKind.ARMOR, 0));
        assertEquals(35.0F, inv.getGrid().items().get(0).getCondition(), 0.0F);
    }

    @Test
    public void protectionIsProportionalToCondition() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(SUIT, SlotKind.ARMOR, 0, 100.0F);
        assertEquals(200.0, inv.protectionRating(HazardType.RADIATION), 1e-9);
        inv.getLoadout().setCondition(SlotKind.ARMOR, 0, 50.0F);
        assertEquals(100.0, inv.protectionRating(HazardType.RADIATION), 1e-9);
        inv.getLoadout().setCondition(SlotKind.ARMOR, 0, 0.0F);
        assertEquals(0.0, inv.protectionRating(HazardType.RADIATION), 1e-9);
        assertNotNull(inv.getLoadout().get(SlotKind.ARMOR, 0)); // сломанная броня остаётся надетой
    }

    @Test
    public void armorWearsFromDamageAndStopsAtZero() {
        EquipmentLoadout loadout = new EquipmentLoadout();
        loadout.equip(SUIT, SlotKind.ARMOR, 0, 100.0F);
        assertTrue(ArmorWear.apply(loadout, 4.0, 2.5)); // 4 * 2.5 = 10%
        assertEquals(90.0F, loadout.getCondition(SlotKind.ARMOR, 0), 1e-4F);
        assertTrue(ArmorWear.apply(loadout, 100.0, 2.5));
        assertEquals(0.0F, loadout.getCondition(SlotKind.ARMOR, 0), 0.0F);
        assertFalse(ArmorWear.apply(loadout, 5.0, 2.5)); // уже сломана, менять нечего
        assertFalse(ArmorWear.apply(loadout, 0.0, 2.5));
        assertFalse(ArmorWear.apply(loadout, 5.0, 0.0));
    }

    @Test
    public void transferKeepsCondition() {
        InventoryGrid from = new InventoryGrid(6, 6, true);
        InventoryGrid to = new InventoryGrid(6, 6, true);
        from.place(SUIT, 1, 0, 0, false, 12.0F);
        assertEquals(MoveResult.MOVED, GridTransfer.transfer(from, 0, 0, to, GridTransfer.AUTO, GridTransfer.AUTO));
        assertEquals(12.0F, to.items().get(0).getCondition(), 0.0F);
    }

    @Test
    public void sorterKeepsConditions() {
        InventoryGrid grid = new InventoryGrid(10, 6, true);
        grid.place(SUIT, 1, 7, 3, false, 20.0F);
        grid.place(SUIT, 1, 0, 0, false, 90.0F);
        GridSorter.sort(grid);
        float a = grid.items().get(0).getCondition();
        float b = grid.items().get(1).getCondition();
        assertEquals(110.0F, a + b, 1e-4F);
        assertEquals(90.0F, Math.max(a, b), 0.0F);
    }

    @Test
    public void codecRoundTripKeepsCondition() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(SUIT, 1, 0, 0, false, 64.0F);
        inv.getLoadout().equip(SUIT, SlotKind.ARMOR, 0, 18.5F);
        PlayerInventory back = InventoryCodec.decode(InventoryCodec.encode(inv), CATALOG).getInventory();
        assertEquals(64.0F, back.getGrid().itemAt(0, 0).getCondition(), 0.0F);
        assertEquals(18.5F, back.getLoadout().getCondition(SlotKind.ARMOR, 0), 0.0F);
        InventoryGrid grid = new InventoryGrid(9, 4, true);
        grid.place(SUIT, 1, 2, 1, false, 7.0F);
        InventoryGrid gridBack = GridCodec.decode(GridCodec.encode(grid), 9, 4, CATALOG);
        assertEquals(7.0F, gridBack.itemAt(2, 1).getCondition(), 0.0F);
    }

    @Test
    public void setConditionOnlyForDurable() {
        InventoryGrid grid = new InventoryGrid(6, 6, true);
        grid.place(SUIT, 1, 0, 0, false);
        grid.place(BANDAGE, 1, 4, 0, false);
        assertTrue(grid.setCondition(0, 0, 55.0F));
        assertEquals(55.0F, grid.itemAt(0, 0).getCondition(), 0.0F);
        assertFalse(grid.setCondition(4, 0, 55.0F));
        assertFalse(grid.setCondition(5, 5, 55.0F));
    }

    @Test
    public void conditionMathIsClamped() {
        assertEquals(100.0F, Condition.clamp(Float.NaN), 0.0F);
        assertEquals(0.0F, Condition.worn(5.0F, 50.0), 0.0F);
        assertEquals(100.0F, Condition.repaired(95.0F, 50.0), 0.0F);
        assertEquals(0.5, Condition.effectiveness(50.0F), 1e-9);
    }
}
