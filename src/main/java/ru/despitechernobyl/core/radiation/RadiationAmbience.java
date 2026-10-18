package ru.despitechernobyl.core.radiation;

/**
 * Фоновый звук радиации (треск счётчика): какую запись играть и как громко. Чистые правила без Minecraft.
 *
 * Запись выбирается по накопленной дозе игрока, как цвет значка: малая доза (зелёный) это level_1, средняя (жёлтый) level_2,
 * критическая (красный) level_3_death. Громкость зависит от того, как глубоко игрок в зоне (по заполнению шкалы).
 */
public final class RadiationAmbience {

    /** Самая тихая слышимая громкость в зоне (у самого края). */
    public static final double MIN_VOLUME = 0.30;

    private RadiationAmbience() {
    }

    /** Номер записи 1..3 для цвета значка. */
    public static int clipFor(RadiationReadout.Tone tone) {
        switch (tone) {
            case GREEN:
                return 1;
            case YELLOW:
                return 2;
            default:
                return 3;
        }
    }

    /** Желаемая громкость 0..1. Вне зоны (0 делений шкалы) звука нет. */
    public static double targetVolume(int gaugeSegments) {
        if (gaugeSegments <= 0) {
            return 0.0;
        }
        double share = Math.min(1.0, gaugeSegments / (double) RadiationReadout.GAUGE_SEGMENTS);
        return MIN_VOLUME + (1.0 - MIN_VOLUME) * share;
    }

    /**
     * Один шаг плавного изменения громкости. Нарастает не быстрее {@code riseSeconds} от нуля до единицы,
     * затихает не быстрее {@code fallSeconds}; {@code dt} секунд прошло.
     */
    public static double fade(double current, double target, double dt, double riseSeconds, double fallSeconds) {
        if (!(dt > 0.0)) {
            return current;
        }
        if (target > current) {
            return Math.min(target, current + dt / riseSeconds);
        }
        return Math.max(target, current - dt / fallSeconds);
    }
}
