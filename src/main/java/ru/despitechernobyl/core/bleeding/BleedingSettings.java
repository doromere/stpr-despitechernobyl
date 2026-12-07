package ru.despitechernobyl.core.bleeding;

/**
 * Настройки баланса механики кровотечения (шкала 0..100%).
 * Значения по умолчанию совпадают с настройками в despitechernobyl-gameplay.cfg.
 * Чистая логика ядра: без зависимостей от Minecraft.
 */
public final class BleedingSettings {

    public static final double MAX_LEVEL = 100.0;
    public static final double LIGHT_MAX = 35.0;
    public static final double MEDIUM_MAX = 70.0;

    public static final BleedingSettings DEFAULT = new BleedingSettings(
            0.25, 0.04, 1.0, 4.5,
            1.1, 0.25, 0.05,
            0.20, 0.50, 1.00);

    private final double baseHitChance;
    private final double chancePerDamage;
    private final double minPhysicalDamage;
    private final double amountPerDamage;
    private final double lightDecayPerSecond;
    private final double mediumDecayPerSecond;
    private final double heavyDecayPerSecond;
    private final double lightDamagePerSecond;
    private final double mediumDamagePerSecond;
    private final double heavyDamagePerSecond;

    public BleedingSettings(double baseHitChance, double chancePerDamage, double minPhysicalDamage,
                            double amountPerDamage, double lightDecayPerSecond, double mediumDecayPerSecond,
                            double heavyDecayPerSecond, double lightDamagePerSecond, double mediumDamagePerSecond,
                            double heavyDamagePerSecond) {
        this.baseHitChance = clamp01(baseHitChance);
        this.chancePerDamage = Math.max(0.0, chancePerDamage);
        this.minPhysicalDamage = Math.max(0.0, minPhysicalDamage);
        this.amountPerDamage = Math.max(0.0, amountPerDamage);
        this.lightDecayPerSecond = Math.max(0.0, lightDecayPerSecond);
        this.mediumDecayPerSecond = Math.max(0.0, mediumDecayPerSecond);
        this.heavyDecayPerSecond = Math.max(0.0, heavyDecayPerSecond);
        this.lightDamagePerSecond = Math.max(0.0, lightDamagePerSecond);
        this.mediumDamagePerSecond = Math.max(0.0, mediumDamagePerSecond);
        this.heavyDamagePerSecond = Math.max(0.0, heavyDamagePerSecond);
    }

    public double getBaseHitChance() {
        return baseHitChance;
    }

    public double getChancePerDamage() {
        return chancePerDamage;
    }

    public double getMinPhysicalDamage() {
        return minPhysicalDamage;
    }

    public double getAmountPerDamage() {
        return amountPerDamage;
    }

    public double getLightDecayPerSecond() {
        return lightDecayPerSecond;
    }

    public double getMediumDecayPerSecond() {
        return mediumDecayPerSecond;
    }

    public double getHeavyDecayPerSecond() {
        return heavyDecayPerSecond;
    }

    public double getLightDamagePerSecond() {
        return lightDamagePerSecond;
    }

    public double getMediumDamagePerSecond() {
        return mediumDamagePerSecond;
    }

    public double getHeavyDamagePerSecond() {
        return heavyDamagePerSecond;
    }

    public BleedingLevel levelOf(double value) {
        if (!(value > 0.05)) {
            return BleedingLevel.NONE;
        }
        if (value <= LIGHT_MAX) {
            return BleedingLevel.LIGHT;
        }
        if (value <= MEDIUM_MAX) {
            return BleedingLevel.MEDIUM;
        }
        return BleedingLevel.HEAVY;
    }

    public double decayPerSecond(double value) {
        switch (levelOf(value)) {
            case LIGHT:
                return lightDecayPerSecond;
            case MEDIUM:
                return mediumDecayPerSecond;
            case HEAVY:
                return heavyDecayPerSecond;
            default:
                return 0.0;
        }
    }

    public double damagePerSecond(double value) {
        switch (levelOf(value)) {
            case LIGHT:
                return lightDamagePerSecond;
            case MEDIUM:
                return mediumDamagePerSecond;
            case HEAVY:
                return heavyDamagePerSecond;
            default:
                return 0.0;
        }
    }

    /**
     * Итоговый шанс (0..1) получить кровотечение при физическом ударе:
     * зависит от урона, бонуса артефактов (например «Дикобраз» +25%) и снижается защитой брони (0..100%).
     */
    public double computeHitChance(double damage, double armorBleedProtectionPercent, double artifactBleedChancePercent) {
        if (damage < minPhysicalDamage) {
            return 0.0;
        }
        double raw = baseHitChance + damage * chancePerDamage + Math.max(0.0, artifactBleedChancePercent) / 100.0;
        double prot = Math.max(0.0, Math.min(95.0, armorBleedProtectionPercent)) / 100.0;
        return clamp01(raw * (1.0 - prot));
    }

    /**
     * Сколько процентов (0..100) добавляется к шкале кровотечения при срабатывании раны.
     */
    public double computeHitAmount(double damage, double armorBleedProtectionPercent) {
        if (damage <= 0.0) {
            return 0.0;
        }
        double prot = Math.max(0.0, Math.min(95.0, armorBleedProtectionPercent)) / 100.0;
        double raw = Math.max(8.0, damage * amountPerDamage);
        return Math.min(MAX_LEVEL, raw * (1.0 - prot * 0.85));
    }

    private static double clamp01(double v) {
        if (v <= 0.0 || Double.isNaN(v)) {
            return 0.0;
        }
        return v >= 1.0 ? 1.0 : v;
    }
}
