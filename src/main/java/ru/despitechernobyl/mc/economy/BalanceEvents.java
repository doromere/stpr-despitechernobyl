package ru.despitechernobyl.mc.economy;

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
import ru.despitechernobyl.core.economy.MoneyBalance;

/** Подключает денежный баланс к игрокам: создание, сохранение при смерти/переходах и синхронизация. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class BalanceEvents {

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_balance");

    private BalanceEvents() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerBalance());
        }
    }

    /** Деньги на счёте (как и личные вещи) сохраняются после смерти и при переходе между измерениями. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        MoneyBalance from = PlayerBalance.of(event.getOriginal());
        MoneyBalance to = PlayerBalance.of(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setBalance(from.getBalance());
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
            BalanceSync.send((EntityPlayerMP) player);
        }
    }
}
