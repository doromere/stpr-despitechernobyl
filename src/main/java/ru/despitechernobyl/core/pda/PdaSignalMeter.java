package ru.despitechernobyl.core.pda;

/**
 * Живая анимация полосок связи в шапке ПДА (0..4 полоски):
 * в обычных условиях сигнал держится на 3–4 полосках, но периодически «плавает» —
 * проседает до 1–2 и изредка ненадолго пропадает полностью (как нестабильная радиосвязь в Зоне).
 * При пси-излучении, сильной радиации или выбросе связь падает сильнее.
 * Это правила (ядро): без Minecraft и OpenGL.
 */
public final class PdaSignalMeter {

    private PdaSignalMeter() {
    }

    /**
     * Возвращает текущее число активных полосок связи (0..4) в момент времени {@code timeSec}.
     */
    public static int barsAt(double timeSec, double psiDose, double radDose, boolean emissionActive) {
        if (emissionActive) {
            // Во время выброса связь почти мертва — лишь редкие всплески 1 полоски
            double pulse = Math.sin(timeSec * 4.3) * Math.sin(timeSec * 1.7 + 0.8);
            return pulse > 0.72 ? 1 : 0;
        }

        // Медленное органичное «дыхание» приёма + редкие провалы сигнала
        double slow = 0.5 + 0.5 * Math.sin(timeSec * 0.42 + 0.3);
        double mid = 0.5 + 0.5 * Math.sin(timeSec * 1.13 + 2.1);
        double dipWave = Math.sin(timeSec * 0.27) * Math.sin(timeSec * 0.61 + 1.4);

        // Короткое полное пропадание сигнала (раз в ~18–25 секунд на ~1–1.5 сек)
        double dropCycle = (timeSec % 21.0);
        boolean briefDropout = dropCycle > 19.4 && dropCycle < 20.6;
        if (briefDropout) {
            return (dropCycle > 19.7 && dropCycle < 20.3) ? 0 : 1;
        }

        double strength = 0.68 + 0.22 * slow + 0.14 * mid - (dipWave > 0.55 ? (dipWave - 0.55) * 1.15 : 0.0);

        // Влияние пси-излучения и сильной радиации
        double hazardPenalty = clamp01((psiDose - 10.0) / 70.0) * 0.75
                + clamp01((radDose - 35.0) / 65.0) * 0.45;
        strength = clamp01(strength - hazardPenalty);

        if (strength < 0.14) {
            return 0;
        }
        if (strength < 0.36) {
            return 1;
        }
        if (strength < 0.58) {
            return 2;
        }
        if (strength < 0.80) {
            return 3;
        }
        return 4;
    }

    private static double clamp01(double v) {
        return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v);
    }
}
