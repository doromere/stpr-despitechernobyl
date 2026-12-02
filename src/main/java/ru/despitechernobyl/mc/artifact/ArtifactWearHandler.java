package ru.despitechernobyl.mc.artifact;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.artifact.ArtifactStat;
import ru.despitechernobyl.core.artifact.ArtifactWear;
import ru.despitechernobyl.core.inventory.InventoryDefaults;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.stamina.StaminaHandler;

/**
 * Серверный обработчик износа изученных артефактов на поясе.
 * Задачи движения, веса, выносливости и здоровья проверяются раз в секунду;
 * защита от зон, вывод радиации, регенерация и удары аномалий/врагов вызывают {@link #wearHazard} и {@link #wearStat}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ArtifactWearHandler {

    private static final double MIN_MOVE_SQ = 0.04; // ~0.2 блока в секунду, чтобы отсечь микродрожание
    private static final Map<UUID, double[]> LAST_POS = new HashMap<>();

    private ArtifactWearHandler() {
    }

    /** Износ изученных артефактов, выполняющих задачу {@code stat} (в единицах процентов до множителя настроек). */
    public static void wearStat(EntityPlayerMP player, ArtifactStat stat, float baseAmount) {
        if (!canWear(player) || baseAmount <= 0.0F) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv != null && ArtifactWear.wearForStat(inv, stat, baseAmount * scale())) {
            ModNetwork.syncInventory(player);
        }
    }

    /** Износ изученных артефактов, защищающих от угрозы {@code hazard}. */
    public static void wearHazard(EntityPlayerMP player, HazardType hazard, float baseAmount) {
        if (!canWear(player) || baseAmount <= 0.0F) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv != null && ArtifactWear.wearForHazard(inv, hazard, baseAmount * scale())) {
            ModNetwork.syncInventory(player);
        }
    }

    private static boolean canWear(EntityPlayerMP player) {
        return GameplayConfig.artifacts.wearEnabled
                && GameplayConfig.artifacts.wearScale > 0.0
                && player != null
                && !player.isDead
                && !player.isSpectator();
    }

    private static float scale() {
        return (float) GameplayConfig.artifacts.wearScale;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (player.ticksExisted % 20 != 0) {
            return;
        }
        UUID id = player.getUniqueID();
        double[] prev = LAST_POS.get(id);
        boolean moved = prev != null
                && ((player.posX - prev[0]) * (player.posX - prev[0])
                        + (player.posZ - prev[1]) * (player.posZ - prev[1])) > MIN_MOVE_SQ;
        LAST_POS.put(id, new double[] {player.posX, player.posZ});

        if (!canWear(player)) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null || inv.getLoadout().activeArtifactSlots() <= 0) {
            return;
        }
        float s = scale();
        boolean sync = false;
        if (inv.totalWeight() > InventoryDefaults.BASE_CAPACITY) {
            sync |= ArtifactWear.wearForStat(inv, ArtifactStat.CAPACITY, ArtifactWear.MOBILITY_PER_SECOND * s);
        }
        if (moved) {
            sync |= ArtifactWear.wearForStat(inv, ArtifactStat.SPEED, ArtifactWear.MOBILITY_PER_SECOND * s);
        }
        if (StaminaHandler.isActive(player)) {
            sync |= ArtifactWear.wearForStat(inv, ArtifactStat.STAMINA, ArtifactWear.MOBILITY_PER_SECOND * s);
        }
        sync |= ArtifactWear.wearForStat(inv, ArtifactStat.MAX_HEALTH, ArtifactWear.MAX_HEALTH_PER_SECOND * s);
        if (sync) {
            ModNetwork.syncInventory(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_POS.remove(event.player.getUniqueID());
    }
}
