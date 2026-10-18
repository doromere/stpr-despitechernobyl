package ru.despitechernobyl.core.radiation;

/**
 * Показания радиационного индикатора на экране: что и как показывать. Чистые правила без Minecraft.
 *
 * Значение и шкала показывают силу излучения там, где стоит игрок (растёт к центру зоны).
 * Значок мигает и меняет цвет по накопленной дозе игрока: зелёный для малой, жёлтый для средней, красный для критической;
 * чем выше доза, тем чаще мигает.
 */
public final class RadiationReadout {

    public enum Tone { GREEN, YELLOW, RED }

    /** Число делений шкалы. */
    public static final int GAUGE_SEGMENTS = 10;
    /** Перевод единиц дозы в секунду в показываемые «мЗв/ч»: уровень 1 в ядре даёт 1.00, уровень 5 даёт 60.0. */
    public static final double DISPLAY_FACTOR = 10.0;

    private final double displayRate;
    private final int gaugeSegments;
    private final int dosePercent;
    private final int protectionPercent;
    private final Tone tone;
    private final double flashHz;

    private RadiationReadout(double displayRate, int gaugeSegments, int dosePercent, int protectionPercent, Tone tone, double flashHz) {
        this.displayRate = displayRate;
        this.gaugeSegments = gaugeSegments;
        this.dosePercent = dosePercent;
        this.protectionPercent = protectionPercent;
        this.tone = tone;
        this.flashHz = flashHz;
    }

    /**
     * @param zoneLevel         уровень зоны (1..5) в точке игрока, 0 если игрок вне зон
     * @param falloff           спад к краю зоны (0..1)
     * @param dose              накопленная доза игрока
     * @param protectionRating  рейтинг защиты от радиации со всей экипировки
     */
    public static RadiationReadout compute(RadiationSettings settings, int zoneLevel, double falloff, double dose, double protectionRating) {
        boolean inZone = zoneLevel >= HazardLevels.MIN_LEVEL;
        double rate = inZone ? settings.rawRate(zoneLevel, falloff) : 0.0;
        int segments = 0;
        if (rate > 0.0) {
            // корень делает малые уровни заметными: уровень 1 около 2 делений, уровень 5 все 10
            double share = Math.sqrt(Math.min(1.0, rate / settings.maxRate()));
            segments = Math.max(1, Math.min(GAUGE_SEGMENTS, (int) Math.ceil(share * GAUGE_SEGMENTS - 1e-9)));
        }
        double clampedDose = Math.max(0.0, Math.min(settings.getMaxDose(), Double.isNaN(dose) ? 0.0 : dose));
        int dosePercent = (int) Math.round(clampedDose / settings.getMaxDose() * 100.0);
        int refLevel = inZone ? zoneLevel : HazardLevels.MIN_LEVEL;
        int protectionPercent = (int) Math.round((1.0 - HazardLevels.passFraction(protectionRating, refLevel)) * 100.0);

        Tone tone;
        double hz;
        switch (settings.levelFor(clampedDose)) {
            case NONE:
                tone = Tone.GREEN;
                hz = 0.7;
                break;
            case LOW:
                tone = Tone.GREEN;
                hz = 1.0;
                break;
            case MEDIUM:
                tone = Tone.YELLOW;
                hz = 2.0;
                break;
            case HIGH:
                tone = Tone.RED;
                hz = 3.5;
                break;
            default:
                tone = Tone.RED;
                hz = 5.5;
                break;
        }
        return new RadiationReadout(rate * DISPLAY_FACTOR, segments, dosePercent, protectionPercent, tone, hz);
    }

    /** Показываемое значение, мЗв/ч. */
    public double getDisplayRate() {
        return displayRate;
    }

    /** Сколько делений шкалы заполнено (0..10). */
    public int getGaugeSegments() {
        return gaugeSegments;
    }

    public int getDosePercent() {
        return dosePercent;
    }

    /** Какую долю излучения текущей зоны останавливает экипировка, проценты. */
    public int getProtectionPercent() {
        return protectionPercent;
    }

    public Tone getTone() {
        return tone;
    }

    /** Частота мигания значка, раз в секунду. */
    public double getFlashHz() {
        return flashHz;
    }

    /** Яркость значка в момент {@code seconds}: плавно мигает между 0.25 и 1.0 с частотой {@link #getFlashHz()}. */
    public double flashBrightness(double seconds) {
        double wave = 0.5 + 0.5 * Math.sin(2.0 * Math.PI * flashHz * seconds - Math.PI / 2.0); // 0..1, старт с тёмного
        return 0.25 + 0.75 * wave * wave;
    }
}
