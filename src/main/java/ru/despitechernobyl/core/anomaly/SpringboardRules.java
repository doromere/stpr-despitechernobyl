package ru.despitechernobyl.core.anomaly;

/**
 * Правила аномалии «Трамплин» (как в S.T.A.L.K.E.R.: Тень Чернобыля): когда игрок или предмет входит в круг на земле, аномалия
 * резко подбрасывает его вверх, потом несколько секунд перезаряжается. Здесь только числа и проверки, без Minecraft.
 */
public final class SpringboardRules {

    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 8;
    public static final int DEFAULT_RADIUS = 2;

    /** Зона срабатывания это цилиндр: радиус по земле, вверх на 2 блока от маркера и на пол-блока вниз (ступеньки и неровности). */
    public static final double ZONE_HEIGHT = 2.0;
    public static final double ZONE_DEPTH = 0.5;

    private SpringboardRules() {
    }

    public static int clampRadius(int radius) {
        return Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radius));
    }

    /** Следующий радиус по кругу 1..8 (правый клик по маркеру в творческом режиме). */
    public static int nextRadius(int radius) {
        return radius >= MAX_RADIUS ? MIN_RADIUS : radius + 1;
    }

    /** Попадает ли точка со смещением {@code (dx, dy, dz)} от маркера в зону срабатывания. */
    public static boolean inside(double dx, double dy, double dz, double radius) {
        return dx * dx + dz * dz <= radius * radius && dy >= -ZONE_DEPTH && dy <= ZONE_HEIGHT;
    }

    /** Перезарядка в тиках (20 тиков это секунда); не меньше 1 тика. */
    public static int cooldownTicks(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 20.0));
    }

    /**
     * Какой высоты достигнет тело, подброшенное со скоростью {@code speed} (блоков за тик): считается так же, как в Minecraft
     * (гравитация 0.08 за тик, сопротивление воздуха 0.98). Нужно, чтобы выбирать скорость по желаемой высоте.
     */
    public static double apexHeight(double speed) {
        double y = 0.0;
        double v = speed;
        for (int i = 0; i < 400 && v > 0.0; i++) {
            y += v;
            v = (v - 0.08) * 0.98;
        }
        return y;
    }
}
