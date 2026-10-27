package ru.despitechernobyl.core.anomaly;

/**
 * Геометрия аномалии «Пси-искажение»: вертикальная длинная стена дрожащего воздуха для пси-зон (атмосфера, урона нет). Ось 0 это стена вдоль
 * оси X, ось 1 вдоль оси Z. Длина растёт с «радиусом» маркера ({@link #LENGTH_PER_RADIUS} блоков на единицу, от 4 до 32), высота и толщина
 * постоянные. Здесь только числа без Minecraft (тесты {@code PsiWallRulesTest}).
 */
public final class PsiWallRules {

    public static final int LENGTH_PER_RADIUS = 4;
    /** Высота стены над землёй (от нижней грани маркера), блоков. */
    public static final double HEIGHT = 6.0;
    /** Толщина слоя, в котором стена искажает воздух (все три слоя вместе), блоков. */
    public static final double THICKNESS = 0.9;
    public static final int DEFAULT_RADIUS = 3;

    private PsiWallRules() {
    }

    private static int clampRadius(int radius) {
        return Math.max(1, Math.min(8, radius));
    }

    /** Длина стены в блоках для радиуса маркера {@code radius} (1..8). */
    public static double length(int radius) {
        return LENGTH_PER_RADIUS * clampRadius(radius);
    }

    /** Ось по повороту строителя (градусы, 0 = смотрит на юг, +Z): стена идёт поперёк взгляда. Смотрит на север или юг: вдоль X (0), иначе вдоль Z (1). */
    public static int axisFromYaw(double yawDegrees) {
        double s = Math.sin(Math.toRadians(yawDegrees));
        return Math.abs(s) < Math.sqrt(0.5) ? 0 : 1;
    }

    /** Другая ось (поворот стены на 90 градусов). */
    public static int rotate(int axis) {
        return axis == 0 ? 1 : 0;
    }

    /** Прямоугольник стены на земле: {minX, minZ, maxX, maxZ} вокруг центра {@code (cx, cz)}. */
    public static double[] footprint(int axis, double cx, double cz, int radius) {
        double half = length(radius) * 0.5;
        double t = THICKNESS * 0.5;
        return axis == 0 ? new double[] {cx - half, cz - t, cx + half, cz + t} : new double[] {cx - t, cz - half, cx + t, cz + half};
    }

    private static double smooth(double edge0, double edge1, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - edge0) / (edge1 - edge0)));
        return t * t * (3.0 - 2.0 * t);
    }

    /**
     * Насколько сильно искажает воздух в точке стены: 1 в середине, плавно до 0 у концов, внизу и вверху (то же считает шейдер).
     *
     * @param along  расстояние от начала стены вдоль неё, блоков (0..длина)
     * @param height высота над основанием, блоков (0..{@link #HEIGHT})
     */
    public static double fade(double along, double height, double length) {
        double ends = smooth(0.0, 2.0, Math.min(along, length - along));
        double bottom = smooth(0.0, 0.8, height);
        double top = smooth(0.0, 2.0, HEIGHT - height);
        return ends * bottom * top;
    }
}
