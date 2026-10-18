package ru.despitechernobyl.mc.radiation;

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
 * Список маркеров зон, загруженных сейчас в каждом мире (и на сервере, и на клиенте).
 * Маркеры сами сообщают о себе при загрузке и выгрузке, поэтому проход по всем блокам мира не нужен.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class RadiationZoneRegistry {

    private static final Map<World, Set<TileEntityRadiationZone>> ZONES = new HashMap<>();

    private RadiationZoneRegistry() {
    }

    static synchronized void register(TileEntityRadiationZone zone) {
        World world = zone.getWorld();
        if (world != null) {
            ZONES.computeIfAbsent(world, w -> new LinkedHashSet<>()).add(zone);
        }
    }

    static synchronized void unregister(TileEntityRadiationZone zone) {
        World world = zone.getWorld();
        Set<TileEntityRadiationZone> set = world == null ? null : ZONES.get(world);
        if (set != null) {
            set.remove(zone);
        }
    }

    /** Копия списка загруженных маркеров мира. */
    public static synchronized List<TileEntityRadiationZone> zonesIn(World world) {
        Set<TileEntityRadiationZone> set = ZONES.get(world);
        return set == null ? new ArrayList<TileEntityRadiationZone>() : new ArrayList<>(set);
    }

    /** Мир выгружен: забываем его маркеры (иначе мир не освободится из памяти). */
    @SubscribeEvent
    public static synchronized void onWorldUnload(WorldEvent.Unload event) {
        ZONES.remove(event.getWorld());
    }
}
