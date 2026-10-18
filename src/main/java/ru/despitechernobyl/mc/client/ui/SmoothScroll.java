package ru.despitechernobyl.mc.client.ui;

/**
 * Плавная прокрутка списка строк: колесо мыши двигает цель на целое число строк, а показываемое смещение плавно догоняет её.
 * Без Minecraft: только арифметика, поэтому проверяется обычным тестом.
 */
public final class SmoothScroll {

    /** Чем больше число, тем быстрее смещение догоняет цель (около 14: прокрутка на строку занимает пятую долю секунды). */
    public static final double SPEED = 14.0;

    private int target;
    private double current;
    private long lastNanos;

    /** Сдвигает цель на {@code rows} строк (отрицательное число: вверх), но не за пределы 0..max. */
    public void by(int rows, int max) {
        target = clamp(target + rows, max);
    }

    /** Мгновенно ставит положение (например, при открытии окна). */
    public void jumpTo(int row, int max) {
        target = clamp(row, max);
        current = target;
    }

    /** Строка, к которой идёт прокрутка. */
    public int target() {
        return target;
    }

    /** Показываемое смещение в строках (дробное, пока идёт анимация). */
    public double offset() {
        return current;
    }

    /** Смещение в пикселях при высоте строки {@code step}. */
    public int pixels(int step) {
        return (int) Math.round(current * step);
    }

    /** Шаг анимации по реальному времени между кадрами (вызывать раз за кадр). */
    public void tick(int max) {
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        advance(dt, max);
    }

    /** Шаг анимации на {@code dtSeconds} секунд. Размер списка мог измениться, поэтому цель заново ограничивается. */
    public void advance(double dtSeconds, int max) {
        target = clamp(target, max);
        double diff = target - current;
        if (Math.abs(diff) < 0.002) {
            current = target;
            return;
        }
        current += diff * (1.0 - Math.exp(-SPEED * Math.max(0.0, dtSeconds)));
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(Math.max(0, max), value));
    }
}
