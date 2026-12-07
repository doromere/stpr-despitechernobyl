package ru.despitechernobyl.core.inventory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Запись инвентаря в байты и обратно. Одни и те же байты идут и в сохранение игрока, и в пакет синхронизации.
 * Хранятся только id предметов и положение; свойства (размер, вес) берутся из {@link ItemCatalog} при чтении,
 * поэтому изменение размеров в конфиге не ломает старые сохранения.
 */
public final class InventoryCodec {

    private static final int VERSION = 5; // 2: износ; 3: улучшения; 4: изучение и эффективность артефактов; 5: быстрые слоты F1..F5
    private static final int MAX_STACKS = 4096;

    private InventoryCodec() {
    }

    /** Результат чтения: инвентарь и предметы, которым не нашлось места (например, после уменьшения сетки). */
    public static final class Decoded {
        private final PlayerInventory inventory;
        private final Map<String, Integer> lost;

        Decoded(PlayerInventory inventory, Map<String, Integer> lost) {
            this.inventory = inventory;
            this.lost = lost;
        }

        public PlayerInventory getInventory() {
            return inventory;
        }

        /** id -> сколько штук не поместилось. Пусто, если всё на месте. */
        public Map<String, Integer> getLost() {
            return lost;
        }
    }

    public static byte[] encode(PlayerInventory inv) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(VERSION);
            out.writeByte(inv.getGrid().getWidth());
            out.writeByte(inv.getGrid().getHeight());
            java.util.List<PlacedItem> items = inv.getGrid().items();
            out.writeShort(items.size());
            for (PlacedItem item : items) {
                out.writeUTF(item.getSpec().getId());
                out.writeShort(item.getCount());
                out.writeByte(item.getX());
                out.writeByte(item.getY());
                out.writeBoolean(item.isRotated());
                StateCodec.write(out, item.getState());
            }
            int equipped = 0;
            for (SlotKind kind : SlotKind.values()) {
                for (int i = 0; i < inv.getLoadout().slotCount(kind); i++) {
                    if (inv.getLoadout().get(kind, i) != null) {
                        equipped++;
                    }
                }
            }
            out.writeShort(equipped);
            for (SlotKind kind : SlotKind.values()) {
                for (int i = 0; i < inv.getLoadout().slotCount(kind); i++) {
                    ItemSpec spec = inv.getLoadout().get(kind, i);
                    if (spec != null) {
                        out.writeUTF(kind.name());
                        out.writeByte(i);
                        out.writeUTF(spec.getId());
                        StateCodec.write(out, inv.getLoadout().getState(kind, i));
                    }
                }
            }
            for (int i = 0; i < PlayerInventory.QUICK_SLOT_COUNT; i++) {
                String qid = inv.getQuickSlot(i);
                out.writeUTF(qid == null ? "" : qid);
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e); // запись в память не может упасть
        }
    }

    /** Читает инвентарь. Мусорные или чужие данные: IllegalArgumentException (вызывающий решает, что делать). */
    public static Decoded decode(byte[] data, ItemCatalog catalog) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int version = in.readUnsignedByte();
            if (version < 1 || version > VERSION) {
                throw new IllegalArgumentException("unknown inventory version: " + version);
            }
            in.readUnsignedByte(); // размер сохранённой сетки: сейчас берём текущий из настроек
            in.readUnsignedByte();
            PlayerInventory inv = new PlayerInventory();
            Map<String, Integer> lost = new LinkedHashMap<>();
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
                ItemSpec spec = catalog.get(id);
                if (count < 1) {
                    continue;
                }
                // Точное прежнее место, если стопка помещается; иначе обычное авторазмещение.
                int remaining;
                if (count <= spec.getMaxStack() && inv.getGrid().place(spec, count, x, y, rotated, state)) {
                    remaining = 0;
                } else {
                    remaining = inv.getGrid().add(spec, count, state);
                }
                if (remaining > 0) {
                    lost.merge(id, remaining, Integer::sum);
                }
            }
            int equipped = in.readUnsignedShort();
            if (equipped > 64) {
                throw new IllegalArgumentException("too many equipped items: " + equipped);
            }
            for (int i = 0; i < equipped; i++) {
                SlotKind kind = SlotKind.valueOf(in.readUTF());
                int index = in.readUnsignedByte();
                String id = in.readUTF();
                ItemState state = StateCodec.read(in, version);
                ItemSpec spec = catalog.get(id);
                if (!inv.getLoadout().equip(spec, kind, index, state)) {
                    // Каталог изменился (предмет больше не подходит слоту): возвращаем в сетку, а если нет места, считаем потерянным.
                    if (inv.getGrid().add(spec, 1, state) > 0) {
                        lost.merge(id, 1, Integer::sum);
                    }
                }
            }
            if (version >= 5) {
                for (int i = 0; i < PlayerInventory.QUICK_SLOT_COUNT; i++) {
                    String qid = in.readUTF();
                    if (!qid.isEmpty()) {
                        inv.setQuickSlot(i, qid);
                    }
                }
            }
            return new Decoded(inv, lost);
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalArgumentException) {
                throw (IllegalArgumentException) e;
            }
            throw new IllegalArgumentException("bad inventory data: " + e, e);
        }
    }
}
