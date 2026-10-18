package ru.despitechernobyl.core.ui;

/**
 * Шкала с плавным показом и «следом потери». Настоящее значение приходит скачками (здоровье растёт по 5% раз в полсекунды),
 * а показанное {@link #getValue()} плавно идёт к нему, поэтому шкала не дёргается. Когда значение падает, тёмный след остаётся
 * на старом месте, чуть ждёт и плавно догоняет, так видно, сколько только что потеряно. Рост следа не оставляет.
 * Значения в долях от 0 до 1. Это правила (ядро): без Minecraft.
 */
public final class TrailBar {

    private static final double RISE_SECONDS = 0.35; // за это время показ проходит около 63% пути вверх
    private static final double FALL_SECONDS = 0.12; // вниз быстрее: потеря должна быть видна сразу
    private static final double HOLD_SECONDS = 0.45; // сколько след стоит на месте
    private static final double TRAIL_PER_SECOND = 0.30; // как быстро потом догоняет (доля шкалы в секунду)

    private double target;
    private double value;
    private double trail;
    private double hold;
    private boolean started;

    /** Сообщает настоящее значение и сколько времени прошло с прошлого вызова. */
    public void update(double dt, double current) {
        double v = Double.isNaN(current) ? 0.0 : Math.max(0.0, Math.min(1.0, current));
        double step = Double.isNaN(dt) ? 0.0 : Math.max(0.0, dt);
        if (!started) {
            started = true;
            target = v;
            value = v;
            trail = v;
            return;
        }
        if (v < target - 1.0e-9) {
            hold = HOLD_SECONDS; // свежая потеря: след ждёт
        }
        target = v;
        double seconds = target > value ? RISE_SECONDS : FALL_SECONDS;
        value += (target - value) * (1.0 - Math.exp(-step / seconds));
        if (Math.abs(target - value) < 1.0e-4) {
            value = target;
        }
        if (trail <= value) {
            trail = value;
            return;
        }
        if (hold > 0.0) {
            hold -= step;
        } else {
            trail = Math.max(value, trail - TRAIL_PER_SECOND * step);
        }
    }

    /** Показанное значение: плавно догоняет настоящее. */
    public double getValue() {
        return value;
    }

    /** Где сейчас край следа (не меньше показанного значения). */
    public double getTrail() {
        return Math.max(trail, value);
    }

    /** Сбросить (например, после респауна): всё встаёт на новое значение сразу. */
    public void reset() {
        started = false;
        hold = 0.0;
    }
}
