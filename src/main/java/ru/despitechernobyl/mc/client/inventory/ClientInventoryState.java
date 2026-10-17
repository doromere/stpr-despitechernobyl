package ru.despitechernobyl.mc.client.inventory;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

/** Копия инвентаря на клиенте: только для показа. Менять её нельзя, правду присылает сервер. */
@SideOnly(Side.CLIENT)
public final class ClientInventoryState {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static volatile PlayerInventory current = new PlayerInventory();

    private ClientInventoryState() {
    }

    public static PlayerInventory get() {
        return current;
    }

    /** Вызывается из сетевого потока: переносим работу в главный поток клиента. */
    public static void receive(final byte[] data) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            try {
                current = InventoryCodec.decode(data, ModItemCatalog.get()).getInventory();
            } catch (IllegalArgumentException e) {
                LOG.warn("Bad inventory packet from server ignored", e);
            }
        });
    }
}
