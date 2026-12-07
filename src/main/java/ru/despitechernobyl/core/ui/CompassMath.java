package ru.despitechernobyl.core.ui;

import java.util.Locale;

/**
 * Чистая математика верхнего компаса HUD v3 (без Minecraft):
 * переводит yaw Minecraft (0 = юг, 90 = запад, 180 = север, 270 = восток) в азимут 0..360°
 * (0 = С, 90 = В, 180 = Ю, 270 = З), считает кратчайшее угловое смещение, подписи сторон света и плавное затухание у краёв.
 */
public final class CompassMath {

    private static final String[] CARDINALS_RU = {"С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ"};
    private static final String[] CARDINALS_EN = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private CompassMath() {
    }

    /** Переводит rotationYaw игрока Minecraft в азимут 0..360° (0 = Север, по часовой). */
    public static double yawToAzimuth(float minecraftYaw) {
        double a = (minecraftYaw + 180.0) % 360.0;
        return a < 0.0 ? a + 360.0 : a;
    }

    /** Кратчайшая разница углов {@code target - center} в диапазоне [-180, +180). */
    public static double angleDelta(double targetDeg, double centerDeg) {
        double d = ((targetDeg - centerDeg) % 360.0 + 540.0) % 360.0 - 180.0;
        return d;
    }

    /** Подпись для кратных 45° сторон света или null для промежуточных углов. */
    public static String cardinalLabel(int degNormalized, boolean russian) {
        int d = ((degNormalized % 360) + 360) % 360;
        if (d % 45 != 0) {
            return null;
        }
        int idx = (d / 45) % 8;
        return (russian ? CARDINALS_RU : CARDINALS_EN)[idx];
    }

    /** Является ли угол основной стороной света (С, В, Ю, З). */
    public static boolean isMainCardinal(int degNormalized) {
        int d = ((degNormalized % 360) + 360) % 360;
        return d % 90 == 0;
    }

    /** Форматирует текущий азимут в виде «015°». */
    public static String formatAzimuth(double azimuthDeg) {
        int rounded = (int) Math.round(azimuthDeg) % 360;
        if (rounded < 0) {
            rounded += 360;
        }
        return String.format(Locale.ROOT, "%03d\u00B0", rounded);
    }

    /**
     * Прозрачность деления компаса в зависимости от нормализованного расстояния от центра {@code absNorm} (0 в центре, 1 у края):
     * плавно затухает в крайних 22% полосы.
     */
    public static double edgeFade(double absNorm) {
        double a = Math.abs(absNorm);
        if (a >= 1.0) {
            return 0.0;
        }
        if (a <= 0.72) {
            return 1.0;
        }
        double t = (1.0 - a) / 0.28;
        return t * t * (3.0 - 2.0 * t);
    }
}
