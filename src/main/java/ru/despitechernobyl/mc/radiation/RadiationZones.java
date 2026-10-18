package ru.despitechernobyl.mc.radiation;

import net.minecraft.world.World;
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
        double best = 0.0;
        for (TileEntityRadiationZone marker : RadiationZoneRegistry.zonesIn(world)) {
            double falloff = marker.getZone().falloffAt(x, y, z);
            if (falloff > 0.0) {
                best = Math.max(best, settings.dosePerSecond(marker.getZone().getLevel(), falloff, protectionRating));
            }
        }
        return best;
    }

    /** Наибольший уровень опасности зон в этой точке (0, если вы вне зон). */
    public static int strongestLevelAt(World world, double x, double y, double z) {
        int best = 0;
        for (TileEntityRadiationZone marker : RadiationZoneRegistry.zonesIn(world)) {
            if (marker.getZone().falloffAt(x, y, z) > 0.0) {
                best = Math.max(best, marker.getZone().getLevel());
            }
        }
        return best;
    }
}
