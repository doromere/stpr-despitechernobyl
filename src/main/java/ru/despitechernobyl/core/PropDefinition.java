package ru.despitechernobyl.core;

import java.util.regex.Pattern;

/**
 * Описание блока-декорации (проп) с 3D-моделью. Список пропов лежит в assets/despitechernobyl/props.json.
 * Это правила (ядро): без Minecraft.
 */
public final class PropDefinition {

    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,40}");

    private final String name;
    /** Границы блока для столкновений и выделения (x0, y0, z0, x1, y1, z1 в долях блока) или null = целый куб. */
    private final double[] bounds;

    private PropDefinition(String name, double[] bounds) {
        this.name = name;
        this.bounds = bounds;
    }

    /** Проверяет имя и границы. Возвращает null, если данные некорректны (причина в {@code error[0]}). */
    public static PropDefinition create(String name, double[] bounds, String[] error) {
        if (name == null || !NAME.matcher(name).matches()) {
            error[0] = "bad name '" + name + "' (use a-z, 0-9, _ up to 40 chars)";
            return null;
        }
        if (bounds != null && !validBounds(bounds)) {
            error[0] = "bad bounds for '" + name + "' (need 6 numbers, 0..1, min < max)";
            return null;
        }
        return new PropDefinition(name, bounds == null ? null : bounds.clone());
    }

    public static boolean validBounds(double[] b) {
        if (b == null || b.length != 6) {
            return false;
        }
        for (double v : b) {
            if (Double.isNaN(v) || v < 0.0 || v > 1.0) {
                return false;
            }
        }
        return b[0] < b[3] && b[1] < b[4] && b[2] < b[5];
    }

    public String getName() {
        return name;
    }

    /** Копия границ или null, если блок занимает целый куб. */
    public double[] getBounds() {
        return bounds == null ? null : bounds.clone();
    }
}
