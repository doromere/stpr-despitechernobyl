package ru.despitechernobyl.core.ui;

import java.util.Locale;

/**
 * Чистая математика радара / миникарты HUD v3 (без Minecraft):
 * проецирует мировые смещения (dx, dz) на вращающийся круг радара (вверх = куда смотрит игрок)
 * и переводит игровое время суток Minecraft в формат «HH:MM».
 */
public final class MinimapMath {

    public static final class RadarPoint {
        /** Координаты в единичном круге радара (-1..+1): +x вправо, +y вниз (экранные оси). */
        public final double x;
        public final double y;
        public final boolean clamped;

        public RadarPoint(double x, double y, boolean clamped) {
            this.x = x;
            this.y = y;
            this.clamped = clamped;
        }
    }

    private MinimapMath() {
    }

    /**
     * Проецирует мировую точку относительно игрока (dx = targetX - playerX, dz = targetZ - playerZ)
     * в единичный круг радара, повёрнутый по взгляду игрока ({@code azimuthDeg}: 0 = Север (-Z), 90 = Восток (+X)).
     * На экране радара: вверх (-y) — вперёд по взгляду, вправо (+x) — направо от игрока.
     */
    public static RadarPoint project(double dx, double dz, double azimuthDeg, double rangeBlocks) {
        double r = Math.max(1.0, rangeBlocks);
        double rad = Math.toRadians(azimuthDeg);
        // Вектор взгляда в мире: forward = (sin(a), -cos(a)), right = (cos(a), sin(a))
        double fwdX = Math.sin(rad);
        double fwdZ = -Math.cos(rad);
        double rightX = Math.cos(rad);
        double rightZ = Math.sin(rad);

        double localRight = (dx * rightX + dz * rightZ) / r;
        double localFwd = (dx * fwdX + dz * fwdZ) / r;

        double rx = localRight;
        double ry = -localFwd; // вверх на экране это -y
        double dist = Math.sqrt(rx * rx + ry * ry);
        if (dist > 1.0) {
            return new RadarPoint(rx / dist, ry / dist, true);
        }
        return new RadarPoint(rx, ry, false);
    }

    /** Переводит игровое время суток Minecraft (0 = 06:00, 6000 = 12:00, 18000 = 00:00) в строку «HH:MM». */
    public static String formatWorldTime(long worldTimeTicks) {
        long dayTicks = ((worldTimeTicks % 24000L) + 24000L) % 24000L;
        long totalMinutes = ((dayTicks + 6000L) % 24000L) * 1440L / 24000L;
        int hours = (int) (totalMinutes / 60L) % 24;
        int minutes = (int) (totalMinutes % 60L);
        return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
    }
}
