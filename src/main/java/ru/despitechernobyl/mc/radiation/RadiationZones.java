package ru.despitechernobyl.mc.radiation;

import net.minecraft.world.World;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationSettings;

/** Расчёты по всем загруженным маркерам зон мира. */
public final class RadiationZones {

    private RadiationZones() {
    }

    /**
     * Сколько дозы в секунду получает игрок в этой точке с учётом рейтинга защиты от радиации.
     * Если зоны перекрываются, берётся самая сильная (не сумма).
     */
    public static double dosePerSecondAt(World world, double x, double y, double z, RadiationSettings settings, double protectionRating) {
        return dosePerSecondAt(world, x, y, z, settings, protectionRating, HazardType.RADIATION);
    }

    /** То же для зон заданного вида (радиация или химия). */
    public static double dosePerSecondAt(World world, double x, double y, double z, RadiationSettings settings, double protectionRating,
                                         HazardType hazard) {
        double best = 0.0;
        for (TileEntityRadiationZone marker : RadiationZoneRegistry.zonesIn(world)) {
            if (marker.getHazard() != hazard) {
                continue;
            }
            double falloff = marker.getZone().falloffAt(x, y, z);
            if (falloff > 0.0) {
                best = Math.max(best, settings.dosePerSecond(marker.getZone().getLevel(), falloff, protectionRating));
            }
        }
        return best;
    }

    /** Самая сильная зона в точке: уровень (1..5) и спад к краю (0..1). */
    public static final class Environment {
        public final int level;
        public final double falloff;

        Environment(int level, double falloff) {
            this.level = level;
            this.falloff = falloff;
        }
    }

    /** Зона с наибольшей силой излучения в точке или null, если вы вне зон. Работает и на клиенте, и на сервере. */
    public static Environment environmentAt(World world, double x, double y, double z, RadiationSettings settings) {
        return environmentAt(world, x, y, z, settings, HazardType.RADIATION);
    }

    /** То же для зон заданного вида. */
    public static Environment environmentAt(World world, double x, double y, double z, RadiationSettings settings, HazardType hazard) {
        Environment best = null;
        double bestRate = 0.0;
        for (TileEntityRadiationZone marker : RadiationZoneRegistry.zonesIn(world)) {
            if (marker.getHazard() != hazard) {
                continue;
            }
            double falloff = marker.getZone().falloffAt(x, y, z);
            if (falloff > 0.0) {
                double rate = settings.rawRate(marker.getZone().getLevel(), falloff);
                if (best == null || rate > bestRate) {
                    best = new Environment(marker.getZone().getLevel(), falloff);
                    bestRate = rate;
                }
            }
        }
        return best;
    }

    /** Наибольший уровень опасности зон в этой точке (0, если вы вне зон). */
    public static int strongestLevelAt(World world, double x, double y, double z) {
        int best = 0;
        for (TileEntityRadiationZone marker : RadiationZoneRegistry.zonesIn(world)) {
            if (marker.getHazard() == HazardType.RADIATION && marker.getZone().falloffAt(x, y, z) > 0.0) {
                best = Math.max(best, marker.getZone().getLevel());
            }
        }
        return best;
    }
}
