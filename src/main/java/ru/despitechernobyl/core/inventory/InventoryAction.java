package ru.despitechernobyl.core.inventory;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Запрос клиента на изменение инвентаря. Клиент присылает только такие запросы, а сервер проверяет и выполняет их сам
 * ({@link PlayerInventory#apply}), поэтому подделать предметы или координаты нельзя.
 */
public final class InventoryAction {

    public enum Type { MOVE, EQUIP, UNEQUIP, DROP, USE }

    private final Type type;
    private final int a;
    private final int b;
    private final int c;
    private final int d;
    private final SlotKind kind;

    private InventoryAction(Type type, int a, int b, int c, int d, SlotKind kind) {
        this.type = type;
        this.a = a;
        this.b = b;
        this.c = c;
        this.d = d;
        this.kind = kind;
    }

    /** Перенести стопку из клетки (fromX, fromY) в (toX, toY). */
    public static InventoryAction move(int fromX, int fromY, int toX, int toY) {
        return new InventoryAction(Type.MOVE, fromX, fromY, toX, toY, null);
    }

    /** Надеть предмет из клетки сетки в слот. */
    public static InventoryAction equip(int cellX, int cellY, SlotKind kind, int slot) {
        return new InventoryAction(Type.EQUIP, cellX, cellY, slot, 0, kind);
    }

    /** Снять предмет из слота в сетку. */
    public static InventoryAction unequip(SlotKind kind, int slot) {
        return new InventoryAction(Type.UNEQUIP, 0, 0, slot, 0, kind);
    }

    /** Выбросить стопку из клетки (x, y) в мир. Само выбрасывание выполняет слой Minecraft: {@link PlayerInventory#takeStack}. */
    public static InventoryAction drop(int cellX, int cellY) {
        return new InventoryAction(Type.DROP, cellX, cellY, 0, 0, null);
    }

    /** Применить предмет из клетки (x, y), например антирад. Саму работу (таймер, эффект) выполняет слой Minecraft. */
    public static InventoryAction use(int cellX, int cellY) {
        return new InventoryAction(Type.USE, cellX, cellY, 0, 0, null);
    }

    /** Для DROP и USE: клетка стопки. */
    public int getCellX() {
        return a;
    }

    public int getCellY() {
        return b;
    }

    public Type getType() {
        return type;
    }

    int fromX() {
        return a;
    }

    int fromY() {
        return b;
    }

    int toX() {
        return c;
    }

    int toY() {
        return d;
    }

    int slot() {
        return c;
    }

    SlotKind kind() {
        return kind;
    }

    public void write(DataOutput out) throws IOException {
        out.writeByte(type.ordinal());
        out.writeShort(a);
        out.writeShort(b);
        out.writeShort(c);
        out.writeShort(d);
        out.writeByte(kind == null ? -1 : kind.ordinal());
    }

    /** Читает запрос; при мусорных данных бросает IOException (сервер просто отбрасывает такой пакет). */
    public static InventoryAction read(DataInput in) throws IOException {
        int t = in.readByte();
        int a = in.readShort();
        int b = in.readShort();
        int c = in.readShort();
        int d = in.readShort();
        int k = in.readByte();
        Type[] types = Type.values();
        if (t < 0 || t >= types.length) {
            throw new IOException("bad action type: " + t);
        }
        SlotKind[] kinds = SlotKind.values();
        if (k < -1 || k >= kinds.length) {
            throw new IOException("bad slot kind: " + k);
        }
        Type type = types[t];
        SlotKind kind = k < 0 ? null : kinds[k];
        if ((type == Type.EQUIP || type == Type.UNEQUIP) && kind == null) {
            throw new IOException("slot kind required");
        }
        return new InventoryAction(type, a, b, c, d, kind);
    }
}
