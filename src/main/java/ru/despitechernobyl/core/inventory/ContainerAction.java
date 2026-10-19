package ru.despitechernobyl.core.inventory;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Запрос клиента на изменение в открытом контейнере. Как и {@link InventoryAction}, это только просьба: сервер проверяет
 * её сам ({@link #applyTo}), поэтому подделать предметы или координаты нельзя.
 */
public final class ContainerAction {

    public enum Type {
        /** Переложить внутри контейнера. */
        MOVE,
        /** Из контейнера в рюкзак (в точное место или автоматически). */
        TO_PLAYER,
        /** Из рюкзака в контейнер (в точное место или автоматически). */
        TO_CONTAINER,
        /** Забрать из контейнера всё, что поместится в рюкзак. */
        TAKE_ALL,
        /** Отсортировать содержимое контейнера. */
        SORT_CONTAINER,
        /** Отсортировать рюкзак игрока. */
        SORT_PLAYER
    }

    private final Type type;
    private final int fromX;
    private final int fromY;
    private final int toX;
    private final int toY;
    private final boolean rotated; // повернуть на новом месте
    private final int count; // сколько штук (0: вся стопка)

    private ContainerAction(Type type, int fromX, int fromY, int toX, int toY, boolean rotated, int count) {
        this.type = type;
        this.fromX = fromX;
        this.fromY = fromY;
        this.toX = toX;
        this.toY = toY;
        this.rotated = rotated;
        this.count = Math.max(0, count);
    }

    public static ContainerAction move(int fromX, int fromY, int toX, int toY) {
        return new ContainerAction(Type.MOVE, fromX, fromY, toX, toY, false, 0);
    }

    /** Переложить внутри контейнера с поворотом и количеством (0: вся стопка). */
    public static ContainerAction move(int fromX, int fromY, int toX, int toY, boolean rotated, int count) {
        return new ContainerAction(Type.MOVE, fromX, fromY, toX, toY, rotated, count);
    }

    public static ContainerAction toPlayer(int fromX, int fromY, int toX, int toY, boolean rotated, int count) {
        return new ContainerAction(Type.TO_PLAYER, fromX, fromY, toX, toY, rotated, count);
    }

    public static ContainerAction toContainer(int fromX, int fromY, int toX, int toY, boolean rotated, int count) {
        return new ContainerAction(Type.TO_CONTAINER, fromX, fromY, toX, toY, rotated, count);
    }

    public static ContainerAction sortContainer() {
        return new ContainerAction(Type.SORT_CONTAINER, 0, 0, 0, 0, false, 0);
    }

    public static ContainerAction sortPlayer() {
        return new ContainerAction(Type.SORT_PLAYER, 0, 0, 0, 0, false, 0);
    }

    public int getCount() {
        return count;
    }

    public boolean isRotated() {
        return rotated;
    }

    /** Из клетки контейнера в клетку рюкзака; {@link GridTransfer#AUTO} вместо назначения: в первое подходящее место. Вся стопка, без поворота. */
    public static ContainerAction toPlayer(int fromX, int fromY, int toX, int toY) {
        return new ContainerAction(Type.TO_PLAYER, fromX, fromY, toX, toY, false, 0);
    }

    public static ContainerAction toContainer(int fromX, int fromY, int toX, int toY) {
        return new ContainerAction(Type.TO_CONTAINER, fromX, fromY, toX, toY, false, 0);
    }

    public static ContainerAction takeAll() {
        return new ContainerAction(Type.TAKE_ALL, 0, 0, 0, 0, false, 0);
    }

    public Type getType() {
        return type;
    }

    /**
     * Выполняет запрос над рюкзаком игрока и сеткой контейнера. true, если что-то изменилось; иначе всё осталось как было.
     */
    public boolean applyTo(InventoryGrid player, InventoryGrid container) {
        MoveResult r;
        switch (type) {
            case MOVE:
                r = container.moveCount(fromX, fromY, toX, toY, rotated, count);
                return changed(r);
            case TO_PLAYER:
                return changed(transferVia(container, player));
            case TO_CONTAINER:
                return changed(transferVia(player, container));
            case SORT_CONTAINER:
                return GridSorter.sort(container);
            case SORT_PLAYER:
                return GridSorter.sort(player);
            case TAKE_ALL:
                return GridTransfer.transferAll(container, player) > 0;
            default:
                return false;
        }
    }

    private MoveResult transferVia(InventoryGrid from, InventoryGrid to) {
        return GridTransfer.transfer(from, fromX, fromY, to, toX, toY, rotated, count);
    }

    private static boolean changed(MoveResult r) {
        return r == MoveResult.MOVED || r == MoveResult.MERGED || r == MoveResult.PARTIAL;
    }

    public void write(DataOutput out) throws IOException {
        out.writeByte(type.ordinal());
        out.writeShort(fromX);
        out.writeShort(fromY);
        out.writeShort(toX);
        out.writeShort(toY);
        out.writeBoolean(rotated);
        out.writeShort(count);
    }

    /** Читает запрос; при мусорных данных бросает IOException (сервер просто отбрасывает такой пакет). */
    public static ContainerAction read(DataInput in) throws IOException {
        int t = in.readByte();
        Type[] types = Type.values();
        if (t < 0 || t >= types.length) {
            throw new IOException("bad container action type: " + t);
        }
        return new ContainerAction(types[t], in.readShort(), in.readShort(), in.readShort(), in.readShort(), in.readBoolean(), in.readShort());
    }
}
