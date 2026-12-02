package ru.despitechernobyl.core.npc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.List;
import org.junit.Test;
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;

public class TechnicianRepairTest {

    private static final ItemSpec LIGHT_SUIT = new ItemSpec("suit_light", 3, 3, 1, 4.0, false, SlotKind.ARMOR)
            .withRepairClass("armor_light");
    private static final ItemSpec HEAVY_SUIT = new ItemSpec("suit_heavy", 4, 4, 1, 8.0, false, SlotKind.ARMOR)
            .withRepairClass("armor_heavy");
    private static final ItemSpec REPAIR_KIT = new ItemSpec("kit_light", 2, 1, 1, 0.8, false)
            .withRepairKit("armor_light", 4, 4.0);
    private static final ItemSpec BANDAGE = ItemSpec.simple("bandage");

    @Test
    public void costDependsOnMissingConditionAndRepairClass() {
        RepairServiceSpec service = new RepairServiceSpec(12L);
        assertEquals(0L, service.repairCost(LIGHT_SUIT, 100.0F));
        assertEquals(600L, service.repairCost(LIGHT_SUIT, 50.0F));   // 50% * 12 * 1.0
        assertEquals(1080L, service.repairCost(HEAVY_SUIT, 50.0F));  // 50% * 12 * 1.8
        assertEquals(0L, service.repairCost(REPAIR_KIT, 50.0F));
        assertEquals(0L, service.repairCost(BANDAGE, 50.0F));
    }

    @Test
    public void repairOneFixesEquippedAndPreservesUpgrades() {
        PlayerInventory inv = new PlayerInventory();
        ItemState upgraded = new ItemState(40.0F, 4, Collections.singletonList("ceramic_panels"));
        inv.getLoadout().equip(LIGHT_SUIT, SlotKind.ARMOR, 0, upgraded);
        inv.getGrid().place(REPAIR_KIT, 1, 0, 0, false, 50.0F);
        inv.getGrid().place(BANDAGE, 2, 3, 0, false);

        List<Repair.Candidate> cands = TechnicianRepair.candidates(inv);
        assertEquals(1, cands.size());
        assertTrue(cands.get(0).getTarget().isEquipped());

        MoneyBalance balance = new MoneyBalance(1000L);
        RepairServiceSpec service = new RepairServiceSpec(10L); // 60% * 10 = 600 руб.
        TechnicianRepair.Result res = TechnicianRepair.repairOne(
                inv, Repair.Target.equipped(SlotKind.ARMOR, 0), "suit_light", service, balance);

        assertEquals(TechnicianRepair.Status.OK, res.getStatus());
        assertEquals(600L, res.getTotalCost());
        assertEquals(400L, balance.getBalance());
        ItemState after = inv.getLoadout().getState(SlotKind.ARMOR, 0);
        assertEquals(Condition.MAX, after.getCondition(), 0.0F);
        assertEquals(4, after.getGrade());
        assertEquals(Collections.singletonList("ceramic_panels"), after.getMods());
    }

    @Test
    public void insufficientFundsMutatesNothing() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(LIGHT_SUIT, 1, 0, 0, false, 20.0F);
        MoneyBalance balance = new MoneyBalance(500L);
        RepairServiceSpec service = new RepairServiceSpec(10L); // 80% * 10 = 800 руб.

        TechnicianRepair.Result res = TechnicianRepair.repairOne(
                inv, Repair.Target.grid(0, 0), "suit_light", service, balance);

        assertEquals(TechnicianRepair.Status.NO_FUNDS, res.getStatus());
        assertEquals(800L, res.getTotalCost());
        assertEquals(500L, balance.getBalance());
        assertEquals(20.0F, inv.getGrid().itemAt(0, 0).getCondition(), 0.0F);
    }

    @Test
    public void repairAllRepairsBothEquippedAndGridAndSkipsIntact() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(LIGHT_SUIT, SlotKind.ARMOR, 0, 70.0F); // 30% * 10 * 1.0 = 300
        inv.getGrid().place(HEAVY_SUIT, 1, 0, 0, false, 50.0F);      // 50% * 10 * 1.8 = 900
        inv.getGrid().place(LIGHT_SUIT, 1, 4, 0, false, 100.0F);     // 0
        RepairServiceSpec service = new RepairServiceSpec(10L);

        assertEquals(2, TechnicianRepair.countDamaged(inv, service));
        assertEquals(1200L, TechnicianRepair.totalRepairCost(inv, service));

        MoneyBalance poor = new MoneyBalance(1199L);
        TechnicianRepair.Result fail = TechnicianRepair.repairAll(inv, service, poor);
        assertEquals(TechnicianRepair.Status.NO_FUNDS, fail.getStatus());
        assertEquals(70.0F, inv.getLoadout().getCondition(SlotKind.ARMOR, 0), 0.0F);
        assertEquals(50.0F, inv.getGrid().itemAt(0, 0).getCondition(), 0.0F);

        MoneyBalance rich = new MoneyBalance(1500L);
        TechnicianRepair.Result ok = TechnicianRepair.repairAll(inv, service, rich);
        assertEquals(TechnicianRepair.Status.OK, ok.getStatus());
        assertEquals(2, ok.getRepairedCount());
        assertEquals(1200L, ok.getTotalCost());
        assertEquals(300L, rich.getBalance());
        assertEquals(Condition.MAX, inv.getLoadout().getCondition(SlotKind.ARMOR, 0), 0.0F);
        assertEquals(Condition.MAX, inv.getGrid().itemAt(0, 0).getCondition(), 0.0F);
        assertFalse(TechnicianRepair.candidates(inv).isEmpty());
    }
}
