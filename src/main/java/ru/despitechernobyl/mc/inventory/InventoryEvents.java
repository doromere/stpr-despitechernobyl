package ru.despitechernobyl.mc.inventory;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.mc.network.ModNetwork;

/** Подключает инвентарь-сетку к игрокам: создание, перенос при респавне, отправка клиенту. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class InventoryEvents {

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_inventory");

    private InventoryEvents() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerInventoryHolder());
        }
    }

    /**
     * Новый объект игрока (смерть, возврат из Края): переносим инвентарь.
     * Сейчас сохраняется всё. Правило смерти (расходники пропадают, личные вещи остаются) добавим позже.
     */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        PlayerInventoryHolder from = PlayerInventoryHolder.holder(event.getOriginal());
        PlayerInventoryHolder to = PlayerInventoryHolder.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setInventory(InventoryCodec.decode(InventoryCodec.encode(from.getInventory()), ModItemCatalog.get()).getInventory());
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerLoggedInEvent event) {
        sync(event.player);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerRespawnEvent event) {
        sync(event.player);
    }

    @SubscribeEvent
    public static void onDimension(PlayerChangedDimensionEvent event) {
        sync(event.player);
    }

    private static void sync(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            ModNetwork.syncInventory((EntityPlayerMP) player);
        }
    }
}
