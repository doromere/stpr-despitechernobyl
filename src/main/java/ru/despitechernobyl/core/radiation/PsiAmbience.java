package ru.despitechernobyl.core.radiation;

/**
 * Напоминание «голосов» пси-излучения после выхода из зоны: отдельные отрывки записи с тишиной между ними (а не сплошной фон).
 * Записи автора длинные и плавные, поэтому паузы длиннее, чем у треска счётчика радиации ({@link RadiationAmbience}):
 * отрывок звучит около 1.5 секунды, потом несколько секунд тишины. Чем выше доза, тем чаще и громче. Чистые правила без Minecraft.
 */
public final class PsiAmbience {

    /** Длительность одного отрывка, секунды. */
    public static final double BURST_SECONDS = 1.5;

    private PsiAmbience() {
    }

    /** Период между началами отрывков, секунды. */
    public static double period(RadiationReadout.Tone tone) {
        switch (tone) {
            case GREEN:
                return 14.0;
            case YELLOW:
                return 10.0;
            default:
                return 7.0;
        }
    }

    /** Громкость отрывка (не полная): чем выше доза, тем громче. */
    public static double burstVolume(RadiationReadout.Tone tone) {
        switch (tone) {
            case GREEN:
                return 0.30;
            case YELLOW:
                return 0.40;
            default:
                return 0.55;
        }
    }

    /** Желаемая громкость в момент {@code secondsSinceExit} после выхода из зоны: отрывок в начале каждого периода, дальше тишина. */
    public static double reminderVolume(RadiationReadout.Tone tone, double secondsSinceExit) {
        if (!(secondsSinceExit >= 0.0)) {
            return 0.0;
        }
        return secondsSinceExit % period(tone) < BURST_SECONDS ? burstVolume(tone) : 0.0;
    }
}
