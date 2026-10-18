package ru.despitechernobyl.core.ui;

/**
 * Плавное выезжание панели: выезжает, пока нужно её показывать, и уезжает через {@code lingerSeconds} после того,
 * как нужда пропала. Без Minecraft: время передаётся извне, поэтому поведение проверяется тестами.
 */
public final class SlidePanel {

    private final double slideSeconds;
    private final double hideSeconds;
    private final double lingerSeconds;
    private double progress; // 0 = спрятана, 1 = выехала
    private double lingerLeft;

    public SlidePanel(double slideSeconds, double lingerSeconds) {
        this(slideSeconds, slideSeconds, lingerSeconds);
    }

    /** {@code slideSeconds} время выезда, {@code hideSeconds} время убирания (может быть быстрее). */
    public SlidePanel(double slideSeconds, double hideSeconds, double lingerSeconds) {
        if (!(slideSeconds > 0.0) || !(hideSeconds > 0.0) || !(lingerSeconds >= 0.0)) {
            throw new IllegalArgumentException("slideSeconds and hideSeconds must be > 0 and lingerSeconds >= 0");
        }
        this.slideSeconds = slideSeconds;
        this.hideSeconds = hideSeconds;
        this.lingerSeconds = lingerSeconds;
    }

    /** Продвигает время на {@code dt} секунд. {@code wanted}: сейчас нужно показывать панель. */
    public void update(double dt, boolean wanted) {
        if (!(dt > 0.0)) {
            return;
        }
        if (wanted) {
            lingerLeft = lingerSeconds;
        } else {
            lingerLeft = Math.max(0.0, lingerLeft - dt);
        }
        boolean show = wanted || lingerLeft > 0.0;
        progress = show ? Math.min(1.0, progress + dt / slideSeconds) : Math.max(0.0, progress - dt / hideSeconds);
    }

    /** Линейный прогресс 0..1. */
    public double getProgress() {
        return progress;
    }

    /** Прогресс со сглаживанием (быстро в начале, мягко в конце), 0..1. */
    public double eased() {
        double t = 1.0 - progress;
        return 1.0 - t * t * t;
    }

    public boolean isVisible() {
        return progress > 0.0;
    }

    public void reset() {
        progress = 0.0;
        lingerLeft = 0.0;
    }
}
