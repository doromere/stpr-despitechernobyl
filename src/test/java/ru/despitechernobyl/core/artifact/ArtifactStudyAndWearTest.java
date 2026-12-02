package ru.despitechernobyl.core.artifact;

import org.junit.Test;
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.DeathRule;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.npc.TechnicianRepair;
import ru.despitechernobyl.core.radiation.HazardType;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/** Проверка изучения артефактов, масштабирования эффективности, кодеков v4, правил смерти и износа по задачам. */
public class ArtifactStudyAndWearTest {

    private static final ItemSpec CONTAINER = new ItemSpec("test:art_box", 2, 2, 1, 1.0, false, SlotKind.ARTIFACT_CONTAINER);
    private static final ItemSpec ELEC_ART = new ItemSpec("test:art_elec", 1, 1, 1, 0.5, false, SlotKind.ARTIFACT).withPersonal(false);
    private static final ItemSpec REGEN_ART = new ItemSpec("test:art_regen", 1, 1, 1, 0.5, false, SlotKind.ARTIFACT).withPersonal(false);
    private static final ItemSpec MEDKIT = new ItemSpec("test:medkit", 1, 1, 4, 0.2, false);

    private static ItemCatalog testItemCatalog() {
        return new ItemCatalog(Arrays.asList(CONTAINER, ELEC_ART, REGEN_ART, MEDKIT));
    }

    private static ArtifactCatalog withTestArtifactCatalog() {
        ArtifactCatalog prev = ArtifactCatalog.current();
        Map<String, Integer> containers = Collections.singletonMap("test:art_box", 4);
        EnumMap<ArtifactStat, Double> elecFx = new EnumMap<>(ArtifactStat.class);
        elecFx.put(ArtifactStat.PROTECTION_ELECTRIC, 40.0);
        elecFx.put(ArtifactStat.RADIATION, 2.0);
        ArtifactSpec elec = new ArtifactSpec("test:art_elec", elecFx, Collections.<ArtifactSpec.SpawnRule>emptyList());

        EnumMap<ArtifactStat, Double> regenFx = new EnumMap<>(ArtifactStat.class);
        regenFx.put(ArtifactStat.REGEN, 0.4);
        ArtifactSpec regen = new ArtifactSpec("test:art_regen", regenFx, Collections.<ArtifactSpec.SpawnRule>emptyList());

        ArtifactCatalog.setCurrent(new ArtifactCatalog(Arrays.asList(elec, regen), containers));
        return prev;
    }

    @Test
    public void nonArtifactDropsStudyFlagsAndArtifactStaysNonRepairable() {
        assertTrue(ELEC_ART.isArtifact());
        assertTrue(ELEC_ART.hasCondition());
        assertFalse(ELEC_ART.isDurable());
        assertFalse(ELEC_ART.isRepairable());

        ItemState studied = ItemState.NEW.withStudied(75.0F).withCondition(60.0F);
        ItemState normArt = studied.normalizedFor(ELEC_ART);
        assertTrue(normArt.isStudied());
        assertEquals(75.0F, normArt.getEfficiency(), 0.01F);
        assertEquals(60.0F, normArt.getCondition(), 0.01F);

        ItemState normMed = studied.normalizedFor(MEDKIT);
        assertFalse(normMed.isStudied());
        assertEquals(Condition.MAX, normMed.getCondition(), 0.01F);
        assertTrue(normMed.isNew());

        ArtifactCatalog prev = withTestArtifactCatalog();
        try {
            PlayerInventory inv = new PlayerInventory();
            inv.getGrid().add(ELEC_ART, 1, studied);
            assertTrue(Repair.candidates(inv).isEmpty());
            assertTrue(TechnicianRepair.candidates(inv).isEmpty());
        } finally {
            ArtifactCatalog.setCurrent(prev);
        }
    }

    @Test
    public void codecsV4PreserveStudiedStateAndDeathRuleKeepsStudiedArtifacts() {
        ArtifactCatalog prev = withTestArtifactCatalog();
        try {
            ItemCatalog items = testItemCatalog();
            PlayerInventory inv = new PlayerInventory();
            inv.getLoadout().equip(CONTAINER, SlotKind.BACKPACK, 0);

            ItemState studiedBelt = ItemState.NEW.withStudied(82.0F).withCondition(91.5F);
            ItemState studiedPack = ItemState.NEW.withStudied(34.0F).withCondition(70.0F);
            inv.getLoadout().equip(ELEC_ART, SlotKind.ARTIFACT, 0, studiedBelt);
            inv.getLoadout().equip(REGEN_ART, SlotKind.ARTIFACT, 1, ItemState.NEW);
            inv.getGrid().add(ELEC_ART, 1, studiedPack);
            inv.getGrid().add(REGEN_ART, 1, ItemState.NEW);

            byte[] encoded = InventoryCodec.encode(inv);
            PlayerInventory decoded = InventoryCodec.decode(encoded, items).getInventory();
            assertEquals(studiedBelt, decoded.getLoadout().getState(SlotKind.ARTIFACT, 0));
            assertEquals(ItemState.NEW, decoded.getLoadout().getState(SlotKind.ARTIFACT, 1));

            InventoryGrid crate = new InventoryGrid(6, 4, true);
            crate.add(ELEC_ART, 1, studiedPack);
            InventoryGrid decodedCrate = GridCodec.decode(GridCodec.encode(crate), 6, 4, items);
            assertEquals(studiedPack, decodedCrate.items().get(0).getState());

            List<PlacedItem> lost = DeathRule.applyDeath(decoded);
            assertEquals(2, lost.size());
            assertNotNull(decoded.getLoadout().get(SlotKind.ARTIFACT, 0));
            assertNull(decoded.getLoadout().get(SlotKind.ARTIFACT, 1));
            assertEquals(1, decoded.getGrid().items().size());
            assertTrue(decoded.getGrid().items().get(0).getState().isStudied());
        } finally {
            ArtifactCatalog.setCurrent(prev);
        }
    }

    @Test
    public void efficiencyScalesPropertiesAndBrokenZeroesThem() {
        ArtifactCatalog prev = withTestArtifactCatalog();
        try {
            PlayerInventory inv = new PlayerInventory();
            inv.getLoadout().equip(CONTAINER, SlotKind.BACKPACK, 0);

            inv.getLoadout().equip(ELEC_ART, SlotKind.ARTIFACT, 0, ItemState.NEW);
            ArtifactBuild unstudied = inv.getLoadout().artifactBuild();
            assertEquals(40.0, unstudied.protection(HazardType.ELECTRIC), 0.001);
            assertEquals(2.0 * ArtifactBuild.RADIATION_UNIT, unstudied.radiationPerSecond(), 0.0001);

            inv.getLoadout().setState(SlotKind.ARTIFACT, 0, ItemState.NEW.withStudied(50.0F));
            ArtifactBuild half = inv.getLoadout().artifactBuild();
            assertEquals(20.0, half.protection(HazardType.ELECTRIC), 0.001);
            assertEquals(1.0 * ArtifactBuild.RADIATION_UNIT, half.radiationPerSecond(), 0.0001);

            inv.getLoadout().setCondition(SlotKind.ARTIFACT, 0, 0.0F);
            ArtifactBuild broken = inv.getLoadout().artifactBuild();
            assertEquals(0.0, broken.protection(HazardType.ELECTRIC), 0.001);
            assertEquals(0.0, broken.radiationPerSecond(), 0.0001);
        } finally {
            ArtifactCatalog.setCurrent(prev);
        }
    }

    @Test
    public void wearAppliesOnlyToStudiedArtifactsPerformingMatchingTasks() {
        ArtifactCatalog prev = withTestArtifactCatalog();
        try {
            PlayerInventory inv = new PlayerInventory();
            inv.getLoadout().equip(CONTAINER, SlotKind.BACKPACK, 0);
            inv.getLoadout().equip(ELEC_ART, SlotKind.ARTIFACT, 0, ItemState.NEW.withStudied(90.0F));
            inv.getLoadout().equip(REGEN_ART, SlotKind.ARTIFACT, 1, ItemState.NEW);

            assertTrue(ArtifactWear.wearForHazard(inv, HazardType.ELECTRIC, 0.4F));
            assertEquals(99.6F, inv.getLoadout().getCondition(SlotKind.ARTIFACT, 0), 0.001F);
            assertEquals(100.0F, inv.getLoadout().getCondition(SlotKind.ARTIFACT, 1), 0.001F);

            assertFalse(ArtifactWear.wearForHazard(inv, HazardType.ELECTRIC, 0.3F));
            assertEquals(99.3F, inv.getLoadout().getCondition(SlotKind.ARTIFACT, 0), 0.001F);

            inv.getLoadout().setState(SlotKind.ARTIFACT, 1, ItemState.NEW.withStudied(80.0F));
            assertFalse(ArtifactWear.wearForHazard(inv, HazardType.THERMAL, 1.0F));
            assertEquals(99.3F, inv.getLoadout().getCondition(SlotKind.ARTIFACT, 0), 0.001F);
            assertEquals(100.0F, inv.getLoadout().getCondition(SlotKind.ARTIFACT, 1), 0.001F);

            assertTrue(ArtifactWear.wearForStat(inv, ArtifactStat.REGEN, 0.5F));
            assertEquals(99.5F, inv.getLoadout().getCondition(SlotKind.ARTIFACT, 1), 0.001F);
            assertEquals(99.3F, inv.getLoadout().getCondition(SlotKind.ARTIFACT, 0), 0.001F);

            assertFalse(ArtifactWear.wearForStat(inv, ArtifactStat.RADIATION, 1.0F));
        } finally {
            ArtifactCatalog.setCurrent(prev);
        }
    }
}
