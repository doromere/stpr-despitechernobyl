package ru.despitechernobyl.core.pda;

/**
 * Расчёт уровня радиопомех, глитча и вспышки включения для GLSL-шейдера экрана 3D-ПДА.
 * Реагирует на пси-излучение, высокую радиацию и волну выброса.
 * Это правила (ядро): без Minecraft и OpenGL.
 */
public final class PdaInterference {

    public static final class State {
        /** Общий уровень электромагнитного шума [0..1]. */
        public final float staticNoise;
        /** Сила горизонтального глитча и RGB-сдвига [0..1]. */
        public final float glitch;
        /** Короткая яркая полоса/вспышка включения ЖК-матрицы [0..1]. */
        public final float bootFlash;

        public State(float staticNoise, float glitch, float bootFlash) {
            this.staticNoise = staticNoise;
            this.glitch = glitch;
            this.bootFlash = bootFlash;
        }
    }

    private PdaInterference() {
    }

    /**
     * Вычисляет параметры помех экрана ПДА.
     *
     * @param screenPower         питание экрана [0..1] (растёт при доставании ПДА)
     * @param psiDose             текущая доза пси-излучения (0..100+)
     * @param radDose             текущая доза радиации (0..100+)
     * @param emissionWaveActive  идёт ли активная волна выброса
     * @param emissionWarning     идёт ли предупреждение о выбросе
     */
    public static State compute(double screenPower, double psiDose, double radDose,
                                boolean emissionWaveActive, boolean emissionWarning) {
        double p = clamp01(screenPower);
        // Пик вспышки включения в момент, когда экран только зажигается (0.05..0.55)
        double bootFlash = 0.0;
        if (p > 0.02 && p < 0.65) {
            double x = (p - 0.28) / 0.25;
            bootFlash = Math.exp(-x * x);
        }

        // Пси-излучение начинает давать помехи уже с дозы 10, радиация — с 35
        double psiFactor = clamp01((psiDose - 10.0) / 70.0);
        double radFactor = clamp01((radDose - 35.0) / 65.0) * 0.55;
        double emNoise = emissionWaveActive ? 0.90 : (emissionWarning ? 0.34 : 0.0);
        double emGlitch = emissionWaveActive ? 0.96 : (emissionWarning ? 0.38 : 0.0);

        double noise = clamp01(Math.max(emNoise, Math.max(psiFactor * 0.85, radFactor)));
        double glitch = clamp01(Math.max(emGlitch, Math.max(psiFactor * 0.95, radFactor * 0.55)));
        return new State((float) noise, (float) glitch, (float) bootFlash);
    }

    private static double clamp01(double v) {
        return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v);
    }
}
