package ru.despitechernobyl.core.crafting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.upgrade.ArmorStats;
import ru.despitechernobyl.core.upgrade.UpgradeRules;

public class UpgradeTest {

    private static final ItemSpec SUIT = new ItemSpec("suit", 3, 3, 1, 10.0, false, SlotKind.ARMOR)
            .withRepairClass("armor_light").withBulletResist(10.0).withProtection(HazardType.RADIATION, 100.0);
    private static final ItemSpec KIT = new ItemSpec("kit", 1, 1, 4, 0.5, false);
    private static final ItemSpec CLOTH = new ItemSpec("cloth", 1, 1, 8, 0.1, false);
    private static final ItemSpec GLUE = new ItemSpec("glue", 1, 1, 8, 0.1, false);
    private static final ItemSpec CERAMIC = new ItemSpec("ceramic", 1, 1, 1, 1.0, false);
    private static final ItemSpec IMPR1 = new ItemSpec("impr1", 1, 1, 1, 0.1, false);
    private static final ItemSpec IMPR2 = new ItemSpec("impr2", 1, 1, 1, 0.1, false);
    private static final ItemSpec POLYMER = new ItemSpec("polymer", 1, 1, 1, 0.1, false);
    private static final ItemSpec STIM = new ItemSpec("stim", 1, 1, 1, 0.1, false);
    private static final ItemCatalog CATALOG = new ItemCatalog(Arrays.asList(SUIT, KIT, CLOTH, GLUE, CERAMIC, IMPR1, IMPR2, POLYMER, STIM));

    private static UpgradeRules rules() {
        Map<HazardType, Double> r5 = new EnumMap<>(HazardType.class);
        r5.put(HazardType.RADIATION, 5.0);
        Map<HazardType, Double> r10 = new EnumMap<>(HazardType.class);
        r10.put(HazardType.RADIATION, 10.0);
        List<UpgradeRules.ModDef> mods = Arrays.asList(
                new UpgradeRules.ModDef("ceramic", "ceramic", "plating", 10.0, null, 0.0, 0.0, null),
                new UpgradeRules.ModDef("impr1", "impr1", "impregnation", 0.0, r5, 0.0, 0.0, null),
                new UpgradeRules.ModDef("impr2", "impr2", "impregnation", 0.0, r10, 0.0, 0.0, null),
                new UpgradeRules.ModDef("polymer", "polymer", "weight", 0.0, null, -20.0, 0.0, null),
                new UpgradeRules.ModDef("stim", "stim", "stim", 0.0, null, 0.0, 0.1, Collections.singletonList("armor_heavy")));
        List<UpgradeRules.ClassDef> classes = Collections.singletonList(new UpgradeRules.ClassDef("armor_light", "kit", 2,
                Arrays.asList(new Ingredient("cloth", 1), new Ingredient("glue", 1))));
        return new UpgradeRules(10, new double[] {0.5, 1.2, 2.2, 3.5, 5, 7, 9.5, 12.5, 16, 20},
                new double[] {0.05, 0.10, 0.15, 0.20, 0.25, 0.30, 0.40, 0.50, 0.60, 0.70},
                new int[] {1, 1, 1, 2, 2, 2, 3, 3, 3, 4}, 6.0, 5.0, classes, mods);
    }

    private static Random fixed(final double value) {
        return new Random() {
            @Override
            public double nextDouble() {
                return value;
            }
        };
    }

    @Before
    public void install() {
        UpgradeRules.install(rules());
    }

    @After
    public void uninstall() {
        UpgradeRules.install(null);
    }

    private static PlayerInventory withMaterials(int kits, int cloth, int glue) {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(SUIT, 1, 0, 0, false);
        if (kits > 0) {
            inv.getGrid().place(KIT, kits, 5, 0, false);
        }
        if (cloth > 0) {
            inv.getGrid().place(CLOTH, cloth, 6, 0, false);
        }
        if (glue > 0) {
            inv.getGrid().place(GLUE, glue, 7, 0, false);
        }
        return inv;
    }

    // ---------------------------------------------------------------- свойства

    @Test
    public void stateEqualityAndNormalization() {
        assertEquals(ItemState.NEW, new ItemState(100.0F, 0, null));
        ItemState up = new ItemState(100.0F, 3, Arrays.asList("b", "a"));
        assertEquals(Arrays.asList("a", "b"), up.getMods());
        assertFalse(up.equals(up.withGrade(4)));
        assertEquals(ItemState.NEW, up.normalizedFor(KIT)); // у обычного предмета ни износа, ни ступени
        assertEquals(up, up.normalizedFor(SUIT));
    }

    @Test
    public void bulletResistGrowsFasterWithGrade() {
        double base = ArmorStats.bulletResist(SUIT, ItemState.NEW);
        assertEquals(10.0, base, 1e-9);
        double g1 = ArmorStats.bulletResist(SUIT, ItemState.NEW.withGrade(1)) - base;
        double g5 = ArmorStats.bulletResist(SUIT, ItemState.NEW.withGrade(5)) - base;
        double g10 = ArmorStats.bulletResist(SUIT, ItemState.NEW.withGrade(10)) - base;
        assertTrue("first grade is barely noticeable", g1 < 1.0);
        assertEquals(5.0, g5, 1e-9);
        assertEquals(20.0, g10, 1e-9);
        double step9to10 = g10 - (ArmorStats.bulletResist(SUIT, ItemState.NEW.withGrade(9)) - base);
        assertTrue("later steps give more than the first", step9to10 > g1 * 5);
    }

    @Test
    public void wornArmorLosesBulletResistAndModsStillCount() {
        ItemState s = ItemState.NEW.withGrade(5).withMod("ceramic");
        assertEquals(25.0, ArmorStats.bulletResist(SUIT, s), 1e-9); // 10 + 5 + 10
        assertEquals(12.5, ArmorStats.bulletResist(SUIT, s.withCondition(50.0F)), 1e-9);
        assertEquals(0.0, ArmorStats.bulletResist(SUIT, s.withCondition(0.0F)), 1e-9);
    }

    @Test
    public void protectionModsAndWeight() {
        ItemState s = ItemState.NEW.withMod("impr2").withMod("polymer");
        assertEquals(110.0, ArmorStats.protection(SUIT, s, HazardType.RADIATION), 1e-9);
        assertEquals(55.0, ArmorStats.protection(SUIT, s.withCondition(50.0F), HazardType.RADIATION), 1e-9);
        assertEquals(0.8, ArmorStats.weightFactor(SUIT, s), 1e-9);
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(SUIT, SlotKind.ARMOR, 0, s);
        assertEquals(8.0, inv.totalWeight(), 1e-9);
        assertEquals(110.0, inv.protectionRating(HazardType.RADIATION), 1e-9);
        assertEquals(10.0, inv.bulletResistance(), 1e-9);
    }

    @Test
    public void bulletResistanceIsCapped() {
        UpgradeRules.install(new UpgradeRules(10, new double[] {500}, new double[0], new int[0], 1, 1,
                Collections.<UpgradeRules.ClassDef>emptyList(), Collections.<UpgradeRules.ModDef>emptyList()));
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(SUIT, SlotKind.ARMOR, 0, ItemState.NEW.withGrade(3));
        assertEquals(ArmorStats.MAX_BULLET_RESIST, inv.bulletResistance(), 1e-9);
    }

    @Test
    public void regenFromModsOnlyWhileNotBroken() {
        ItemSpec heavy = new ItemSpec("heavy", 4, 4, 1, 12.0, false, SlotKind.ARMOR).withRepairClass("armor_heavy");
        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(heavy, SlotKind.ARMOR, 0, ItemState.NEW.withMod("stim"));
        assertEquals(0.1, inv.getLoadout().totalRegenPerSecond(), 1e-9);
        inv.getLoadout().setCondition(SlotKind.ARMOR, 0, 0.0F);
        assertEquals(0.0, inv.getLoadout().totalRegenPerSecond(), 1e-9);
    }

    // ---------------------------------------------------------------- хранение и стопки

    @Test
    public void gradeAndModsSurviveMovesAndStorage() {
        PlayerInventory inv = new PlayerInventory();
        ItemState s = new ItemState(80.0F, 4, Arrays.asList("ceramic", "impr1"));
        inv.getGrid().place(SUIT, 1, 0, 0, false, s);
        assertTrue(inv.equipFromGrid(0, 0, SlotKind.ARMOR, 0));
        assertEquals(s, inv.getLoadout().getState(SlotKind.ARMOR, 0));
        PlayerInventory back = InventoryCodec.decode(InventoryCodec.encode(inv), CATALOG).getInventory();
        assertEquals(s, back.getLoadout().getState(SlotKind.ARMOR, 0));
        assertTrue(back.unequipToGrid(SlotKind.ARMOR, 0));
        assertEquals(s, back.getGrid().items().get(0).getState());
    }

    @Test
    public void differentGradesDoNotMerge() {
        ItemSpec stackable = new ItemSpec("vest", 1, 1, 4, 1.0, false, SlotKind.ARMOR).withRepairClass("armor_light");
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().add(stackable, 1, ItemState.NEW.withGrade(1));
        inv.getGrid().add(stackable, 1, ItemState.NEW.withGrade(2));
        inv.getGrid().add(stackable, 1, ItemState.NEW.withGrade(2));
        assertEquals(2, inv.getGrid().items().size());
    }

    // ---------------------------------------------------------------- ступени

    @Test
    public void gradeUpgradeSuccessTakesKitAndMaterials() {
        PlayerInventory inv = withMaterials(2, 3, 3);
        Upgrade.Failure[] why = new Upgrade.Failure[1];
        Upgrade.Ticket t = Upgrade.beginGrade(inv, Repair.Target.grid(0, 0), CATALOG, rules(), why);
        assertNotNull(t);
        assertEquals(1, t.getTargetGrade());
        assertEquals(0.05, t.getFailChance(), 1e-9);
        assertEquals(1, inv.getGrid().totalCount("kit"));
        assertEquals(2, inv.getGrid().totalCount("cloth"));
        assertNull(inv.getGrid().itemAt(0, 0)); // предмет на верстаке
        assertFalse(t.advance(5.9));
        assertTrue(t.advance(0.1));
        Upgrade.Result r = Upgrade.finish(inv, t, fixed(0.99));
        assertTrue(r.isSuccess());
        assertEquals(1, inv.getGrid().itemAt(0, 0).getGrade());
        assertEquals(1, inv.getGrid().totalCount("kit")); // набор потрачен
    }

    @Test
    public void failedUpgradeDropsGradeByOneAndLosesMaterials() {
        PlayerInventory inv = withMaterials(1, 5, 5);
        inv.getGrid().setState(0, 0, ItemState.NEW.withGrade(3));
        Upgrade.Ticket t = Upgrade.beginGrade(inv, Repair.Target.grid(0, 0), CATALOG, rules(), null);
        assertEquals(4, t.getTargetGrade());
        assertEquals(0.20, t.getFailChance(), 1e-9);
        assertEquals(3, inv.getGrid().totalCount("cloth")); // ступень 4: материалов вдвое больше
        Upgrade.Result r = Upgrade.finish(inv, t, fixed(0.0)); // 0.0 < 0.20: срыв
        assertFalse(r.isSuccess());
        assertEquals(2, inv.getGrid().itemAt(0, 0).getGrade());
        assertEquals(0, inv.getGrid().totalCount("kit"));
        assertEquals(3, inv.getGrid().totalCount("cloth")); // не вернулись
    }

    @Test
    public void failureAtGradeZeroKeepsZero() {
        PlayerInventory inv = withMaterials(1, 1, 1);
        Upgrade.Ticket t = Upgrade.beginGrade(inv, Repair.Target.grid(0, 0), CATALOG, rules(), null);
        Upgrade.Result r = Upgrade.finish(inv, t, fixed(0.0));
        assertFalse(r.isSuccess());
        assertEquals(0, inv.getGrid().itemAt(0, 0).getGrade());
    }

    @Test
    public void damagedItemMustBeRepairedFirst() {
        PlayerInventory inv = withMaterials(1, 1, 1);
        inv.getGrid().setCondition(0, 0, 90.0F);
        Upgrade.Failure[] why = new Upgrade.Failure[1];
        assertNull(Upgrade.beginGrade(inv, Repair.Target.grid(0, 0), CATALOG, rules(), why));
        assertEquals(Upgrade.Failure.NEEDS_REPAIR, why[0]);
        assertEquals(1, inv.getGrid().totalCount("kit")); // ничего не списано
    }

    @Test
    public void missingMaterialsAndMaxGrade() {
        PlayerInventory inv = withMaterials(1, 1, 0);
        Upgrade.Failure[] why = new Upgrade.Failure[1];
        assertNull(Upgrade.beginGrade(inv, Repair.Target.grid(0, 0), CATALOG, rules(), why));
        assertEquals(Upgrade.Failure.NO_MATERIALS, why[0]);
        PlayerInventory maxed = withMaterials(1, 9, 9);
        maxed.getGrid().setState(0, 0, ItemState.NEW.withGrade(10));
        assertNull(Upgrade.beginGrade(maxed, Repair.Target.grid(0, 0), CATALOG, rules(), why));
        assertEquals(Upgrade.Failure.MAX_GRADE, why[0]);
    }

    @Test
    public void cancelReturnsEverything() {
        PlayerInventory inv = withMaterials(1, 1, 1);
        Upgrade.Ticket t = Upgrade.beginGrade(inv, Repair.Target.grid(0, 0), CATALOG, rules(), null);
        assertTrue(Upgrade.cancel(inv, t, CATALOG).isEmpty());
        assertEquals(1, inv.getGrid().totalCount("kit"));
        assertEquals(1, inv.getGrid().totalCount("cloth"));
        assertEquals(1, inv.getGrid().totalCount("glue"));
        assertEquals(0, inv.getGrid().itemAt(0, 0).getGrade());
    }

    @Test
    public void equippedSuitIsUpgradedAndPutBack() {
        PlayerInventory inv = withMaterials(1, 1, 1);
        assertTrue(inv.equipFromGrid(0, 0, SlotKind.ARMOR, 0));
        Upgrade.Ticket t = Upgrade.beginGrade(inv, Repair.Target.equipped(SlotKind.ARMOR, 0), CATALOG, rules(), null);
        assertNotNull(t);
        assertNull(inv.getLoadout().get(SlotKind.ARMOR, 0));
        Upgrade.finish(inv, t, fixed(0.9));
        assertEquals(1, inv.getLoadout().getState(SlotKind.ARMOR, 0).getGrade());
    }

    // ---------------------------------------------------------------- модификации

    private static PlayerInventory withMod(String... itemIds) {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(SUIT, 1, 0, 0, false);
        int x = 4;
        for (String id : itemIds) {
            inv.getGrid().place(CATALOG.get(id), 1, x++, 0, false);
        }
        return inv;
    }

    @Test
    public void installingModConsumesItemAndKeepsGrade() {
        PlayerInventory inv = withMod("ceramic");
        inv.getGrid().setState(0, 0, ItemState.NEW.withGrade(2));
        Upgrade.Ticket t = Upgrade.beginMod(inv, Repair.Target.grid(0, 0), "ceramic", CATALOG, rules(), null);
        assertNotNull(t);
        assertEquals(5.0, t.getSeconds(), 0.0);
        Upgrade.Result r = Upgrade.finish(inv, t, fixed(0.0)); // для модификации броска нет
        assertTrue(r.isSuccess());
        assertEquals(Collections.singletonList("ceramic"), inv.getGrid().itemAt(0, 0).getState().getMods());
        assertEquals(2, inv.getGrid().itemAt(0, 0).getGrade());
        assertEquals(0, inv.getGrid().totalCount("ceramic"));
    }

    @Test
    public void slotsGroupsAndClassLimitsMods() {
        PlayerInventory inv = withMod("impr2", "ceramic", "polymer", "stim");
        inv.getGrid().setState(0, 0, ItemState.NEW.withMod("impr1"));
        Upgrade.Failure[] why = new Upgrade.Failure[1];
        assertNull(Upgrade.beginMod(inv, Repair.Target.grid(0, 0), "impr2", CATALOG, rules(), why));
        assertEquals(Upgrade.Failure.DUPLICATE, why[0]); // вторая пропитка нельзя
        assertNull(Upgrade.beginMod(inv, Repair.Target.grid(0, 0), "stim", CATALOG, rules(), why));
        assertEquals(Upgrade.Failure.NOT_ALLOWED, why[0]); // только тяжёлым
        inv.getGrid().setState(0, 0, ItemState.NEW.withMod("impr1").withMod("ceramic"));
        assertNull(Upgrade.beginMod(inv, Repair.Target.grid(0, 0), "polymer", CATALOG, rules(), why));
        assertEquals(Upgrade.Failure.NO_SLOT, why[0]); // у лёгкого два слота
        assertEquals(1, inv.getGrid().totalCount("polymer"));
    }

    @Test
    public void modNeedsItemAndFullCondition() {
        PlayerInventory inv = withMod();
        Upgrade.Failure[] why = new Upgrade.Failure[1];
        assertNull(Upgrade.beginMod(inv, Repair.Target.grid(0, 0), "ceramic", CATALOG, rules(), why));
        assertEquals(Upgrade.Failure.NO_MATERIALS, why[0]);
        PlayerInventory worn = withMod("ceramic");
        worn.getGrid().setCondition(0, 0, 50.0F);
        assertNull(Upgrade.beginMod(worn, Repair.Target.grid(0, 0), "ceramic", CATALOG, rules(), why));
        assertEquals(Upgrade.Failure.NEEDS_REPAIR, why[0]);
    }

    @Test
    public void repairKeepsGradeAndMods() {
        ItemSpec kit = new ItemSpec("repkit", 2, 1, 1, 0.5, false).withRepairKit("armor_light", 4, 4.0);
        PlayerInventory inv = new PlayerInventory();
        ItemState s = new ItemState(40.0F, 3, Collections.singletonList("ceramic"));
        inv.getGrid().place(SUIT, 1, 0, 0, false, s);
        inv.getGrid().place(kit, 1, 6, 5, false);
        Repair.Ticket t = Repair.begin(inv, Repair.Target.grid(0, 0), null);
        Repair.finish(inv, t);
        ItemState after = inv.getGrid().itemAt(0, 0).getState();
        assertEquals(65.0F, after.getCondition(), 0.0F);
        assertEquals(3, after.getGrade());
        assertEquals(Collections.singletonList("ceramic"), after.getMods());
    }

    @Test
    public void candidatesAreUpgradableArmorOnly() {
        PlayerInventory inv = withMaterials(1, 1, 1);
        assertEquals(1, Upgrade.candidates(inv).size());
        assertEquals(1, Upgrade.modsInPack(withMod("ceramic", "polymer"), rules()).size() - 1);
    }
}
