package ru.despitechernobyl.core.inventory;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Запрос клиента на изменение инвентаря. Клиент присылает только такие запросы, а сервер проверяет и выполняет их сам
 * ({@link PlayerInventory#apply}), поэтому подделать предметы или координаты нельзя.
 */
public final class InventoryAction {

    public enum Type { MOVE, EQUIP, UNEQUIP, DROP, ROTATE, SORT, SET_QUICK_SLOT, CLEAR_QUICK_SLOT }

    private final Type type;
    private final int a;
    private final int b;
    private final int c;
    private final int d;
    private final SlotKind kind;
    private final boolean rotated; // MOVE: повернуть на новом месте
    private final int count; // MOVE, DROP: сколько штук (0: вся стопка)

    private InventoryAction(Type type, int a, int b, int c, int d, SlotKind kind) {
        this(type, a, b, c, d, kind, false, 0);
    }

    private InventoryAction(Type type, int a, int b, int c, int d, SlotKind kind, boolean rotated, int count) {
        this.type = type;
        this.a = a;
        this.b = b;
        this.c = c;
        this.d = d;
        this.kind = kind;
        this.rotated = rotated;
        this.count = Math.max(0, count);
    }

    /** Перенести стопку из клетки (fromX, fromY) в (toX, toY). */
    public static InventoryAction move(int fromX, int fromY, int toX, int toY) {
        return new InventoryAction(Type.MOVE, fromX, fromY, toX, toY, null);
    }

    /** Перенести {@code count} штук (0: всю стопку) в (toX, toY), на новом месте повёрнутой или нет. */
    public static InventoryAction move(int fromX, int fromY, int toX, int toY, boolean rotated, int count) {
        return new InventoryAction(Type.MOVE, fromX, fromY, toX, toY, null, rotated, count);
    }

    /** Повернуть стопку в клетке (x, y) на месте. */
    public static InventoryAction rotate(int cellX, int cellY) {
        return new InventoryAction(Type.ROTATE, cellX, cellY, 0, 0, null);
    }

    /** Отсортировать рюкзак: собрать стопки и уложить плотно. */
    public static InventoryAction sort() {
        return new InventoryAction(Type.SORT, 0, 0, 0, 0, null);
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
        return new InventoryAction(Type.DROP, cellX, cellY, 0, 0, null, false, 0);
    }

    /** Выбросить из клетки (x, y) только {@code count} штук (меньше 1: всю стопку). */
    public static InventoryAction drop(int cellX, int cellY, int count) {
        return new InventoryAction(Type.DROP, cellX, cellY, 0, 0, null, false, count);
    }

    /** Назначить предмет из клетки сетки (x, y) в быстрый слот F1..F5 ({@code slot} от 0 до 4). */
    public static InventoryAction setQuickSlot(int cellX, int cellY, int slot) {
        return new InventoryAction(Type.SET_QUICK_SLOT, cellX, cellY, slot, 0, null);
    }

    /** Очистить быстрый слот F1..F5 ({@code slot} от 0 до 4). */
    public static InventoryAction clearQuickSlot(int slot) {
        return new InventoryAction(Type.CLEAR_QUICK_SLOT, 0, 0, slot, 0, null);
    }

    /** Для DROP: сколько штук выбросить (0 значит всю стопку). */
    public int getDropCount() {
        return count;
    }

    /** Для MOVE: сколько штук переносить (0: всю стопку). */
    public int getCount() {
        return count;
    }

    /** Для MOVE: повернуть ли на новом месте. */
    public boolean isRotated() {
        return rotated;
    }

    /** Для DROP: клетка стопки. */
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
        out.writeBoolean(rotated);
        out.writeShort(count);
    }

    /** Читает запрос; при мусорных данных бросает IOException (сервер просто отбрасывает такой пакет). */
    public static InventoryAction read(DataInput in) throws IOException {
        int t = in.readByte();
        int a = in.readShort();
        int b = in.readShort();
        int c = in.readShort();
        int d = in.readShort();
        int k = in.readByte();
        boolean rotated = in.readBoolean();
        int count = in.readShort();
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
        return new InventoryAction(type, a, b, c, d, kind, rotated, count);
    }
}
