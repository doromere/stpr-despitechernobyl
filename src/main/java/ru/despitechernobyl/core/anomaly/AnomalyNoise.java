package ru.despitechernobyl.core.anomaly;

/** Общие «случайные» числа для внешнего вида аномалий: одинаковые входы дают одинаковый результат (нужно для кадров анимации и тестов). Без Minecraft. */
public final class AnomalyNoise {

    private AnomalyNoise() {
    }

    /** Псевдослучайное число 0..1 из трёх чисел (хэш с перемешиванием битов). */
    public static double rand(long seed, long a, long b) {
        long h = seed * 0x9E3779B97F4A7C15L + a * 0xC2B2AE3D27D4EB4FL + b * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * (1.0 / (1L << 53));
    }
}
