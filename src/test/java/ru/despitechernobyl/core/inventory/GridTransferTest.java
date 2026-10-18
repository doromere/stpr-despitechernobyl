package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.junit.Test;

public class GridTransferTest {

    private static final ItemSpec MEDKIT = new ItemSpec("medkit", 1, 1, 4, 0.5, false);
    private static final ItemSpec CRATE = new ItemSpec("crate", 2, 2, 1, 5.0, false);

    private static InventoryGrid grid(int w, int h) {
        return new InventoryGrid(w, h, false);
    }

    @Test
    public void autoTransferMovesWholeStack() {
        InventoryGrid a = grid(4, 4);
        InventoryGrid b = grid(4, 4);
        a.place(MEDKIT, 3, 1, 1, false);
        assertEquals(MoveResult.MOVED, GridTransfer.transfer(a, 1, 1, b, GridTransfer.AUTO, GridTransfer.AUTO));
        assertNull(a.itemAt(1, 1));
        assertEquals(3, b.totalCount("medkit"));
    }

    @Test
    public void exactPlacementOnFreeCell() {
        InventoryGrid a = grid(4, 4);
        InventoryGrid b = grid(4, 4);
        a.place(CRATE, 1, 0, 0, false);
        assertEquals(MoveResult.MOVED, GridTransfer.transfer(a, 1, 1, b, 2, 2)); // клик по любой клетке предмета
        assertNotNull(b.itemAt(3, 3));
        assertEquals(2, b.itemAt(2, 2).getX());
        assertNull(a.itemAt(0, 0));
    }

    @Test
    public void blockedWhenNoRoomAndNothingChanges() {
        InventoryGrid a = grid(4, 4);
        InventoryGrid b = grid(2, 2);
        a.place(CRATE, 1, 0, 0, false);
        b.place(MEDKIT, 1, 1, 1, false);
        assertEquals(MoveResult.BLOCKED, GridTransfer.transfer(a, 0, 0, b, 0, 0)); // 2x2 не влезает: клетка занята
        assertEquals(MoveResult.BLOCKED, GridTransfer.transfer(a, 0, 0, b, GridTransfer.AUTO, GridTransfer.AUTO));
        assertNotNull(a.itemAt(0, 0));
        assertEquals(1, b.totalCount("medkit"));
    }

    @Test
    public void mergesIntoSameItemAndKeepsRemainder() {
        InventoryGrid a = grid(4, 4);
        InventoryGrid b = grid(4, 4);
        a.place(MEDKIT, 3, 0, 0, false);
        b.place(MEDKIT, 3, 2, 2, false);
        assertEquals(MoveResult.PARTIAL, GridTransfer.transfer(a, 0, 0, b, 2, 2)); // в стопке места на 1
        assertEquals(4, b.itemAt(2, 2).getCount());
        assertEquals(2, a.itemAt(0, 0).getCount());
        assertEquals(6, a.totalCount("medkit") + b.totalCount("medkit")); // всего было 3 + 3: ничего не потерялось
    }

    @Test
    public void differentItemOnTargetBlocks() {
        InventoryGrid a = grid(4, 4);
        InventoryGrid b = grid(4, 4);
        a.place(MEDKIT, 1, 0, 0, false);
        b.place(CRATE, 1, 0, 0, false);
        assertEquals(MoveResult.BLOCKED, GridTransfer.transfer(a, 0, 0, b, 1, 1));
    }

    @Test
    public void invalidInputs() {
        InventoryGrid a = grid(4, 4);
        InventoryGrid b = grid(4, 4);
        a.place(MEDKIT, 1, 0, 0, false);
        assertEquals(MoveResult.INVALID, GridTransfer.transfer(a, 3, 3, b, 0, 0)); // пусто
        assertEquals(MoveResult.INVALID, GridTransfer.transfer(a, 0, 0, b, 9, 0)); // за границей
        assertEquals(MoveResult.INVALID, GridTransfer.transfer(a, 0, 0, a, 1, 1)); // сама в себя
        assertEquals(MoveResult.INVALID, GridTransfer.transfer(a, -1, 0, b, 0, 0));
    }

    @Test
    public void transferAllTakesWhatFitsAndLeavesTheRest() {
        InventoryGrid chest = grid(9, 3);
        InventoryGrid pack = grid(2, 2);
        chest.place(CRATE, 1, 0, 0, false);
        chest.place(MEDKIT, 2, 3, 0, false);
        chest.place(CRATE, 1, 5, 0, false);
        int touched = GridTransfer.transferAll(chest, pack);
        assertEquals(1, touched); // первый ящик 2x2 занял весь рюкзак, остальное не влезло
        assertEquals(1, pack.totalCount("crate"));
        assertEquals(2, chest.totalCount("medkit"));
        assertEquals(1, chest.totalCount("crate"));
    }

    @Test
    public void containerActionAppliesAndRoundTrips() throws IOException {
        InventoryGrid pack = grid(9, 12);
        InventoryGrid chest = grid(9, 3);
        chest.place(MEDKIT, 2, 0, 0, false);
        assertTrue(ContainerAction.toPlayer(0, 0, GridTransfer.AUTO, GridTransfer.AUTO).applyTo(pack, chest));
        assertEquals(2, pack.totalCount("medkit"));
        assertFalse(ContainerAction.toPlayer(0, 0, GridTransfer.AUTO, GridTransfer.AUTO).applyTo(pack, chest)); // уже пусто
        assertTrue(ContainerAction.toContainer(0, 0, 4, 1).applyTo(pack, chest));
        assertEquals(4, chest.itemAt(4, 1).getX());
        assertTrue(ContainerAction.move(4, 1, 5, 2).applyTo(pack, chest));
        assertTrue(ContainerAction.takeAll().applyTo(pack, chest));
        assertEquals(2, pack.totalCount("medkit"));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ContainerAction.toPlayer(3, 4, -1, -1).write(new DataOutputStream(bytes));
        ContainerAction back = ContainerAction.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertEquals(ContainerAction.Type.TO_PLAYER, back.getType());
        try {
            ContainerAction.read(new DataInputStream(new ByteArrayInputStream(new byte[] {99, 0, 0, 0, 0, 0, 0, 0, 0})));
            throw new AssertionError("ожидали IOException");
        } catch (IOException expected) {
            // мусорный тип отбрасывается
        }
    }

    @Test
    public void gridCodecRoundTripsAndRepairsOnSmallerGrid() {
        InventoryGrid chest = grid(9, 3);
        chest.place(CRATE, 1, 7, 1, false);
        chest.place(MEDKIT, 3, 0, 0, false);
        ItemCatalog catalog = new ItemCatalog(Arrays.asList(MEDKIT, CRATE));
        InventoryGrid back = GridCodec.decode(GridCodec.encode(chest), 9, 3, catalog);
        assertEquals(3, back.itemAt(0, 0).getCount());
        assertEquals(7, back.itemAt(7, 1).getX());
        // сетка стала меньше: ящик 2x2 перекладывается в свободное место
        InventoryGrid small = GridCodec.decode(GridCodec.encode(chest), 3, 3, catalog);
        assertEquals(1, small.totalCount("crate"));
        assertEquals(3, small.totalCount("medkit"));
        try {
            GridCodec.decode(new byte[] {9}, 9, 3, catalog);
            throw new AssertionError("ожидали IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // чужая версия данных
        }
    }
}
