package ru.despitechernobyl.core.sky;

/**
 * Числа для своего неба (скайбокс из шести граней): как оно вращается, насколько светлое днём и ночью, как плавно переходит от одного неба к другому.
 * Всё без Minecraft, с тестами ({@code SkyLookTest}); рисует небо {@code mc/client/sky/SkySphere}.
 */
public final class SkyLook {

    /** Сколько тиков мира длится один оборот неба при скорости 1 (40 минут: облака еле заметно плывут). */
    public static final double TURN_TICKS = 48000.0;
    /** Сколько секунд длится плавный переход от одного неба к другому. */
    public static final double FADE_SECONDS = 4.0;

    private SkyLook() {
    }

    private static double clamp01(double x) {
        return Math.max(0.0, Math.min(1.0, x));
    }

    private static double smooth(double x) {
        double t = clamp01(x);
        return t * t * (3.0 - 2.0 * t);
    }

    /** Поворот неба вокруг вертикальной оси, градусы 0..360, плавно от времени мира и частичного тика. */
    public static double rotationDegrees(long worldTime, double partialTicks, double speed) {
        double turns = (worldTime + partialTicks) * speed / TURN_TICKS;
        return (turns - Math.floor(turns)) * 360.0;
    }

    /**
     * Яркость неба: {@code sun} это освещённость мира 0..1 (ночью 0, днём 1, с учётом дождя), {@code night} яркость ночью (0..1), {@code day} общая
     * яркость днём (1 как в файле, можно темнее или светлее).
     */
    public static double brightness(double sun, double night, double day) {
        double n = clamp01(night);
        return Math.max(0.0, (n + (1.0 - n) * smooth(sun)) * day);
    }

    /** Ночью небо чуть синее: множитель цвета по каналам (красный, зелёный, синий) от освещённости мира. */
    public static double[] tint(double sun) {
        double k = smooth(sun);
        return new double[] {0.62 + 0.38 * k, 0.72 + 0.28 * k, 1.0};
    }

    /** Доля нового неба при переходе: 0 в начале, 1 через {@link #FADE_SECONDS}, плавно (без рывков в начале и конце). */
    public static double fade(double secondsSinceChange) {
        return smooth(secondsSinceChange / FADE_SECONDS);
    }

    /**
     * Какую половину куба брать для данной грани при расчёте координат текстуры: возвращает {s, t} 0..1 для угла грани, где {@code cornerS}, {@code cornerT}
     * равны -1 или +1, с отступом {@code inset} от краёв (чтобы не было швов между гранями). Не зависит от грани: порядок осей грани задаёт рисовальщик.
     */
    public static double[] faceUv(int cornerS, int cornerT, double inset) {
        double s = (cornerS + 1) * 0.5;
        double t = (cornerT + 1) * 0.5;
        return new double[] {inset + s * (1.0 - 2.0 * inset), inset + t * (1.0 - 2.0 * inset)};
    }
}
