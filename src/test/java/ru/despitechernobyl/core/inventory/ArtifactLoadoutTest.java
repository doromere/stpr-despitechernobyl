package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.artifact.ArtifactStat;
import ru.despitechernobyl.core.radiation.HazardType;

/** Артефакты в контейнере: ячейки, действие свойств, снятие контейнера, сохранение. */
public class ArtifactLoadoutTest {

    private ArtifactCatalog previous;

    private static final ItemSpec CONTAINER3 = new ItemSpec("t:container3", 2, 2, 1, 1.0, false, SlotKind.ARTIFACT_CONTAINER);
    private static final ItemSpec CONTAINER2 = new ItemSpec("t:container2", 2, 2, 1, 1.0, false, SlotKind.ARTIFACT_CONTAINER);
    private static final ItemSpec BACKPACK = new ItemSpec("t:backpack", 2, 2, 1, 1.0, false, SlotKind.BACKPACK);
    private static final ItemSpec STONE = new ItemSpec("t:stone", 1, 1, 1, 0.5, false, SlotKind.ARTIFACT);
    private static final ItemSpec CRYSTAL = new ItemSpec("t:crystal", 1, 1, 1, 0.5, false, SlotKind.ARTIFACT);
    private static final ItemSpec JUNK = new ItemSpec("t:junk", 1, 1, 1, 0.5, false, SlotKind.ARTIFACT); // предмет с ячейкой артефакта, но не в справочнике артефактов

    @Before
    public void setUp() {
        previous = ArtifactCatalog.current();
        Map<String, Integer> containers = new HashMap<>();
        containers.put("t:container3", 3);
        containers.put("t:container2", 2);
        Map<ArtifactStat, Double> stone = new java.util.EnumMap<>(ArtifactStat.class);
        stone.put(ArtifactStat.CAPACITY, 15.0);
        stone.put(ArtifactStat.PROTECTION_RADIATION, 100.0);
        stone.put(ArtifactStat.REGEN, 0.2);
        stone.put(ArtifactStat.SPEED, 4.0);
        Map<ArtifactStat, Double> crystal = new java.util.EnumMap<>(ArtifactStat.class);
        crystal.put(ArtifactStat.CAPACITY, -50.0);
        crystal.put(ArtifactStat.STAMINA, -200.0);
        crystal.put(ArtifactStat.PROTECTION_THERMAL, -300.0);
        crystal.put(ArtifactStat.RADIATION_REMOVAL, 0.1);
        crystal.put(ArtifactStat.BULLET_RESIST, 12.0);
        ArtifactCatalog.setCurrent(new ArtifactCatalog(Arrays.asList(
                new ArtifactSpec("t:stone", stone, java.util.Collections.<ArtifactSpec.SpawnRule>emptyList()),
                new ArtifactSpec("t:crystal", crystal, java.util.Collections.<ArtifactSpec.SpawnRule>emptyList())), containers));
    }

    @After
    public void tearDown() {
        ArtifactCatalog.setCurrent(previous);
    }

    @Test
    public void noContainerNoCells() {
        EquipmentLoadout l = new EquipmentLoadout();
        assertEquals(0, l.activeArtifactSlots());
        assertFalse(l.canEquip(STONE, SlotKind.ARTIFACT, 0));
        assertEquals(-1, l.equipFirstFree(STONE));
    }

    @Test
    public void ordinaryBackpackGivesNoCells() {
        EquipmentLoadout l = new EquipmentLoadout();
        assertTrue(l.equip(BACKPACK, SlotKind.BACKPACK, 0));
        assertEquals(0, l.activeArtifactSlots());
        assertFalse(l.canEquip(STONE, SlotKind.ARTIFACT, 0));
    }

    @Test
    public void containerSizeDecidesCellsAndOnlyArtifactsFit() {
        EquipmentLoadout l = new EquipmentLoadout();
        assertTrue(l.equip(CONTAINER2, SlotKind.BACKPACK, 0));
        assertEquals(2, l.activeArtifactSlots());
        assertEquals(2, l.activeSlotCount(SlotKind.ARTIFACT));
        assertTrue(l.equip(STONE, SlotKind.ARTIFACT, 0));
        assertTrue(l.equip(CRYSTAL, SlotKind.ARTIFACT, 1));
        assertFalse(l.canEquip(STONE, SlotKind.ARTIFACT, 2)); // третьей ячейки нет
        assertFalse(l.canEquip(JUNK, SlotKind.ARTIFACT, 0)); // не артефакт из справочника
        assertFalse(l.canEquip(new ItemSpec("t:armor", 1, 1, 1, 1.0, false, SlotKind.ARMOR), SlotKind.ARTIFACT, 0));
    }

    @Test
    public void equipFirstFreeFillsActiveCellsOnly() {
        EquipmentLoadout l = new EquipmentLoadout();
        l.equip(CONTAINER2, SlotKind.BACKPACK, 0);
        assertEquals(0, l.equipFirstFree(STONE));
        assertEquals(1, l.equipFirstFree(CRYSTAL));
        assertEquals(-1, l.equipFirstFree(STONE));
    }

    @Test
    public void propertiesWorkOnlyInsideTheContainer() {
        PlayerInventory inv = new PlayerInventory();
        double capacity0 = inv.carryProfile().getCapacity();
        inv.getLoadout().equip(CONTAINER3, SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(STONE, SlotKind.ARTIFACT, 0);
        assertEquals(capacity0 + 15.0, inv.carryProfile().getCapacity(), 1e-9);
        assertEquals(100.0, inv.protectionRating(HazardType.RADIATION), 1e-9);
        assertEquals(0.2, inv.getLoadout().totalRegenPerSecond(), 1e-9);
        assertEquals(1.04, inv.getLoadout().artifactSpeedMultiplier(), 1e-9);
    }

    @Test
    public void minusesLowerValuesButStayInsideLimits() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(CONTAINER3, SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(CRYSTAL, SlotKind.ARTIFACT, 0);
        assertEquals(PlayerInventory.MIN_CAPACITY, inv.carryProfile().getCapacity(), 1e-9); // 60 - 50 = 10, но не меньше 20
        assertEquals(PlayerInventory.MIN_STAMINA, inv.carryProfile().getMaxStamina(), 1e-9);
        assertEquals(0.0, inv.protectionRating(HazardType.THERMAL), 1e-9); // защита не уходит ниже нуля
        assertEquals(12.0, inv.bulletResistance(), 1e-9);
        assertEquals(0.1, inv.getLoadout().artifactRadiationRemoval(), 1e-9);
    }

    @Test
    public void artifactsAddToSuitProtection() {
        PlayerInventory inv = new PlayerInventory();
        ItemSpec suit = new ItemSpec("t:suit", 2, 3, 1, 5.0, false, SlotKind.ARMOR).withProtection(HazardType.RADIATION, 50.0);
        inv.getLoadout().equip(suit, SlotKind.ARMOR, 0);
        inv.getLoadout().equip(CONTAINER3, SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(STONE, SlotKind.ARTIFACT, 0);
        assertEquals(150.0, inv.protectionRating(HazardType.RADIATION), 1e-9);
    }

    @Test
    public void removingContainerReturnsArtifactsToGrid() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(CONTAINER3, SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(STONE, SlotKind.ARTIFACT, 0);
        inv.getLoadout().equip(CRYSTAL, SlotKind.ARTIFACT, 2);
        assertTrue(inv.unequipToGrid(SlotKind.BACKPACK, 0));
        assertNull(inv.getLoadout().get(SlotKind.BACKPACK, 0));
        assertNull(inv.getLoadout().get(SlotKind.ARTIFACT, 0));
        assertNull(inv.getLoadout().get(SlotKind.ARTIFACT, 2));
        int found = 0;
        for (PlacedItem p : inv.getGrid().items()) {
            if (p.getSpec().getId().equals("t:stone") || p.getSpec().getId().equals("t:crystal") || p.getSpec().getId().equals("t:container3")) {
                found++;
            }
        }
        assertEquals(3, found);
    }

    @Test
    public void removingContainerWithoutRoomChangesNothing() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(CONTAINER3, SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(STONE, SlotKind.ARTIFACT, 0);
        inv.getLoadout().equip(CRYSTAL, SlotKind.ARTIFACT, 1);
        // забиваем сетку целиком одиночными клетками
        ItemSpec filler = new ItemSpec("t:filler", 1, 1, 1, 0.0, false);
        while (inv.getGrid().add(filler, 1) == 0) {
            // заполняем
        }
        assertFalse(inv.unequipToGrid(SlotKind.BACKPACK, 0));
        assertNotNull(inv.getLoadout().get(SlotKind.BACKPACK, 0));
        assertNotNull(inv.getLoadout().get(SlotKind.ARTIFACT, 0));
        assertNotNull(inv.getLoadout().get(SlotKind.ARTIFACT, 1));
    }

    @Test
    public void artifactsSurviveSaveAndLoad() {
        ItemCatalog items = new ItemCatalog(Arrays.asList(CONTAINER3, STONE, CRYSTAL));
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(CONTAINER3, SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(STONE, SlotKind.ARTIFACT, 1);
        inv.getLoadout().equip(CRYSTAL, SlotKind.ARTIFACT, 2);
        InventoryCodec.Decoded loaded = InventoryCodec.decode(InventoryCodec.encode(inv), items);
        EquipmentLoadout l = loaded.getInventory().getLoadout();
        assertEquals("t:container3", l.get(SlotKind.BACKPACK, 0).getId());
        assertEquals("t:stone", l.get(SlotKind.ARTIFACT, 1).getId());
        assertEquals("t:crystal", l.get(SlotKind.ARTIFACT, 2).getId());
        assertTrue(loaded.getLost().isEmpty());
    }

    @Test
    public void biggerContainerSwapKeepsNothingHidden() {
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(CONTAINER3, SlotKind.BACKPACK, 0);
        inv.getLoadout().equip(STONE, SlotKind.ARTIFACT, 2);
        assertTrue(inv.unequipToGrid(SlotKind.BACKPACK, 0));
        // надели меньший контейнер: артефакт в третьей ячейке уже вернулся в сетку, а не остался невидимым
        inv.getLoadout().equip(CONTAINER2, SlotKind.BACKPACK, 0);
        assertNull(inv.getLoadout().get(SlotKind.ARTIFACT, 2));
        assertEquals(0.0, inv.getLoadout().artifactBuild().capacityBonus(), 1e-9);
    }
}
