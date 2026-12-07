package ru.despitechernobyl.mc.client.container;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

/** Открытый сейчас контейнер на клиенте: название, размер и содержимое. Только для показа, правду присылает сервер. */
@SideOnly(Side.CLIENT)
public final class ClientContainerState {

    private static volatile InventoryGrid grid = new InventoryGrid(8, 4, ru.despitechernobyl.core.inventory.InventoryDefaults.ALLOW_ROTATION);
    private static volatile String nameKey = "";
    private static volatile BlockPos pos = BlockPos.ORIGIN;

    private ClientContainerState() {
    }

    public static InventoryGrid getGrid() {
        return grid;
    }

    /** Ключ перевода названия (container.despitechernobyl.wooden_crate). */
    public static String getNameKey() {
        return nameKey;
    }

    public static BlockPos getPos() {
        return pos;
    }

    public static void open(final BlockPos newPos, final String newNameKey, final int width, final int height, final byte[] data) {
        open(newPos, newNameKey, width, height, 0.0, data);
    }

    /** Вызывается из сетевого потока: переносим работу в главный поток клиента и открываем окно. */
    public static void open(final BlockPos newPos, final String newNameKey, final int width, final int height,
                            final double maxWeight, final byte[] data) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            try {
                grid = GridCodec.decode(data, width, height, maxWeight, ModItemCatalog.get());
            } catch (IllegalArgumentException e) {
                grid = new InventoryGrid(Math.max(1, width), Math.max(1, height),
                        ru.despitechernobyl.core.inventory.InventoryDefaults.ALLOW_ROTATION, maxWeight);
            }
            nameKey = newNameKey;
            pos = newPos;
            Minecraft.getMinecraft().displayGuiScreen(new GuiContainerGrid());
        });
    }

    /** Новое содержимое открытого контейнера (с сохранением размера и предела веса). */
    public static void update(final byte[] data) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            InventoryGrid old = grid;
            try {
                grid = GridCodec.decode(data, old.getWidth(), old.getHeight(), old.getMaxWeight(), ModItemCatalog.get());
            } catch (IllegalArgumentException e) {
                // мусор: остаётся прежнее
            }
        });
    }

    /** Сервер просит закрыть окно (игрок отошёл или контейнер исчез). */
    public static void closeScreen() {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            if (Minecraft.getMinecraft().currentScreen instanceof GuiContainerGrid) {
                Minecraft.getMinecraft().displayGuiScreen(null);
            }
        });
    }
}
