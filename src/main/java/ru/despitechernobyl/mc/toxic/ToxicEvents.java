package ru.despitechernobyl.mc.toxic;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.radiation.RadiationZones;

/** Подключает отравление химией к игрокам: создание, перенос при респавне и раз в секунду набор дозы в токсичных зонах. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ToxicEvents {

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_toxic");
    private static final int PERIOD_TICKS = 20;

    private ToxicEvents() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerToxic());
        }
    }

    /** Новый объект игрока: при возврате из Края доза сохраняется, после смерти обнуляется. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            return;
        }
        RadiationState from = PlayerToxic.of(event.getOriginal());
        PlayerToxic to = PlayerToxic.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setState(new RadiationState(PlayerToxic.SETTINGS, from.getDose()));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (player.ticksExisted % PERIOD_TICKS != 0 || player.isSpectator()) {
            return;
        }
        RadiationState state = PlayerToxic.of(player);
        if (state == null) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double rating = inv == null ? 0.0 : inv.protectionRating(HazardType.CHEMICAL);
        double perSecond = RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ, PlayerToxic.SETTINGS, rating,
                HazardType.CHEMICAL);
        if (inv != null && RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ,
                PlayerToxic.SETTINGS, 0.0, HazardType.CHEMICAL) > 0.0) {
            ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearHazard(player, HazardType.CHEMICAL,
                    ru.despitechernobyl.core.artifact.ArtifactWear.HAZARD_ZONE_PER_SECOND * (PERIOD_TICKS / 20.0F));
        }
        state.tick(PERIOD_TICKS / 20.0, perSecond);
        ToxicSync.sendIfChanged(player);
    }

    @SubscribeEvent
    public static void onLogin(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            ToxicSync.send((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            ToxicSync.send((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onDimension(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            ToxicSync.send((EntityPlayerMP) event.player);
        }
    }
}
