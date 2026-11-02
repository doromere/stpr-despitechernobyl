package ru.despitechernobyl.core.emission;

/**
 * Числа выброса: сколько длится покой и каждая фаза, сколько секунд каждая из трёх стадий волны, как часто бьёт удар
 * и какой он силы на каждой стадии. Неизменяемый класс. Это правила (ядро): без Minecraft.
 *
 * Сила удара задана в процентах от полного здоровья, ровно как число на панели здоровья (100 это полное).
 * На первых двух стадиях удар отнимает столько процентов. На третьей, смертельной, удар оставляет здоровому игроку
 * {@code lethalLeavePercent} процентов (по просьбе автора: 5-10), а второй такой удар уже убивает.
 */
public final class EmissionSettings {

    public static final int STAGES = 3;

    private final double calmMinSeconds;
    private final double calmMaxSeconds;
    private final double warning1Seconds;
    private final double warning2Seconds;
    private final double[] stageSeconds;
    private final double pulseSeconds;
    private final double stage1DamagePercent;
    private final double stage2DamagePercent;
    private final double lethalLeavePercent;

    public EmissionSettings(double calmMinSeconds, double calmMaxSeconds, double warning1Seconds, double warning2Seconds,
                            double[] stageSeconds, double pulseSeconds, double stage1DamagePercent, double stage2DamagePercent,
                            double lethalLeavePercent) {
        if (stageSeconds == null || stageSeconds.length != STAGES) {
            throw new IllegalArgumentException("нужно ровно " + STAGES + " стадии");
        }
        for (double v : new double[] {calmMinSeconds, calmMaxSeconds, warning1Seconds, warning2Seconds, pulseSeconds,
                stage1DamagePercent, stage2DamagePercent, lethalLeavePercent}) {
            if (Double.isNaN(v) || Double.isInfinite(v) || v < 0.0) {
                throw new IllegalArgumentException("bad emission values");
            }
        }
        for (double v : stageSeconds) {
            if (Double.isNaN(v) || Double.isInfinite(v) || !(v > 0.0)) {
                throw new IllegalArgumentException("стадия должна длиться дольше нуля");
            }
        }
        if (!(pulseSeconds > 0.0)) {
            throw new IllegalArgumentException("интервал ударов должен быть больше нуля");
        }
        if (calmMaxSeconds < calmMinSeconds) {
            throw new IllegalArgumentException("покой: максимум меньше минимума");
        }
        if (stage1DamagePercent > 100.0 || stage2DamagePercent > 100.0 || lethalLeavePercent > 100.0) {
            throw new IllegalArgumentException("проценты не больше 100");
        }
        this.calmMinSeconds = calmMinSeconds;
        this.calmMaxSeconds = calmMaxSeconds;
        this.warning1Seconds = warning1Seconds;
        this.warning2Seconds = warning2Seconds;
        this.stageSeconds = stageSeconds.clone();
        this.pulseSeconds = pulseSeconds;
        this.stage1DamagePercent = stage1DamagePercent;
        this.stage2DamagePercent = stage2DamagePercent;
        this.lethalLeavePercent = lethalLeavePercent;
    }

    /**
     * Числа по умолчанию: покой от 2.5 до 3.5 часов («примерно три»), предупреждение 1 три минуты, предупреждение 2 минута,
     * стадии 45, 45 и 60 секунд, удар каждые 15 секунд: 10%, 25% и «оставить 7.5%» (на панели это 8).
     */
    public static EmissionSettings defaults() {
        return new EmissionSettings(150 * 60.0, 210 * 60.0, 180.0, 60.0, new double[] {45.0, 45.0, 60.0}, 15.0, 10.0, 25.0, 7.5);
    }

    public double getCalmMinSeconds() {
        return calmMinSeconds;
    }

    public double getCalmMaxSeconds() {
        return calmMaxSeconds;
    }

    /** Длина покоя из числа {@code random01} в диапазоне [0, 1): от минимума до максимума. */
    public double calmFor(double random01) {
        double r = Double.isNaN(random01) ? 0.0 : Math.max(0.0, Math.min(1.0, random01));
        return calmMinSeconds + (calmMaxSeconds - calmMinSeconds) * r;
    }

    public double getWarning1Seconds() {
        return warning1Seconds;
    }

    public double getWarning2Seconds() {
        return warning2Seconds;
    }

    /** Сколько секунд длится стадия {@code stage} (1..3). */
    public double stageSeconds(int stage) {
        return stageSeconds[Math.max(1, Math.min(STAGES, stage)) - 1];
    }

    /** Сколько секунд идёт вся волна (сумма трёх стадий). */
    public double waveSeconds() {
        return stageSeconds[0] + stageSeconds[1] + stageSeconds[2];
    }

    public double getPulseSeconds() {
        return pulseSeconds;
    }

    /** Сколько ударов в стадии {@code stage}: сколько раз интервал целиком укладывается в стадию. */
    public int pulsesIn(int stage) {
        return (int) Math.floor(stageSeconds(stage) / pulseSeconds + 1.0e-9);
    }

    public double getStage1DamagePercent() {
        return stage1DamagePercent;
    }

    public double getStage2DamagePercent() {
        return stage2DamagePercent;
    }

    /** Сколько процентов здоровья остаётся у здорового игрока после первого смертельного удара третьей стадии. */
    public double getLethalLeavePercent() {
        return lethalLeavePercent;
    }
}
