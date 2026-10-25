package ru.despitechernobyl.mc.anomaly;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;

/**
 * Список маркеров аномалий, загруженных сейчас в каждом мире (и на сервере, и на клиенте): нужен клиенту, чтобы рисовать искажение
 * воздуха, без обхода всех блоков мира. Маркеры сами сообщают о загрузке и выгрузке.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class AnomalyRegistry {

    private static final Map<World, Set<TileEntityAnomaly>> ANOMALIES = new HashMap<>();

    private AnomalyRegistry() {
    }

    static synchronized void register(TileEntityAnomaly anomaly) {
        World world = anomaly.getWorld();
        if (world != null) {
            ANOMALIES.computeIfAbsent(world, w -> new LinkedHashSet<>()).add(anomaly);
        }
    }

    static synchronized void unregister(TileEntityAnomaly anomaly) {
        World world = anomaly.getWorld();
        Set<TileEntityAnomaly> set = world == null ? null : ANOMALIES.get(world);
        if (set != null) {
            set.remove(anomaly);
        }
    }

    /** Копия списка загруженных маркеров мира. */
    public static synchronized List<TileEntityAnomaly> anomaliesIn(World world) {
        Set<TileEntityAnomaly> set = ANOMALIES.get(world);
        return set == null ? new ArrayList<TileEntityAnomaly>() : new ArrayList<>(set);
    }

    @SubscribeEvent
    public static synchronized void onWorldUnload(WorldEvent.Unload event) {
        ANOMALIES.remove(event.getWorld());
    }
}
