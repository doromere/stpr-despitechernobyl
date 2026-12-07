package ru.despitechernobyl.core.npc;

import java.util.Collections;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.upgrade.ArmorStats;

/**
 * Привязка NPC к системе здоровья и брони Despite Chernobyl (чистое ядро, без Minecraft).
 * Правила, утверждённые автором:
 * - броня NPC работает на 100% эффективности и НЕ изнашивается при получении урона;
 * - при смерти NPC его броня НЕ выпадает игрокам.
 */
public final class NpcArmorProfile {

    public static final int MIN_HEALTH = 1;
    public static final int MAX_HEALTH = 2000;
    public static final int DEFAULT_HEALTH = 40;
    public static final int DEFAULT_RESPAWN_SECONDS = 20;
    public static final int MAX_GRADE = 10;
    public static final double MAX_RESIST_PERCENT = 90.0;
    public static final double HAZARD_FULL_RATING = 400.0;

    /** Поведение тела после смерти: по умолчанию тело остаётся лежать на месте. */
    public static final int BODY_STAY = 0;
    public static final int BODY_HIDE = 1;

    /** Режим возрождения NPC. */
    public static final int RESPAWN_TIMER = 0;
    public static final int RESPAWN_DAY = 1;
    public static final int RESPAWN_NIGHT = 2;
    public static final int RESPAWN_NEVER = 3;
    public static final int RESPAWN_AFTER_EMISSION = 4;

    public static final NpcArmorProfile DEFAULT = new Builder().build();

    /** Вид входящего урона для расчёта защиты брони NPC. */
    public enum DamageKind {
        BULLET,
        MELEE_RUPTURE,
        RADIATION,
        CHEMICAL,
        PSIONIC,
        THERMAL,
        ELECTRIC,
        GENERIC
    }

    /** Итоговые расчётные показатели защиты NPC (для боя и полосок в редакторе). */
    public static final class DefenseSummary {
        private final double bulletResist;
        private final double ruptureResist;
        private final double radiation;
        private final double chemical;
        private final double psionic;
        private final double thermal;
        private final double electric;

        public DefenseSummary(double bulletResist, double ruptureResist,
                              double radiation, double chemical, double psionic,
                              double thermal, double electric) {
            this.bulletResist = clampPercent(bulletResist);
            this.ruptureResist = clampPercent(ruptureResist);
            this.radiation = Math.max(0.0, radiation);
            this.chemical = Math.max(0.0, chemical);
            this.psionic = Math.max(0.0, psionic);
            this.thermal = Math.max(0.0, thermal);
            this.electric = Math.max(0.0, electric);
        }

        public double getBulletResist() {
            return bulletResist;
        }

        public double getRuptureResist() {
            return ruptureResist;
        }

        public double getProtection(HazardType type) {
            if (type == null) {
                return 0.0;
            }
            switch (type) {
                case RADIATION:
                    return radiation;
                case CHEMICAL:
                    return chemical;
                case PSIONIC:
                    return psionic;
                case THERMAL:
                    return thermal;
                case ELECTRIC:
                    return electric;
                default:
                    return 0.0;
            }
        }
    }

    private final int maxHealth;
    private final int healthRegen;
    private final int combatRegen;
    private final int respawnSeconds;
    private final int respawnMode;
    private final int deathBodyMode;
    private final boolean invulnerable;
    private final String armorItemId;
    private final int armorGrade;
    private final double extraRuptureResist;

    private NpcArmorProfile(Builder b) {
        this.maxHealth = clamp(b.maxHealth, MIN_HEALTH, MAX_HEALTH);
        this.healthRegen = clamp(b.healthRegen, 0, 100);
        this.combatRegen = clamp(b.combatRegen, 0, 100);
        this.respawnSeconds = clamp(b.respawnSeconds, 0, 86400);
        this.respawnMode = clamp(b.respawnMode, RESPAWN_TIMER, RESPAWN_AFTER_EMISSION);
        this.deathBodyMode = b.deathBodyMode == BODY_HIDE ? BODY_HIDE : BODY_STAY;
        this.invulnerable = b.invulnerable;
        this.armorItemId = b.armorItemId == null ? "" : b.armorItemId.trim();
        this.armorGrade = clamp(b.armorGrade, 0, MAX_GRADE);
        this.extraRuptureResist = clampPercent(b.extraRuptureResist);
    }

    public int getMaxHealth() {
        return maxHealth;
    }

    public int getHealthRegen() {
        return healthRegen;
    }

    public int getCombatRegen() {
        return combatRegen;
    }

    public int getRespawnSeconds() {
        return respawnSeconds;
    }

    public int getRespawnMode() {
        return respawnMode;
    }

    public int getDeathBodyMode() {
        return deathBodyMode;
    }

    public boolean hideBodyOnDeath() {
        return deathBodyMode == BODY_HIDE;
    }

    public static String deathBodyLabelRu(int mode) {
        return mode == BODY_HIDE ? "Исчезает" : "Остаётся лежать";
    }

    public static String respawnModeLabelRu(int mode) {
        switch (mode) {
            case RESPAWN_DAY:
                return "Днём";
            case RESPAWN_NIGHT:
                return "Ночью";
            case RESPAWN_NEVER:
                return "Не возрождается";
            case RESPAWN_AFTER_EMISSION:
                return "После выброса";
            case RESPAWN_TIMER:
            default:
                return "По таймеру";
        }
    }

    public boolean isInvulnerable() {
        return invulnerable;
    }

    public String getArmorItemId() {
        return armorItemId;
    }

    public int getArmorGrade() {
        return armorGrade;
    }

    public double getExtraRuptureResist() {
        return extraRuptureResist;
    }

    /** По решению автора броня NPC никогда не изнашивается. */
    public boolean armorWearsOnHit() {
        return false;
    }

    /** По решению автора броня NPC никогда не выпадает при смерти. */
    public boolean dropsArmorOnDeath() {
        return false;
    }

    /** Считает итоговые защиты NPC по надетому костюму из каталога предметов (всегда 100% состояния). */
    public DefenseSummary computeDefense(ItemSpec armorSpec) {
        if (armorSpec == null || armorSpec.getSlotKind() != SlotKind.ARMOR) {
            return new DefenseSummary(0.0, extraRuptureResist, 0.0, 0.0, 0.0, 0.0, 0.0);
        }
        ItemState pristine = new ItemState(100, armorGrade, Collections.<String>emptyList());
        double bullet = ArmorStats.bulletResist(armorSpec, pristine);
        double baseRupture = baseRuptureForArmor(armorSpec, bullet);
        double rupture = clampPercent(baseRupture + extraRuptureResist);
        double rad = ArmorStats.protection(armorSpec, pristine, HazardType.RADIATION);
        double chem = ArmorStats.protection(armorSpec, pristine, HazardType.CHEMICAL);
        double psi = ArmorStats.protection(armorSpec, pristine, HazardType.PSIONIC);
        double therm = ArmorStats.protection(armorSpec, pristine, HazardType.THERMAL);
        double elec = ArmorStats.protection(armorSpec, pristine, HazardType.ELECTRIC);
        return new DefenseSummary(bullet, rupture, rad, chem, psi, therm, elec);
    }

    /** Базовая защита от разрыва/ближнего боя по классу брони. */
    public static double baseRuptureForArmor(ItemSpec spec, double bulletResist) {
        if (spec == null) {
            return 0.0;
        }
        String cls = spec.getRepairClass();
        if ("armor_heavy".equalsIgnoreCase(cls)) {
            return 35.0;
        }
        if ("armor_medium".equalsIgnoreCase(cls)) {
            return 20.0;
        }
        if ("armor_light".equalsIgnoreCase(cls)) {
            return 10.0;
        }
        return Math.min(35.0, bulletResist * 0.5);
    }

    /** Снижает входящий урон по NPC с учётом его брони и бессмертия. */
    public float reduceDamage(float amount, DamageKind kind, ItemSpec armorSpec) {
        if (amount <= 0.0F || invulnerable) {
            return 0.0F;
        }
        return reduceDamage(amount, kind, computeDefense(armorSpec));
    }

    public static float reduceDamage(float amount, DamageKind kind, DefenseSummary defense) {
        if (amount <= 0.0F || defense == null || kind == null) {
            return Math.max(0.0F, amount);
        }
        double resistPercent;
        switch (kind) {
            case BULLET:
                resistPercent = defense.getBulletResist();
                break;
            case MELEE_RUPTURE:
                resistPercent = defense.getRuptureResist();
                break;
            case RADIATION:
                resistPercent = hazardRatingToPercent(defense.getProtection(HazardType.RADIATION));
                break;
            case CHEMICAL:
                resistPercent = hazardRatingToPercent(defense.getProtection(HazardType.CHEMICAL));
                break;
            case PSIONIC:
                resistPercent = hazardRatingToPercent(defense.getProtection(HazardType.PSIONIC));
                break;
            case THERMAL:
                resistPercent = hazardRatingToPercent(defense.getProtection(HazardType.THERMAL));
                break;
            case ELECTRIC:
                resistPercent = hazardRatingToPercent(defense.getProtection(HazardType.ELECTRIC));
                break;
            case GENERIC:
            default:
                resistPercent = Math.min(50.0, defense.getBulletResist() * 0.5);
                break;
        }
        double factor = 1.0 - clampPercent(resistPercent) / 100.0;
        return (float) Math.max(0.0, amount * factor);
    }

    /** Переводит рейтинг защиты от аномалий/заражений (0..400+) в процент снижения урона (0..90%). */
    public static double hazardRatingToPercent(double rating) {
        if (rating <= 0.0) {
            return 0.0;
        }
        return Math.min(MAX_RESIST_PERCENT, (rating / HAZARD_FULL_RATING) * MAX_RESIST_PERCENT);
    }

    public Builder toBuilder() {
        return new Builder()
                .maxHealth(maxHealth)
                .healthRegen(healthRegen)
                .combatRegen(combatRegen)
                .respawnSeconds(respawnSeconds)
                .respawnMode(respawnMode)
                .deathBodyMode(deathBodyMode)
                .invulnerable(invulnerable)
                .armorItemId(armorItemId)
                .armorGrade(armorGrade)
                .extraRuptureResist(extraRuptureResist);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampPercent(double value) {
        if (Double.isNaN(value) || value < 0.0) {
            return 0.0;
        }
        return Math.min(MAX_RESIST_PERCENT, value);
    }

    public static final class Builder {
        private int maxHealth = DEFAULT_HEALTH;
        private int healthRegen = 1;
        private int combatRegen = 0;
        private int respawnSeconds = DEFAULT_RESPAWN_SECONDS;
        private int respawnMode = RESPAWN_TIMER;
        private int deathBodyMode = BODY_STAY;
        private boolean invulnerable = false;
        private String armorItemId = "";
        private int armorGrade = 0;
        private double extraRuptureResist = 0.0;

        public Builder maxHealth(int v) {
            this.maxHealth = v;
            return this;
        }

        public Builder healthRegen(int v) {
            this.healthRegen = v;
            return this;
        }

        public Builder combatRegen(int v) {
            this.combatRegen = v;
            return this;
        }

        public Builder respawnSeconds(int v) {
            this.respawnSeconds = v;
            return this;
        }

        public Builder respawnMode(int v) {
            this.respawnMode = v;
            return this;
        }

        public Builder deathBodyMode(int v) {
            this.deathBodyMode = v;
            return this;
        }

        public Builder invulnerable(boolean v) {
            this.invulnerable = v;
            return this;
        }

        public Builder armorItemId(String v) {
            this.armorItemId = v == null ? "" : v;
            return this;
        }

        public Builder armorGrade(int v) {
            this.armorGrade = v;
            return this;
        }

        public Builder extraRuptureResist(double v) {
            this.extraRuptureResist = v;
            return this;
        }

        public NpcArmorProfile build() {
            return new NpcArmorProfile(this);
        }
    }
}
