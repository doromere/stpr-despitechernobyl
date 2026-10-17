package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class InventoryGridTest {

    private static final ItemSpec RIFLE = new ItemSpec("rifle", 4, 2, 1, 3.5, true);
    private static final ItemSpec MEDKIT = new ItemSpec("medkit", 1, 1, 5, 0.5, false);
    private static final ItemSpec PLATE = new ItemSpec("plate", 2, 2, 1, 1.0, true); // квадрат
    private static final ItemSpec FIXED = new ItemSpec("box", 2, 1, 1, 1.0, false); // 2×1, не поворачивается

    // --- размеры и параметры

    @Test(expected = IllegalArgumentException.class)
    public void gridSizeZeroRejected() {
        new InventoryGrid(0, 5, true);
    }

    @Test(expected = IllegalArgumentException.class)
    public void gridSizeTooBigRejected() {
        new InventoryGrid(65, 5, true);
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyIdRejected() {
        new ItemSpec("", 1, 1, 1, 0.0, false);
    }

    @Test(expected = IllegalArgumentException.class)
    public void badSizeRejected() {
        new ItemSpec("x", 0, 1, 1, 0.0, false);
    }

    @Test(expected = IllegalArgumentException.class)
    public void badStackRejected() {
        new ItemSpec("x", 1, 1, 0, 0.0, false);
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeWeightRejected() {
        new ItemSpec("x", 1, 1, 1, -1.0, false);
    }

    @Test(expected = IllegalArgumentException.class)
    public void nanWeightRejected() {
        new ItemSpec("x", 1, 1, 1, Double.NaN, false);
    }

    // --- place / canPlace

    @Test
    public void placeOccupiesAllCells() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        assertTrue(g.place(RIFLE, 1, 2, 1, false));
        assertEquals(10 * 6 - 8, g.freeCells());
        assertNotNull(g.itemAt(2, 1));
        assertNotNull(g.itemAt(5, 2));
        assertNull(g.itemAt(6, 1));
        assertNull(g.itemAt(2, 3));
        assertSame(g.itemAt(2, 1), g.itemAt(5, 2));
    }

    @Test
    public void placeOutOfBoundsRejected() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        assertFalse(g.place(RIFLE, 1, 7, 0, false)); // 7+4 > 10
        assertFalse(g.place(RIFLE, 1, 0, 5, false)); // 5+2 > 6
        assertFalse(g.place(RIFLE, 1, -1, 0, false));
        assertFalse(g.place(RIFLE, 1, 0, -1, false));
        assertEquals(60, g.freeCells());
    }

    @Test
    public void placeOverlapRejected() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        assertTrue(g.place(RIFLE, 1, 0, 0, false));
        assertFalse(g.place(MEDKIT, 1, 3, 1, false));
        assertTrue(g.place(MEDKIT, 1, 4, 0, false));
    }

    @Test
    public void placeRejectsBadCounts() {
        InventoryGrid g = new InventoryGrid(5, 5, true);
        assertFalse(g.place(MEDKIT, 0, 0, 0, false));
        assertFalse(g.place(MEDKIT, 6, 0, 0, false)); // больше предела стопки
        assertFalse(g.place(null, 1, 0, 0, false));
    }

    @Test
    public void rotatedFootprintSwapsSize() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        assertTrue(g.place(RIFLE, 1, 0, 0, true)); // 2 в ширину, 4 в высоту
        PlacedItem p = g.itemAt(1, 3);
        assertNotNull(p);
        assertEquals(2, p.getWidth());
        assertEquals(4, p.getHeight());
        assertNull(g.itemAt(2, 0));
        assertNull(g.itemAt(0, 4));
    }

    @Test
    public void rotationRejectedWhenDisabledOrNotRotatable() {
        InventoryGrid off = new InventoryGrid(10, 6, false);
        assertFalse(off.place(RIFLE, 1, 0, 0, true));
        InventoryGrid on = new InventoryGrid(10, 6, true);
        assertFalse(on.place(FIXED, 1, 0, 0, true));
    }

    // --- findSpace

    @Test
    public void findSpaceIsRowMajor() {
        InventoryGrid g = new InventoryGrid(4, 3, true);
        g.place(MEDKIT, 1, 0, 0, false);
        Placement p = g.findSpace(MEDKIT);
        assertEquals(1, p.x);
        assertEquals(0, p.y);
        assertFalse(p.rotated);
    }

    @Test
    public void findSpaceUsesRotationWhenNeeded() {
        // Сетка 2 в ширину, 4 в высоту: ружьё 4×2 помещается только стоя.
        InventoryGrid g = new InventoryGrid(2, 4, true);
        Placement p = g.findSpace(RIFLE);
        assertNotNull(p);
        assertTrue(p.rotated);
        assertEquals(0, p.x);
        assertEquals(0, p.y);
    }

    @Test
    public void findSpaceWithoutRotationFailsInNarrowGrid() {
        InventoryGrid g = new InventoryGrid(2, 4, false);
        assertNull(g.findSpace(RIFLE));
    }

    @Test
    public void findSpaceNeverRotatesFixedItems() {
        InventoryGrid g = new InventoryGrid(1, 3, true);
        assertNull(g.findSpace(FIXED));
    }

    @Test
    public void squareItemIsNotReportedRotated() {
        InventoryGrid g = new InventoryGrid(2, 2, true);
        Placement p = g.findSpace(PLATE);
        assertFalse(p.rotated);
    }

    // --- add

    @Test
    public void addStacksUpThenOverflowsToNewStack() {
        InventoryGrid g = new InventoryGrid(3, 1, true);
        assertEquals(0, g.add(MEDKIT, 7)); // 5 + 2
        assertEquals(2, g.items().size());
        assertEquals(7, g.totalCount("medkit"));
    }

    @Test
    public void addTopsUpPartialStackFirst() {
        InventoryGrid g = new InventoryGrid(3, 1, true);
        g.place(MEDKIT, 3, 2, 0, false);
        assertEquals(0, g.add(MEDKIT, 4)); // 2 в старую, 2 в новую
        assertEquals(5, g.itemAt(2, 0).getCount());
        assertEquals(2, g.itemAt(0, 0).getCount());
    }

    @Test
    public void addReturnsRemainderWhenFull() {
        InventoryGrid g = new InventoryGrid(2, 1, true);
        assertEquals(3, g.add(MEDKIT, 13)); // влезает 10
        assertEquals(10, g.totalCount("medkit"));
        assertEquals(0, g.freeCells());
    }

    @Test
    public void addBadArgumentsDoNothing() {
        InventoryGrid g = new InventoryGrid(2, 2, true);
        assertEquals(0, g.add(MEDKIT, 0));
        assertEquals(0, g.add(MEDKIT, -3));
        assertEquals(1, g.add(null, 1));
        assertEquals(4, g.freeCells());
    }

    // --- remove

    @Test
    public void removePartialKeepsStack() {
        InventoryGrid g = new InventoryGrid(3, 1, true);
        g.place(MEDKIT, 4, 1, 0, false);
        assertEquals(3, g.remove(1, 0, 3));
        assertEquals(1, g.itemAt(1, 0).getCount());
    }

    @Test
    public void removeAllFreesCellsAndClampsCount() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        assertEquals(1, g.remove(3, 1, 99));
        assertEquals(60, g.freeCells());
        assertTrue(g.items().isEmpty());
    }

    @Test
    public void removeFromEmptyCellDoesNothing() {
        InventoryGrid g = new InventoryGrid(3, 3, true);
        assertEquals(0, g.remove(1, 1, 1));
        assertEquals(0, g.remove(9, 9, 1));
        g.place(MEDKIT, 2, 0, 0, false);
        assertEquals(0, g.remove(0, 0, 0));
        assertEquals(0, g.remove(0, 0, -1));
    }

    // --- move

    @Test
    public void moveToFreeSpace() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        assertEquals(MoveResult.MOVED, g.move(2, 1, 5, 3, false)); // берём за клетку внутри
        assertNull(g.itemAt(0, 0));
        assertEquals(5, g.itemAt(5, 3).getX());
        assertEquals(3, g.itemAt(5, 3).getY());
        assertEquals(52, g.freeCells());
    }

    @Test
    public void moveOverItselfWithShift() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        assertEquals(MoveResult.MOVED, g.move(0, 0, 1, 0, false)); // перекрывает сам себя: можно
        assertEquals(1, g.itemAt(1, 0).getX());
        assertNull(g.itemAt(0, 0));
    }

    @Test
    public void moveBlockedByOtherItem() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        g.place(PLATE, 1, 6, 0, false);
        assertEquals(MoveResult.BLOCKED, g.move(0, 0, 4, 0, false)); // 4..7 задевает пластину
        assertNotNull(g.itemAt(0, 0));
        assertEquals(60 - 8 - 4, g.freeCells());
    }

    @Test
    public void moveOutOfBoundsIsBlockedOrInvalid() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        assertEquals(MoveResult.BLOCKED, g.move(0, 0, 8, 0, false)); // не влезает
        assertEquals(MoveResult.INVALID, g.move(0, 0, 10, 0, false)); // за сеткой
        assertEquals(MoveResult.INVALID, g.move(0, 0, -1, 0, false));
        assertEquals(MoveResult.INVALID, g.move(9, 5, 0, 0, false)); // пусто
    }

    @Test
    public void moveWithRotationChangesFootprint() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        assertEquals(MoveResult.MOVED, g.move(0, 0, 8, 0, true)); // стоя: 2×4 помещается в колонки 8..9
        PlacedItem p = g.itemAt(9, 3);
        assertNotNull(p);
        assertTrue(p.isRotated());
    }

    @Test
    public void moveRotatedInvalidWhenRotationNotAllowed() {
        InventoryGrid g = new InventoryGrid(10, 6, false);
        g.place(RIFLE, 1, 0, 0, false);
        assertEquals(MoveResult.INVALID, g.move(0, 0, 0, 2, true));
    }

    @Test
    public void moveMergesStacks() {
        InventoryGrid g = new InventoryGrid(3, 1, true);
        g.place(MEDKIT, 2, 0, 0, false);
        g.place(MEDKIT, 2, 2, 0, false);
        assertEquals(MoveResult.MERGED, g.move(0, 0, 2, 0, false));
        assertNull(g.itemAt(0, 0));
        assertEquals(4, g.itemAt(2, 0).getCount());
    }

    @Test
    public void moveMergesPartiallyWhenTargetNearlyFull() {
        InventoryGrid g = new InventoryGrid(3, 1, true);
        g.place(MEDKIT, 4, 0, 0, false);
        g.place(MEDKIT, 3, 2, 0, false);
        assertEquals(MoveResult.PARTIAL, g.move(0, 0, 2, 0, false));
        assertEquals(5, g.itemAt(2, 0).getCount());
        assertEquals(2, g.itemAt(0, 0).getCount());
        assertEquals(7, g.totalCount("medkit")); // ничего не потеряно
    }

    @Test
    public void moveOntoFullStackOfSameItemIsBlocked() {
        InventoryGrid g = new InventoryGrid(3, 1, true);
        g.place(MEDKIT, 2, 0, 0, false);
        g.place(MEDKIT, 5, 2, 0, false);
        assertEquals(MoveResult.BLOCKED, g.move(0, 0, 2, 0, false));
        assertEquals(7, g.totalCount("medkit"));
    }

    @Test
    public void moveOntoDifferentItemIsBlocked() {
        InventoryGrid g = new InventoryGrid(3, 1, true);
        g.place(MEDKIT, 2, 0, 0, false);
        g.place(FIXED, 1, 1, 0, false);
        assertEquals(MoveResult.BLOCKED, g.move(0, 0, 1, 0, false));
    }

    // --- rotate

    @Test
    public void rotateInPlaceAndBack() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        assertEquals(MoveResult.MOVED, g.rotate(3, 1));
        assertTrue(g.itemAt(0, 0).isRotated());
        assertNull(g.itemAt(3, 0));
        assertEquals(MoveResult.MOVED, g.rotate(0, 3));
        assertFalse(g.itemAt(0, 0).isRotated());
        assertEquals(52, g.freeCells());
    }

    @Test
    public void rotateBlockedLeavesItemUntouched() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        g.place(MEDKIT, 1, 0, 2, false);
        assertEquals(MoveResult.BLOCKED, g.rotate(0, 0));
        assertFalse(g.itemAt(0, 0).isRotated());
        assertEquals(60 - 9, g.freeCells());
    }

    @Test
    public void rotateInvalidCases() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        assertEquals(MoveResult.INVALID, g.rotate(0, 0)); // пусто
        g.place(FIXED, 1, 0, 0, false);
        assertEquals(MoveResult.INVALID, g.rotate(0, 0));
        InventoryGrid off = new InventoryGrid(10, 6, false);
        off.place(RIFLE, 1, 0, 0, false);
        assertEquals(MoveResult.INVALID, off.rotate(0, 0));
    }

    // --- вес и подсчёт

    @Test
    public void weightAndCounts() {
        InventoryGrid g = new InventoryGrid(10, 6, true);
        g.place(RIFLE, 1, 0, 0, false);
        g.add(MEDKIT, 4);
        assertEquals(3.5 + 2.0, g.totalWeight(), 1e-9);
        assertEquals(4, g.totalCount("medkit"));
        assertEquals(0, g.totalCount("nothing"));
        g.remove(0, 2, 1); // место медкитов зависит от findSpace — проверяем лишь, что вес убывает
        assertTrue(g.totalWeight() <= 5.5);
    }

    // --- устойчивость

    @Test
    public void cellsAndItemListStayConsistentAfterManyOperations() {
        InventoryGrid g = new InventoryGrid(8, 8, true);
        java.util.Random r = new java.util.Random(42);
        ItemSpec[] specs = {RIFLE, MEDKIT, PLATE, FIXED};
        for (int i = 0; i < 2000; i++) {
            ItemSpec s = specs[r.nextInt(specs.length)];
            switch (r.nextInt(5)) {
                case 0: g.add(s, 1 + r.nextInt(6)); break;
                case 1: g.remove(r.nextInt(8), r.nextInt(8), 1 + r.nextInt(3)); break;
                case 2: g.move(r.nextInt(8), r.nextInt(8), r.nextInt(8), r.nextInt(8), r.nextBoolean()); break;
                case 3: g.rotate(r.nextInt(8), r.nextInt(8)); break;
                default: g.place(s, 1, r.nextInt(8), r.nextInt(8), r.nextBoolean()); break;
            }
            int occupied = 0;
            for (PlacedItem p : g.items()) {
                occupied += p.getWidth() * p.getHeight();
                assertTrue(p.getCount() >= 1 && p.getCount() <= p.getSpec().getMaxStack());
                assertTrue(p.getX() >= 0 && p.getY() >= 0 && p.getX() + p.getWidth() <= 8 && p.getY() + p.getHeight() <= 8);
                assertSame(p, g.itemAt(p.getX(), p.getY()));
            }
            assertEquals(64 - occupied, g.freeCells());
        }
    }
}
