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

    /** Длительность одного всплеска напоминания, секунды. */
    public static final double BURST_SECONDS = 1.6;

    /** Как часто счётчик напоминает о заражении вне зоны (период между началами всплесков, секунды): чем выше доза, тем чаще. */
    public static double reminderPeriod(RadiationReadout.Tone tone) {
        switch (tone) {
            case GREEN:
                return 8.0;
            case YELLOW:
                return 5.5;
            default:
                return 3.5;
        }
    }

    /** Громкость всплеска вне зоны (не полная): чем выше доза, тем громче. */
    public static double reminderBurstVolume(RadiationReadout.Tone tone) {
        switch (tone) {
            case GREEN:
                return 0.30;
            case YELLOW:
                return 0.40;
            default:
                return 0.55;
        }
    }

    /**
     * Желаемая громкость вне зоны в момент {@code secondsSinceExit} после выхода: всплеск в начале каждого периода,
     * между всплесками тишина. Сразу после выхода идёт первый всплеск.
     */
    public static double reminderVolume(RadiationReadout.Tone tone, double secondsSinceExit) {
        if (!(secondsSinceExit >= 0.0)) {
            return 0.0;
        }
        double phase = secondsSinceExit % reminderPeriod(tone);
        return phase < BURST_SECONDS ? reminderBurstVolume(tone) : 0.0;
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

    /**
     * Плавное изменение громкости по экспоненте (как у настоящего «затухания»): за каждый шаг проходит часть оставшегося пути.
     * Постоянная времени {@code tauRise} секунд для нарастания и {@code tauFall} для затихания: примерно за три постоянные
     * громкость доходит до 95% пути. В отличие от линейного {@link #fade}, время не зависит от того, насколько громко звук
     * (тихий всплеск не обрывается за доли секунды).
     */
    public static double smooth(double current, double target, double dt, double tauRise, double tauFall) {
        if (!(dt > 0.0)) {
            return current;
        }
        double tau = target > current ? tauRise : tauFall;
        double k = 1.0 - Math.exp(-dt / tau);
        return current + (target - current) * k;
    }
}
