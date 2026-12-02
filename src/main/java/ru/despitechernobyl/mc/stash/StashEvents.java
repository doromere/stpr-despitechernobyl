package ru.despitechernobyl.mc.stash;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

/** Подключает официальный личный схрон к игроку и переносит его содержимое при смерти и смене измерений. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class StashEvents {

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_stash");

    private StashEvents() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerStashHolder());
        }
    }

    /** Содержимое официального схрона всегда переживает смерть и переход между мирами. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        PlayerStashHolder from = PlayerStashHolder.holder(event.getOriginal());
        PlayerStashHolder to = PlayerStashHolder.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            InventoryGrid src = from.ensureConfigured();
            to.setGrid(GridCodec.decode(GridCodec.encode(src), src.getWidth(), src.getHeight(),
                    src.getMaxWeight(), ModItemCatalog.get()));
        }
    }
}
