package ru.despitechernobyl.core.ui;

/**
 * Шкала с «следом потери»: когда значение падает, тёмный след остаётся на старом месте, чуть ждёт и плавно догоняет.
 * Так видно, сколько здоровья только что потеряно. Рост значения следа не оставляет.
 * Значения в долях от 0 до 1. Это правила (ядро): без Minecraft.
 */
public final class TrailBar {

    private static final double HOLD_SECONDS = 0.45; // сколько след стоит на месте
    private static final double FALL_PER_SECOND = 0.35; // как быстро потом догоняет (доля шкалы в секунду)

    private double value;
    private double trail;
    private double hold;
    private boolean started;

    /** Сообщает текущее значение и сколько времени прошло с прошлого вызова. */
    public void update(double dt, double current) {
        double v = Double.isNaN(current) ? 0.0 : Math.max(0.0, Math.min(1.0, current));
        if (!started) {
            started = true;
            value = v;
            trail = v;
            return;
        }
        if (v < value - 1.0e-9) {
            hold = HOLD_SECONDS; // свежая потеря: след ждёт
        }
        value = v;
        if (trail <= value) {
            trail = value;
            return;
        }
        if (hold > 0.0) {
            hold -= Math.max(0.0, dt);
        } else {
            trail = Math.max(value, trail - FALL_PER_SECOND * Math.max(0.0, dt));
        }
    }

    public double getValue() {
        return value;
    }

    /** Где сейчас край следа (не меньше значения). */
    public double getTrail() {
        return Math.max(trail, value);
    }

    /** Сбросить (например, после респауна): след исчезает сразу. */
    public void reset() {
        started = false;
        hold = 0.0;
    }
}
