package ru.despitechernobyl.core.anomaly;

/**
 * Правила аномалии «Пространственный пузырь»: стеклянный шар, который телепортирует вошедшего на заданное место (выход). Здесь только числа и
 * математика без Minecraft (тесты {@code SpaceBubbleRulesTest}). Шар парит над землёй над маркером; тот, кто вошёл внутрь шара, начинает «заряжаться»
 * (короткая задержка со вспышкой, можно выйти и отменить), по окончании задержки переносится на выход. После переноса у него короткая неуязвимость
 * к пузырям ({@link #IMMUNITY_TICKS}), чтобы выход рядом с другим пузырём не гонял его по кругу.
 */
public final class SpaceBubbleRules {

    public static final int DEFAULT_RADIUS = 2;
    /** Сколько тиков после переноса существо не замечают никакие пузыри (4 секунды). */
    public static final int IMMUNITY_TICKS = 80;
    /** Как часто сервер проверяет шар, тиков. */
    public static final int CHECK_TICKS = 2;

    private SpaceBubbleRules() {
    }

    private static double clampRadius(double radius) {
        return Math.max(1.0, Math.min(8.0, radius));
    }

    /** Радиус видимого шара для «радиуса» маркера 1..8: от 0.8 до 2.2 блока. */
    public static double ballRadius(double radius) {
        return 0.6 + 0.2 * clampRadius(radius);
    }

    /** Высота центра шара над нижней гранью маркера: шар парит чуть выше земли. */
    public static double centerHeight(double radius) {
        return ballRadius(radius) + 0.25;
    }

    /**
     * Внутри ли шара точка со смещением {@code (dx, dy, dz)} от нижней грани маркера: шар плюс небольшой запас 0.3 блока, чтобы касание краем
     * тела тоже считалось (тело игрока не точка).
     */
    public static boolean inside(double dx, double dy, double dz, double radius) {
        double r = ballRadius(radius) + 0.3;
        double cy = dy - centerHeight(radius);
        return dx * dx + cy * cy + dz * dz <= r * r;
    }

    /** Сколько тиков длится задержка перед переносом (не меньше 2 тиков). */
    public static int delayTicks(double seconds) {
        return Math.max(2, (int) Math.round(seconds * 20.0));
    }

    /** Доля заряда 0..1 после {@code ticksInside} тиков внутри шара при задержке {@code delayTicks}. */
    public static double progress(int ticksInside, int delayTicks) {
        if (delayTicks <= 0) {
            return 1.0;
        }
        return Math.max(0.0, Math.min(1.0, ticksInside / (double) delayTicks));
    }
}
