package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class DeathRuleTest {

    private static final ItemSpec MEDKIT = new ItemSpec("medkit", 1, 1, 4, 0.5, false);
    private static final ItemSpec SUIT = new ItemSpec("suit", 3, 3, 1, 4.5, false, SlotKind.ARMOR);
    private static final ItemSpec QUEST = new ItemSpec("documents", 2, 1, 1, 0.1, false).withPersonal(true);
    private static final ItemSpec LOOSE_RIFLE = new ItemSpec("rifle", 4, 2, 1, 3.0, false, SlotKind.PRIMARY_WEAPON);
    private static final ItemSpec THROWAWAY_GEAR = new ItemSpec("rag_helmet", 2, 2, 1, 1.0, false, SlotKind.ARMOR).withPersonal(false);

    @Test
    public void defaultsFollowSlot() {
        assertFalse(MEDKIT.isPersonal());
        assertTrue(SUIT.isPersonal());
        assertTrue(QUEST.isPersonal());
        assertFalse(THROWAWAY_GEAR.isPersonal());
    }

    @Test
    public void flagSurvivesOtherCopies() {
        assertTrue(QUEST.withBonuses(1, 1).withUse(5, 2).isPersonal());
        assertFalse(THROWAWAY_GEAR.withBonuses(1, 1).isPersonal());
    }

    @Test
    public void consumablesAreLostPersonalStays() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().add(MEDKIT, 6); // две стопки: 4 и 2
        inv.getGrid().add(QUEST, 1);
        inv.getGrid().add(LOOSE_RIFLE, 1);
        inv.getGrid().add(THROWAWAY_GEAR, 1);
        List<PlacedItem> lost = DeathRule.applyDeath(inv);
        int medkits = 0;
        for (PlacedItem p : lost) {
            medkits += p.getSpec().getId().equals("medkit") ? p.getCount() : 0;
        }
        assertEquals(6, medkits);
        assertEquals(3, lost.size()); // 2 стопки аптечек + шлем
        assertEquals(0, inv.getGrid().totalCount("medkit"));
        assertEquals(0, inv.getGrid().totalCount("rag_helmet"));
        assertEquals(1, inv.getGrid().totalCount("documents"));
        assertEquals(1, inv.getGrid().totalCount("rifle"));
    }

    @Test
    public void equippedItemsAreNeverLost() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().add(SUIT, 1);
        assertTrue(inv.equipFromGrid(0, 0, SlotKind.ARMOR, 0));
        inv.getGrid().add(MEDKIT, 2);
        DeathRule.applyDeath(inv);
        assertNotNull(inv.getLoadout().get(SlotKind.ARMOR, 0));
        assertEquals(0, inv.getGrid().totalCount("medkit"));
    }

    @Test
    public void emptyInventoryLosesNothing() {
        assertTrue(DeathRule.applyDeath(new PlayerInventory()).isEmpty());
        assertNull(new PlayerInventory().getLoadout().get(SlotKind.ARMOR, 0));
    }
}
