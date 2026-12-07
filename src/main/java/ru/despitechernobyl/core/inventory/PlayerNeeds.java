package ru.despitechernobyl.core.inventory;

/**
 * Самочувствие игрока в тот момент, когда он хочет применить предмет: доза радиации, здоровье и сытость.
 * Нужно, чтобы правила могли решить, есть ли смысл применять предмет (не тратить бинт при полном здоровье).
 * Неизменяемый класс. Это правила (ядро): без Minecraft.
 */
public final class PlayerNeeds {

    /** Полная сытость в единицах Minecraft. */
    public static final double MAX_FOOD = 20.0;

    private final double dose;
    private final double toxicDose;
    private final double psiDose;
    private final double thermalDose;
    private final double bleedingLevel;
    private final double health;
    private final double maxHealth;
    private final double foodLevel;

    public PlayerNeeds(double dose, double health, double maxHealth, double foodLevel) {
        this(dose, 0.0, health, maxHealth, foodLevel);
    }

    /** То же и доза отравления химией {@code toxicDose}. */
    public PlayerNeeds(double dose, double toxicDose, double health, double maxHealth, double foodLevel) {
        this(dose, toxicDose, 0.0, health, maxHealth, foodLevel);
    }

    /** То же и доза пси-излучения {@code psiDose}. */
    public PlayerNeeds(double dose, double toxicDose, double psiDose, double health, double maxHealth, double foodLevel) {
        this(dose, toxicDose, psiDose, 0.0, health, maxHealth, foodLevel);
    }

    /** То же и доза термического заражения (перегрева) {@code thermalDose}. */
    public PlayerNeeds(double dose, double toxicDose, double psiDose, double thermalDose, double health, double maxHealth,
                       double foodLevel) {
        this(dose, toxicDose, psiDose, thermalDose, 0.0, health, maxHealth, foodLevel);
    }

    /** То же и уровень кровотечения {@code bleedingLevel} (0..100%). */
    public PlayerNeeds(double dose, double toxicDose, double psiDose, double thermalDose, double bleedingLevel,
                       double health, double maxHealth, double foodLevel) {
        this.bleedingLevel = Math.max(0.0, bleedingLevel);
        this.thermalDose = Math.max(0.0, thermalDose);
        this.psiDose = Math.max(0.0, psiDose);
        this.toxicDose = Math.max(0.0, toxicDose);
        this.dose = Math.max(0.0, dose);
        this.maxHealth = Math.max(1.0, maxHealth);
        this.health = Math.max(0.0, Math.min(this.maxHealth, health));
        this.foodLevel = Math.max(0.0, Math.min(MAX_FOOD, foodLevel));
    }

    public double getDose() {
        return dose;
    }

    public double getToxicDose() {
        return toxicDose;
    }

    public double getPsiDose() {
        return psiDose;
    }

    public double getThermalDose() {
        return thermalDose;
    }

    public double getBleedingLevel() {
        return bleedingLevel;
    }

    public boolean isBleeding() {
        return bleedingLevel > 0.05;
    }

    public double getHealth() {
        return health;
    }

    public double getMaxHealth() {
        return maxHealth;
    }

    public double getFoodLevel() {
        return foodLevel;
    }

    /** Сколько здоровья не хватает до полного. */
    public double missingHealth() {
        return maxHealth - health;
    }

    public boolean isHungry() {
        return foodLevel < MAX_FOOD - 1.0e-6;
    }
}
