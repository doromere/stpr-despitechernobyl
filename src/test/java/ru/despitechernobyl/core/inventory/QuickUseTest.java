package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class QuickUseTest {

    private static final ItemSpec BANDAGE = new ItemSpec("bandage", 1, 1, 8, 0.1, false).withUse(new UseProfile(0, 4, 0, 0, 2));
    private static final ItemSpec MEDKIT = new ItemSpec("medkit", 1, 1, 4, 0.5, false).withUse(new UseProfile(0, 10, 0, 0, 4));
    private static final ItemSpec ANTI_RAD = new ItemSpec("anti_rad", 1, 1, 4, 0.2, false).withUse(new UseProfile(30, 0, 0, 0, 2));
    private static final ItemSpec FOOD = new ItemSpec("canned_food", 1, 1, 4, 0.4, false).withUse(new UseProfile(0, 0, 6, 0.6, 2));
    private static final ItemSpec SCRAP = new ItemSpec("scrap", 1, 1, 16, 0.5, false);

    @Test
    public void healingChoosesTheSmallestThatCoversTheMissingHealth() {
        List<ItemSpec> all = Arrays.asList(MEDKIT, BANDAGE, ANTI_RAD, SCRAP);
        assertEquals("bandage", QuickUse.chooseHealing(all, 3.0).getId()); // бинта хватает
        assertEquals("bandage", QuickUse.chooseHealing(all, 4.0).getId());
        assertEquals("medkit", QuickUse.chooseHealing(all, 7.0).getId()); // бинта мало, нужна аптечка
        assertEquals("medkit", QuickUse.chooseHealing(all, 18.0).getId()); // ничего не хватает: берём самое сильное
    }

    @Test
    public void healingNeedsMissingHealthAndAHealingItem() {
        assertNull(QuickUse.chooseHealing(Arrays.asList(MEDKIT, BANDAGE), 0.0));
        assertNull(QuickUse.chooseHealing(Arrays.asList(ANTI_RAD, FOOD, SCRAP), 10.0));
        assertNull(QuickUse.chooseHealing(Collections.<ItemSpec>emptyList(), 10.0));
    }

    @Test
    public void wheelListsEachUsableKindOnceInStableOrder() {
        InventoryGrid grid = new InventoryGrid(9, 12, false);
        grid.place(FOOD, 2, 0, 0, false);
        grid.place(MEDKIT, 1, 1, 0, false);
        grid.place(SCRAP, 5, 2, 0, false);
        grid.place(MEDKIT, 1, 3, 0, false);
        grid.place(ANTI_RAD, 2, 4, 0, false);
        grid.place(BANDAGE, 3, 5, 0, false);
        List<ItemSpec> wheel = QuickUse.wheelItems(grid, 6);
        assertEquals(4, wheel.size());
        assertEquals("bandage", wheel.get(0).getId());
        assertEquals("medkit", wheel.get(1).getId());
        assertEquals("anti_rad", wheel.get(2).getId());
        assertEquals("canned_food", wheel.get(3).getId());
        assertEquals(2, QuickUse.wheelItems(grid, 2).size()); // обрезка по числу секторов
        assertEquals(2, QuickUse.healingItems(grid).size());
    }

    @Test
    public void canStartOnlyWhenTheEffectIsNeeded() {
        PlayerNeeds full = new PlayerNeeds(0, 20, 20, 20);
        PlayerNeeds hurt = new PlayerNeeds(0, 12, 20, 20);
        PlayerNeeds hungry = new PlayerNeeds(0, 20, 20, 8);
        PlayerNeeds sick = new PlayerNeeds(40, 20, 20, 20);
        assertFalse(ItemUse.canStart(BANDAGE, full));
        assertTrue(ItemUse.canStart(BANDAGE, hurt));
        assertFalse(ItemUse.canStart(FOOD, full));
        assertTrue(ItemUse.canStart(FOOD, hungry));
        assertFalse(ItemUse.canStart(ANTI_RAD, hurt));
        assertTrue(ItemUse.canStart(ANTI_RAD, sick));
        assertFalse(ItemUse.canStart(SCRAP, new PlayerNeeds(50, 1, 20, 0)));
    }

    @Test
    public void useProfileSurvivesOtherCopiesAndRejectsBadValues() {
        ItemSpec copy = MEDKIT.withBonuses(1, 1);
        assertEquals(10.0, copy.getHeal(), 1e-9);
        assertEquals(4.0, copy.getUseSeconds(), 1e-9);
        assertTrue(copy.isUsable());
        try {
            new UseProfile(-1, 0, 0, 0, 0);
            throw new AssertionError("ожидали IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // отрицательные значения запрещены
        }
    }

    @Test
    public void coolingGelGoesAfterOtherCuresAndBeforeFood() {
        ItemSpec psi = new ItemSpec("psi_blocker", 1, 1, 4, 0.2, false).withUse(new UseProfile(0, 0, 0, 0, 2, 0, 30));
        ItemSpec gel = new ItemSpec("cooling_gel", 1, 1, 4, 0.2, false).withUse(new UseProfile(0, 0, 0, 0, 2, 0, 0, 30));
        assertTrue(QuickUse.category(psi) < QuickUse.category(gel));
        assertTrue(QuickUse.category(gel) < QuickUse.category(FOOD));
        InventoryGrid grid = new InventoryGrid(9, 12, false);
        grid.place(FOOD, 1, 0, 0, false);
        grid.place(gel, 1, 1, 0, false);
        grid.place(psi, 1, 2, 0, false);
        List<ItemSpec> wheel = QuickUse.wheelItems(grid, 6);
        assertEquals("psi_blocker", wheel.get(0).getId());
        assertEquals("cooling_gel", wheel.get(1).getId());
        assertEquals("canned_food", wheel.get(2).getId());
    }
}
