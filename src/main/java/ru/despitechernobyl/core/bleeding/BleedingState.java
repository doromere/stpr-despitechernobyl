package ru.despitechernobyl.core.bleeding;

/**
 * Состояние кровотечения одного игрока (шкала 0..100%).
 * Отвечает за усиление от ударов, постепенное заживление, расчёт урона и параметров красной виньетки.
 * Чистая логика ядра: без зависимостей от Minecraft.
 */
public final class BleedingState {

    private double level;

    public BleedingState() {
        this(0.0);
    }

    public BleedingState(double initialLevel) {
        setLevel(initialLevel);
    }

    public double getLevel() {
        return level;
    }

    public int getPercent() {
        return (int) Math.round(level);
    }

    public boolean isBleeding() {
        return level > 0.05;
    }

    public BleedingLevel getKind(BleedingSettings settings) {
        return (settings == null ? BleedingSettings.DEFAULT : settings).levelOf(level);
    }

    public void setLevel(double value) {
        if (Double.isNaN(value) || value <= 0.0) {
            this.level = 0.0;
        } else {
            this.level = Math.min(BleedingSettings.MAX_LEVEL, value);
        }
    }

    /** Усиливает кровотечение на {@code amount} процентов (не выше 100%). */
    public double add(double amount) {
        if (amount <= 0.0 || Double.isNaN(amount)) {
            return 0.0;
        }
        double before = level;
        setLevel(level + amount);
        return level - before;
    }

    /** Останавливает или ослабляет кровотечение (бинт, аптечка). Возвращает, на сколько реально снизилось. */
    public double cure(double amount) {
        if (amount <= 0.0 || Double.isNaN(amount) || level <= 0.0) {
            return 0.0;
        }
        double before = level;
        setLevel(level - amount);
        return before - level;
    }

    public void clear() {
        this.level = 0.0;
    }

    /**
     * Шаг по времени (самозаживление). Слабое кровотечение постепенно проходит само,
     * среднее затягивается очень медленно, сильное почти не спадает без бинта.
     */
    public double tick(double seconds, BleedingSettings settings) {
        if (seconds <= 0.0 || !isBleeding()) {
            return 0.0;
        }
        BleedingSettings s = settings == null ? BleedingSettings.DEFAULT : settings;
        double decay = s.decayPerSecond(level) * seconds;
        return cure(decay);
    }

    public double damagePerSecond(BleedingSettings settings) {
        if (!isBleeding()) {
            return 0.0;
        }
        BleedingSettings s = settings == null ? BleedingSettings.DEFAULT : settings;
        return s.damagePerSecond(level);
    }

    /**
     * Интенсивность красной виньетки (0..1) для шейдера на экране.
     * Слабое кровотечение даёт лёгкий намёк по самым краям, сильное — заметную пульсирующую виньетку.
     */
    public static float vignetteIntensity(double levelPercent) {
        if (levelPercent <= 0.5) {
            return 0.0F;
        }
        double norm = Math.max(0.0, Math.min(1.0, levelPercent / BleedingSettings.MAX_LEVEL));
        // Плавная кривая: на 20% ~ 0.14, на 50% ~ 0.36, на 100% ~ 0.80
        return (float) (0.08 + 0.72 * Math.pow(norm, 1.15));
    }

    /** Частота мягкой пульсации виньетки в Гц (0.65..1.35 Гц). */
    public static float pulseFrequencyHz(double levelPercent) {
        double norm = Math.max(0.0, Math.min(1.0, levelPercent / BleedingSettings.MAX_LEVEL));
        return (float) (0.65 + 0.70 * norm);
    }
}
