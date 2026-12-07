package ru.despitechernobyl.core.inventory;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Проверка 5 вкладок-фильтров рюкзака (ВСЕ, ОРУЖИЕ, МЕДИЦИНА, АРТЕФАКТЫ, ПРОЧЕЕ).
 */
public class InventoryFilterTest {

    @Test
    public void categorizesItemsCorrectly() {
        ItemSpec rifle = new ItemSpec("despitechernobyl:ak74", 1, 1, 1, 3.2, false, SlotKind.PRIMARY_WEAPON);
        ItemSpec medkit = new ItemSpec("despitechernobyl:medkit", 1, 1, 4, 0.3, false)
                .withUse(new UseProfile(0, 40, 0, 0, 2.0, 0, 0, 0, 25));
        ItemSpec art = new ItemSpec("despitechernobyl:pustyshka", 1, 1, 1, 0.5, false, SlotKind.ARTIFACT);
        ItemSpec scrap = new ItemSpec("despitechernobyl:scrap_metal", 1, 1, 16, 0.4, false);

        assertTrue(InventoryFilter.ALL.matches(rifle));
        assertTrue(InventoryFilter.ALL.matches(medkit));
        assertTrue(InventoryFilter.ALL.matches(art));
        assertTrue(InventoryFilter.ALL.matches(scrap));

        assertTrue(InventoryFilter.WEAPONS.matches(rifle));
        assertFalse(InventoryFilter.WEAPONS.matches(medkit));

        assertTrue(InventoryFilter.MEDICINE.matches(medkit));
        assertFalse(InventoryFilter.MEDICINE.matches(scrap));

        assertTrue(InventoryFilter.ARTIFACTS.matches(art));
        assertFalse(InventoryFilter.ARTIFACTS.matches(rifle));

        assertTrue(InventoryFilter.OTHER.matches(scrap));
        assertFalse(InventoryFilter.OTHER.matches(medkit));
        assertFalse(InventoryFilter.OTHER.matches(art));
    }
}
