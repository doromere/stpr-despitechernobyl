package ru.despitechernobyl.core.weapon;

/**
 * Дыхание оружия: запись дыхания не замыкается в петлю (конец не равен началу), поэтому проигрываем её туда и обратно.
 * Это правила (ядро): без Minecraft.
 */
public final class BreathCycle {

    private BreathCycle() {
    }

    /** Кадр записи из {@code frames} кадров (0..frames-1) в момент {@code seconds}: вперёд, потом назад, и так по кругу. */
    public static double frame(double seconds, int frames, double fps) {
        if (frames < 2 || fps <= 0 || Double.isNaN(seconds) || seconds < 0) {
            return 0.0;
        }
        double span = frames - 1;
        double position = (seconds * fps) % (2.0 * span);
        return position <= span ? position : 2.0 * span - position;
    }
}
