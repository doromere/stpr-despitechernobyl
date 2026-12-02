package ru.despitechernobyl.mc.radiation;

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

/** Подключает радиацию к игрокам: создание, перенос при респавне и раз в секунду набор дозы в зонах. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class RadiationEvents {

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_radiation");
    private static final int PERIOD_TICKS = 20; // раз в секунду

    private RadiationEvents() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerRadiation());
        }
    }

    /** Новый объект игрока: при возврате из Края доза сохраняется, после смерти обнуляется. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            return;
        }
        RadiationState from = PlayerRadiation.of(event.getOriginal());
        PlayerRadiation to = PlayerRadiation.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setState(new RadiationState(PlayerRadiation.SETTINGS, from.getDose()));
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
        RadiationState state = PlayerRadiation.of(player);
        if (state == null) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double rating = inv == null ? 0.0 : inv.protectionRating(HazardType.RADIATION);
        double perSecond = RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ,
                PlayerRadiation.SETTINGS, rating);
        if (inv != null && RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ,
                PlayerRadiation.SETTINGS, 0.0) > 0.0) {
            ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearHazard(player, HazardType.RADIATION,
                    ru.despitechernobyl.core.artifact.ArtifactWear.HAZARD_ZONE_PER_SECOND * (PERIOD_TICKS / 20.0F));
        }
        double emission = inv == null ? 0.0 : inv.getLoadout().artifactRadiation(); // сами артефакты в контейнере «фонят»; защита на это не действует
        state.tick(PERIOD_TICKS / 20.0, perSecond + emission);
        double removal = inv == null ? 0.0 : inv.getLoadout().artifactRadiationRemoval(); // артефакты в контейнере выводят радиацию
        if (removal > 0.0) {
            boolean hadDose = state.getDose() > 0.0;
            state.cure(removal * PERIOD_TICKS / 20.0);
            if (hadDose) {
                ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearStat(player,
                        ru.despitechernobyl.core.artifact.ArtifactStat.RADIATION_REMOVAL,
                        ru.despitechernobyl.core.artifact.ArtifactWear.RAD_REMOVAL_PER_SECOND * (PERIOD_TICKS / 20.0F));
            }
        }
        RadiationSync.sendIfChanged(player);
    }

    @SubscribeEvent
    public static void onLogin(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            RadiationSync.send((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            RadiationSync.send((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onDimension(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            RadiationSync.send((EntityPlayerMP) event.player);
        }
    }
}
