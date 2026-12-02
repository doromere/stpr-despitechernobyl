package ru.despitechernobyl.mc.thermal;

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

/** Подключает термическое заражение к игрокам: создание, перенос при респавне и раз в секунду набор дозы в горячих зонах. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ThermalEvents {

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_thermal");
    private static final int PERIOD_TICKS = 20;

    private ThermalEvents() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerThermal());
        }
    }

    /** Новый объект игрока: при возврате из Края доза сохраняется, после смерти обнуляется. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            return;
        }
        RadiationState from = PlayerThermal.of(event.getOriginal());
        PlayerThermal to = PlayerThermal.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setState(new RadiationState(PlayerThermal.SETTINGS, from.getDose()));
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
        RadiationState state = PlayerThermal.of(player);
        if (state == null) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double rating = inv == null ? 0.0 : inv.protectionRating(HazardType.THERMAL);
        double perSecond = RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ, PlayerThermal.SETTINGS, rating,
                HazardType.THERMAL);
        if (inv != null && RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ,
                PlayerThermal.SETTINGS, 0.0, HazardType.THERMAL) > 0.0) {
            ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearHazard(player, HazardType.THERMAL,
                    ru.despitechernobyl.core.artifact.ArtifactWear.HAZARD_ZONE_PER_SECOND * (PERIOD_TICKS / 20.0F));
        }
        state.tick(PERIOD_TICKS / 20.0, perSecond);
        ThermalSync.sendIfChanged(player);
    }

    @SubscribeEvent
    public static void onLogin(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            ThermalSync.send((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            ThermalSync.send((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onDimension(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            ThermalSync.send((EntityPlayerMP) event.player);
        }
    }
}
