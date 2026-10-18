package ru.despitechernobyl.core.radiation;

/**
 * Доза радиации игрока. Единственное место, где доза меняется: все пути (зона, лечение, смерть) идут через методы ниже,
 * поэтому доза всегда остаётся в пределах от 0 до предела.
 */
public final class RadiationState {

    private final RadiationSettings settings;
    private double dose;

    public RadiationState(RadiationSettings settings) {
        this(settings, 0.0);
    }

    public RadiationState(RadiationSettings settings, double dose) {
        this.settings = settings;
        this.dose = clamp(dose);
    }

    public double getDose() {
        return dose;
    }

    public RadiationLevel getLevel() {
        return settings.levelFor(dose);
    }

    /**
     * Проходит время {@code seconds}. В зоне с силой {@code intensity} (единиц в секунду) и защитой {@code protection}
     * (0..1) доза растёт, а организм одновременно потихоньку выводит часть. Возвращает, на сколько изменилась доза.
     */
    public double tick(double seconds, double intensity, double protection) {
        if (!(seconds > 0.0)) {
            return 0.0;
        }
        double gain = Math.max(0.0, intensity) * (1.0 - Math.max(0.0, Math.min(Protection.MAX, protection))) * seconds;
        double loss = settings.getDecayPerSecond() * seconds;
        double before = dose;
        dose = clamp(dose + gain - loss);
        return dose - before;
    }

    /** Антирад и подобное: снижает дозу на {@code amount}. Возвращает, на сколько реально снизилась. */
    public double cure(double amount) {
        if (!(amount > 0.0)) {
            return 0.0;
        }
        double before = dose;
        dose = clamp(dose - amount);
        return before - dose;
    }

    /** Прямая установка дозы (админская проверка, загрузка). Значение обрезается до 0..предела. */
    public void setDose(double value) {
        dose = clamp(value);
    }

    /** Полная очистка, например после смерти. */
    public void reset() {
        dose = 0.0;
    }

    private double clamp(double value) {
        if (Double.isNaN(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(settings.getMaxDose(), value));
    }
}
