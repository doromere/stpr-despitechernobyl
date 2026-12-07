package ru.despitechernobyl.core.inventory;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

/** Проверка правил сетки с лимитом веса (личный схрон 9×36, 450 кг) и сохранности при изменении лимита. */
public class StashGridTest {

    private static final ItemSpec GUN = new ItemSpec("test:rifle", 4, 2, 1, 5.0, true, SlotKind.PRIMARY_WEAPON);
    private static final ItemSpec CRATE_PART = new ItemSpec("test:heavy_part", 2, 2, 10, 50.0, false);
    private static final ItemSpec AMMO = new ItemSpec("test:ammo", 1, 1, 30, 0.2, false);

    @Test
    public void defaultStashDimensionsAndWeightLimitAre450Kg() {
        InventoryGrid stash = StashDefaults.createGrid(StashDefaults.GRID_ROWS, StashDefaults.DEFAULT_MAX_WEIGHT);
        assertEquals(8, stash.getWidth());
        assertEquals(36, stash.getHeight());
        assertEquals(288, stash.freeCells());
        assertTrue(stash.hasWeightLimit());
        assertEquals(450.0, stash.getMaxWeight(), 0.001);
        assertEquals(450.0, stash.remainingWeight(), 0.001);
    }

    @Test
    public void weightLimitBlocksOverweightPlacementAndPartialTransfersRespectLimit() {
        InventoryGrid stash = StashDefaults.createGrid(StashDefaults.GRID_ROWS, StashDefaults.DEFAULT_MAX_WEIGHT);
        InventoryGrid pack = new InventoryGrid(9, 12, true);

        // 9 тяжёлых деталей по 50 кг = ровно 450 кг
        assertEquals(0, stash.add(CRATE_PART, 9));
        assertEquals(450.0, stash.totalWeight(), 0.001);
        assertEquals(0.0, stash.remainingWeight(), 0.001);

        // Лишние детали и пуля уже не лезут
        assertFalse(stash.place(GUN, 1, 0, 10, false));
        assertEquals(1, stash.add(AMMO, 1));

        // Перенос внутри полного схрона работает (вес не увеличивается)
        assertEquals(MoveResult.MOVED, stash.moveCount(0, 0, 0, 10, false, 9));

        // Снимем 1 деталь (-50 кг -> 400 кг) и добавим 9 винтовок по 5 кг -> 445 кг
        assertEquals(1, stash.remove(0, 10, 1));
        assertFalse(stash.place(GUN, 9, 0, 12, false)); // GUN maxStack=1
        assertEquals(0, stash.add(GUN, 9));
        assertEquals(445.0, stash.totalWeight(), 0.001);

        // В рюкзаке 30 патронов по 0.2 кг = 6 кг. Свободно ровно 5.0 кг = 25 патронов поместится!
        pack.add(AMMO, 30);
        MoveResult r = GridTransfer.transfer(pack, 0, 0, stash, GridTransfer.AUTO, GridTransfer.AUTO);
        assertEquals(MoveResult.PARTIAL, r);
        assertEquals(450.0, stash.totalWeight(), 0.001);
        assertEquals(5, pack.totalCount(AMMO.getId()));

        // copy() сохраняет предел веса для клиентского предпросмотра
        InventoryGrid copy = stash.copy();
        assertEquals(450.0, copy.getMaxWeight(), 0.001);
        assertFalse(copy.place(AMMO, 1, 7, 35, false));
    }

    @Test
    public void loweringMaxWeightPreservesAlreadySavedItems() {
        ItemCatalog catalog = new ItemCatalog(Arrays.asList(GUN, CRATE_PART, AMMO));
        InventoryGrid stash = StashDefaults.createGrid(36, 450.0);
        stash.add(CRATE_PART, 9); // 450 кг

        byte[] encoded = GridCodec.encode(stash);
        InventoryGrid lowered = GridCodec.decode(encoded, 8, 36, 200.0, catalog);
        assertEquals(450.0, lowered.totalWeight(), 0.001);
        assertEquals(9, lowered.totalCount(CRATE_PART.getId()));
        // Добавить ещё нельзя, пока перевес не снят
        assertEquals(1, lowered.add(AMMO, 1));
    }
}
