package ru.despitechernobyl.core.anomaly;

import ru.despitechernobyl.core.radiation.HazardLevels;

/**
 * Правила аномалии «Жгучий пух» (S.T.A.L.K.E.R.): занавес из пуха свисает с потолка (в оригинале с кранов, балок, перекрытий, как мох или лианы),
 * и тот, кто в него вошёл, получает небольшой ожог. Это самая лёгкая аномалия: она не «срабатывает», не поджигает и не реагирует на болты, а просто
 * жжёт, пока касаешься. Обычная броня не спасает, урон режет только защита от жара ({@code HazardType.THERMAL}, закон {@link HazardLevels}).
 * <p>
 * Маркер ставится на потолок (в воздух прямо под перекрытием): пух свисает от верхней грани блока маркера вниз до пола, но не длиннее
 * заданного (длину по полу считает сервер и клиент по блокам, здесь только числа). Зона это цилиндр радиуса {@code radius} вокруг оси маркера.
 * Здесь только числа без Minecraft (тесты {@code FuzzRulesTest}); вид считает {@link FuzzLook}.
 */
public final class FuzzRules {

    /** Как часто жжёт, тиков между ударами. */
    public static final int PULSE_TICKS = 5;
    public static final int MIN_LENGTH = 1;
    /** Верхняя граница длины, какую настройка может задать. */
    public static final int MAX_LENGTH = 12;
    /** Радиус зоны у нового маркера: пух это столб, а не лужа, поэтому узкий (по правому клику 1..8). */
    public static final int DEFAULT_RADIUS = 1;

    private FuzzRules() {
    }

    /** Высота верхней грани пуха (потолок над маркером): верхняя грань блока маркера. */
    public static double top(int markerY) {
        return markerY + 1.0;
    }

    /** Высота нижнего конца пуха. */
    public static double bottom(int markerY, int length) {
        return top(markerY) - length;
    }

    /**
     * Длина пуха в блоках: сколько свободных блоков от маркера вниз до пола ({@code freeBlocks}), но не больше {@code max} (настройка) и не
     * меньше {@link #MIN_LENGTH}.
     */
    public static int columnLength(int freeBlocks, int max) {
        return Math.max(MIN_LENGTH, Math.min(Math.min(max, MAX_LENGTH), freeBlocks));
    }

    /**
     * Касается ли существо пуха: коробка существа (центр смещён от оси на {@code dx, dz}, половина ширины {@code halfWidth}, высоты от
     * {@code entityMinY} до {@code entityMaxY}) пересекает цилиндр пуха (радиус {@code radius}, от {@code bottom} до {@code top}).
     */
    public static boolean touches(double dx, double dz, double halfWidth, double entityMinY, double entityMaxY, double radius, double bottom, double top) {
        double dist = Math.sqrt(dx * dx + dz * dz) - halfWidth;
        return dist <= radius && entityMaxY > bottom && entityMinY < top;
    }

    /** Урон одного удара: {@code в секунду × доля секунды между ударами × доля, что проходит через защиту от жара}. */
    public static double pulseDamage(double perSecond, double rating, int level) {
        if (!(perSecond > 0.0)) {
            return 0.0;
        }
        return perSecond * PULSE_TICKS / 20.0 * HazardLevels.passFraction(rating, level);
    }
}
