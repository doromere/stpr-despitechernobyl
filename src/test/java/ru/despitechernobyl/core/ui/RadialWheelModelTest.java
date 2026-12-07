package ru.despitechernobyl.core.ui;

import java.util.List;
import org.junit.Test;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.UseProfile;
import ru.despitechernobyl.core.ui.RadialWheelModel.SectorEntry;
import ru.despitechernobyl.core.ui.RadialWheelModel.SectorType;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Проверка модели 8 фиксированных секторов кругового меню (art/ui/new_circle.png).
 */
public class RadialWheelModelTest {

    @Test
    public void resolvesFixedEightSectorsAndCounts() {
        InventoryGrid grid = new InventoryGrid(9, 12, true);
        ItemSpec bandage = new ItemSpec("despitechernobyl:bandage", 1, 1, 8, 0.1, false)
                .withUse(new UseProfile(0, 10, 0, 0, 2.5, 0, 0, 0, 70));
        ItemSpec medkit = new ItemSpec("despitechernobyl:medkit", 1, 1, 4, 0.3, false)
                .withUse(new UseProfile(0, 40, 0, 0, 2.0, 0, 0, 0, 25));
        ItemSpec antirad = new ItemSpec("despitechernobyl:anti_rad", 1, 1, 4, 0.1, false)
                .withUse(new UseProfile(30, 0, 0, 0, 2.5, 0, 0, 0, 0));
        ItemSpec food = new ItemSpec("despitechernobyl:canned_food", 1, 1, 4, 0.4, false)
                .withUse(new UseProfile(0, 0, 8, 0.6, 2.0, 0, 0, 0, 0));
        ItemSpec bolt = new ItemSpec("despitechernobyl:bolt", 1, 1, 32, 0.05, false);

        grid.add(bandage, 3);
        grid.add(medkit, 2);
        grid.add(antirad, 1);
        grid.add(food, 3);
        grid.add(bolt, 24);

        List<SectorEntry> sectors = RadialWheelModel.resolve(grid);
        assertEquals(8, sectors.size());

        assertEquals(SectorType.BANDAGE, sectors.get(0).getType());
        assertEquals(3, sectors.get(0).getCount());
        assertTrue(sectors.get(0).hasItem());

        assertEquals(SectorType.MEDKIT, sectors.get(1).getType());
        assertEquals(2, sectors.get(1).getCount());

        assertEquals(SectorType.ANTIRAD, sectors.get(2).getType());
        assertEquals(1, sectors.get(2).getCount());

        assertEquals(SectorType.FOOD, sectors.get(3).getType());
        assertEquals(3, sectors.get(3).getCount());

        // Воды и гранат нет в рюкзаке — сектора на месте, но count=0
        assertEquals(SectorType.WATER, sectors.get(4).getType());
        assertFalse(sectors.get(4).hasItem());
        assertEquals(SectorType.GRENADE, sectors.get(5).getType());
        assertFalse(sectors.get(5).hasItem());

        assertEquals(SectorType.BOLT, sectors.get(6).getType());
        assertEquals(24, sectors.get(6).getCount());
        assertTrue(sectors.get(6).hasItem());

        // 8-й сектор пустой (+)
        assertEquals(SectorType.EMPTY, sectors.get(7).getType());
        assertTrue(sectors.get(7).isEmptySlot());
        assertNull(sectors.get(7).getItem());
    }
}
