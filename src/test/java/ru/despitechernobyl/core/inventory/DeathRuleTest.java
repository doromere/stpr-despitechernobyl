package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.artifact.ArtifactStat;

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

    // --- артефакты в ячейках контейнера: пока не изучены (не личные), при смерти теряются; контейнер остаётся

    private ArtifactCatalog previousCatalog;
    private static final ItemSpec CONTAINER = new ItemSpec("t:container", 2, 2, 1, 1.0, false, SlotKind.ARTIFACT_CONTAINER);
    private static final ItemSpec UNSTUDIED = new ItemSpec("t:unstudied", 1, 1, 1, 0.4, false, SlotKind.ARTIFACT).withPersonal(false);
    private static final ItemSpec STUDIED = new ItemSpec("t:studied", 1, 1, 1, 0.4, false, SlotKind.ARTIFACT).withPersonal(true);

    @Before
    public void setUpCatalog() {
        previousCatalog = ArtifactCatalog.current();
        Map<String, Integer> containers = new HashMap<>();
        containers.put("t:container", 3);
        Map<ArtifactStat, Double> one = new java.util.EnumMap<>(ArtifactStat.class);
        one.put(ArtifactStat.CAPACITY, 5.0);
        ArtifactCatalog.setCurrent(new ArtifactCatalog(java.util.Arrays.asList(
                new ArtifactSpec("t:unstudied", one, Collections.<ArtifactSpec.SpawnRule>emptyList()),
                new ArtifactSpec("t:studied", one, Collections.<ArtifactSpec.SpawnRule>emptyList())), containers));
    }

    @After
    public void restoreCatalog() {
        ArtifactCatalog.setCurrent(previousCatalog);
    }

    @Test
    public void unstudiedArtifactsInCellsAreLostButTheContainerStays() {
        PlayerInventory inv = new PlayerInventory();
        assertTrue(inv.getLoadout().equip(CONTAINER, SlotKind.BACKPACK, 0));
        assertTrue(inv.getLoadout().equip(UNSTUDIED, SlotKind.ARTIFACT, 0));
        assertTrue(inv.getLoadout().equip(STUDIED, SlotKind.ARTIFACT, 1));
        assertTrue(inv.getLoadout().equip(UNSTUDIED, SlotKind.ARTIFACT, 2));
        List<PlacedItem> lost = DeathRule.applyDeath(inv);
        assertEquals(2, lost.size());
        for (PlacedItem p : lost) {
            assertEquals("t:unstudied", p.getSpec().getId());
            assertEquals(1, p.getCount());
        }
        assertNotNull(inv.getLoadout().get(SlotKind.BACKPACK, 0));
        assertNull(inv.getLoadout().get(SlotKind.ARTIFACT, 0));
        assertNotNull("a studied (personal) artifact stays", inv.getLoadout().get(SlotKind.ARTIFACT, 1));
        assertNull(inv.getLoadout().get(SlotKind.ARTIFACT, 2));
    }
}
