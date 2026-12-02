package ru.despitechernobyl.core.inventory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Запись одной сетки (содержимое контейнера) в байты и обратно: в сохранение блока и в пакет для экрана.
 * Хранятся id предметов, количество и положение; размеры и вес берутся из {@link ItemCatalog} при чтении.
 */
public final class GridCodec {

    private static final int VERSION = 4; // 2: износ; 3: улучшения; 4: изучение и эффективность артефактов
    private static final int MAX_STACKS = 4096;

    private GridCodec() {
    }

    public static byte[] encode(InventoryGrid grid) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(VERSION);
            java.util.List<PlacedItem> items = grid.items();
            out.writeShort(items.size());
            for (PlacedItem item : items) {
                out.writeUTF(item.getSpec().getId());
                out.writeShort(item.getCount());
                out.writeByte(item.getX());
                out.writeByte(item.getY());
                out.writeBoolean(item.isRotated());
                StateCodec.write(out, item.getState());
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e); // запись в память не может упасть
        }
    }

    /** Читает сетку заданного размера без ограничения веса (обычный контейнер или рюкзак). */
    public static InventoryGrid decode(byte[] data, int width, int height, ItemCatalog catalog) {
        return decode(data, width, height, 0.0, catalog);
    }

    /**
     * Читает сетку заданного размера и задаёт предел веса (для личного схрона).
     * Вещи из сохранения не удаляются, даже если предел веса в настройках уменьшили.
     */
    public static InventoryGrid decode(byte[] data, int width, int height, double maxWeight, ItemCatalog catalog) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int version = in.readUnsignedByte();
            if (version < 1 || version > VERSION) {
                throw new IllegalArgumentException("unknown grid version: " + version);
            }
            InventoryGrid grid = new InventoryGrid(width, height, InventoryDefaults.ALLOW_ROTATION, maxWeight);
            int stacks = in.readUnsignedShort();
            if (stacks > MAX_STACKS) {
                throw new IllegalArgumentException("too many stacks: " + stacks);
            }
            for (int i = 0; i < stacks; i++) {
                String id = in.readUTF();
                int count = in.readUnsignedShort();
                int x = in.readUnsignedByte();
                int y = in.readUnsignedByte();
                boolean rotated = in.readBoolean();
                ItemState state = StateCodec.read(in, version);
                if (count < 1) {
                    continue;
                }
                ItemSpec spec = catalog.get(id);
                if (!(count <= spec.getMaxStack() && grid.placeLoaded(spec, count, x, y, rotated, state))) {
                    grid.addLoaded(spec, count, state);
                }
            }
            return grid;
        } catch (IOException e) {
            throw new IllegalArgumentException("bad grid data", e);
        }
    }
}
