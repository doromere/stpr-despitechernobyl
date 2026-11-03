package ru.despitechernobyl.mc.artifact;

import net.minecraft.entity.item.EntityItem;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.artifact.ArtifactLifetime;
import ru.despitechernobyl.mc.config.GameplayConfig;

/**
 * Время артефактов на сервере: раз в 5 секунд двигает партию ({@link ArtifactSpawner#tick}); артефакт, у которого вышел срок, пока лежал
 * в выгруженной части мира, при загрузке исчезает (в мир не попадает).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ArtifactEvents {

    private static final int PERIOD_TICKS = 100;

    private ArtifactEvents() {
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side.isClient() || event.world.provider.getDimension() != 0) {
            return;
        }
        if (event.world.getTotalWorldTime() % PERIOD_TICKS == 0) {
            ArtifactSpawner.tick(event.world);
        }
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinWorldEvent event) {
        if (event.getWorld().isRemote || !(event.getEntity() instanceof EntityItem)) {
            return;
        }
        long expire = event.getEntity().getEntityData().getLong(ArtifactSpawner.EXPIRE_TAG);
        if (expire > 0L && GameplayConfig.artifacts.clearUnclaimed && ArtifactLifetime.expired(expire, event.getWorld().getTotalWorldTime())) {
            event.setCanceled(true);
        }
    }
}
