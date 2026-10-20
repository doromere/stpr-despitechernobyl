package ru.despitechernobyl.core.radiation;

/**
 * Звук «голосов» пси-излучения после выхода из зоны: тот же фон, что играет в зоне (запись по уровню дозы), но сплошной и без привязки
 * к глубине в зоне. Он звучит, пока игрок заражён, и затихает, когда доза спадает ниже порога заражения. Чем выше уровень, тем громче.
 * Чистые правила без Minecraft.
 */
public final class PsiAmbience {

    private PsiAmbience() {
    }

    /** Постоянная громкость вне зоны (0..1 до общей настройки) для цвета значка. */
    public static double steadyVolume(RadiationReadout.Tone tone) {
        switch (tone) {
            case GREEN:
                return 0.40;
            case YELLOW:
                return 0.55;
            default:
                return 0.75;
        }
    }
}
