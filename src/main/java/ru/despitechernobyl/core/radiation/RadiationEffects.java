package ru.despitechernobyl.core.radiation;

/**
 * Как накопленная доза влияет на самочувствие игрока. Одно место, где задан баланс: сервер берёт отсюда скорость бега
 * (и будет брать выносливость), клиент рисует серый «белый шум», виньетку, затемнение, покачивание и пульс.
 * Все значения плавные: вблизи порога эффект только начинает проявляться, а не включается скачком.
 * Пороги берутся из {@link RadiationSettings} (10% / 30% / 60% / 90% по умолчанию).
 *
 * Это правила (ядро): без Minecraft.
 */
public final class RadiationEffects {

    /** С какой доли предела игрок погибает: 99.5% (на экране это 100%). */
    public static final double FATAL_SHARE = 0.995;

    /** Без последствий: доза нулевая. */
    public static final RadiationEffects NONE = new RadiationEffects(1.0, 1.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, false, false, false, false, 0.0);

    private final double staminaRegen;
    private final double staminaMax;
    private final double sprintSpeed;
    private final double noise;
    private final double sway;
    private final double vignette;
    private final double darkness;
    private final double pulse;
    private final double damagePerSecond;
    private final boolean fatal;
    private final boolean damageVisible;
    private final boolean regenBlocked;
    private final boolean healingBlocked;
    private final double damageTint;

    private RadiationEffects(double staminaRegen, double staminaMax, double sprintSpeed, double noise, double sway,
                             double vignette, double darkness, double pulse, double damagePerSecond, boolean fatal,
                             boolean damageVisible, boolean regenBlocked, boolean healingBlocked, double damageTint) {
        this.staminaRegen = staminaRegen;
        this.staminaMax = staminaMax;
        this.sprintSpeed = sprintSpeed;
        this.noise = noise;
        this.sway = sway;
        this.vignette = vignette;
        this.darkness = darkness;
        this.pulse = pulse;
        this.damagePerSecond = damagePerSecond;
        this.fatal = fatal;
        this.damageVisible = damageVisible;
        this.regenBlocked = regenBlocked;
        this.healingBlocked = healingBlocked;
        this.damageTint = damageTint;
    }

    /** Эффекты для дозы {@code dose} (в тех же единицах, что и предел в настройках). */
    public static RadiationEffects at(RadiationSettings settings, double dose) {
        double share = Double.isNaN(dose) ? 0.0 : Math.max(0.0, Math.min(1.0, dose / settings.getMaxDose()));
        double low = settings.getLowAt();
        double medium = settings.getMediumAt();
        double high = settings.getHighAt();
        double lethal = settings.getLethalAt();
        if (share < low) {
            // ниже 10% самочувствие нормальное; шум начинается только с порога
            return NONE;
        }
        // выносливость: от 10% восстанавливается медленнее (до 0.8 к 30%, до 0.5 к пределу), от 30% ещё и запас меньше (до 0.6)
        double regen = 1.0 - 0.2 * ramp(share, low, medium) - 0.3 * ramp(share, medium, 1.0);
        double max = 1.0 - 0.4 * ramp(share, medium, 1.0);
        // бег: от 60% медленнее (0.9 к 90%, 0.75 к пределу)
        double sprint = 1.0 - 0.1 * ramp(share, high, lethal) - 0.15 * ramp(share, lethal, 1.0);
        // «белый шум» (как у телевизора без сигнала): с 10% едва заметен, к 30% слабый, дальше всё сильнее
        double noise = 0.2 * ramp(share, low, medium) + 0.8 * ramp(share, medium, 1.0);
        double sway = ramp(share, medium, 1.0);
        double vignette = ramp(share, high, 1.0);
        double darkness = ramp(share, lethal, 1.0);
        // пульс начинается сразу с 90% и дальше только усиливается
        double pulse = share < lethal ? 0.0 : 0.5 + 0.5 * ramp(share, lethal, 1.0);
        // здоровье убывает с самых малых доз: зелёный уровень едва заметно, жёлтый потихоньку, красный заметно, смертельный быстро.
        // Узлы: 10% 0.03, 30% 0.10, 60% 0.30, 90% 0.70, 100% 1.20 здоровья в секунду (между ними плавно)
        double damage = interpolate(share, new double[] {low, medium, high, lethal, 1.0}, new double[] {0.03, 0.10, 0.30, 0.70, 1.20});
        boolean fatal = share >= FATAL_SHARE;
        boolean damageVisible = share >= high; // с красного уровня урон «бьёт» (мигание, звук), ниже здоровье уходит тихо
        boolean regenBlocked = true; // с первого уровня заражения здоровье само не восстанавливается
        boolean healingBlocked = share >= lethal; // аптечки и бинты перестают действовать только на смертельной дозе
        double damageTint = ramp(share, high, 1.0); // красная пульсация экрана на красном уровне
        return new RadiationEffects(regen, max, sprint, noise, sway, vignette, darkness, pulse, damage, fatal,
                damageVisible, regenBlocked, healingBlocked, damageTint);
    }

    /** Значение по ломаной линии через узлы (xs возрастают); за краями берётся крайнее значение. */
    static double interpolate(double x, double[] xs, double[] ys) {
        if (x <= xs[0]) {
            return ys[0];
        }
        for (int i = 1; i < xs.length; i++) {
            if (x <= xs[i]) {
                double t = (x - xs[i - 1]) / (xs[i] - xs[i - 1]);
                return ys[i - 1] + (ys[i] - ys[i - 1]) * t;
            }
        }
        return ys[ys.length - 1];
    }

    /** Плавный переход 0..1 между {@code from} и {@code to} (гладкая ступенька). */
    static double ramp(double x, double from, double to) {
        if (!(to > from)) {
            return x >= to ? 1.0 : 0.0;
        }
        double t = Math.max(0.0, Math.min(1.0, (x - from) / (to - from)));
        return t * t * (3.0 - 2.0 * t);
    }

    /** Во сколько раз медленнее восстанавливается выносливость (1 = как обычно). Пока нет системы выносливости, не используется. */
    public double getStaminaRegenMultiplier() {
        return staminaRegen;
    }

    /** Во сколько раз меньше запас выносливости. Пока нет системы выносливости, не используется. */
    public double getStaminaMaxMultiplier() {
        return staminaMax;
    }

    /** Множитель скорости бега (1 = как обычно). Ходьбу не меняет. */
    public double getSprintSpeedMultiplier() {
        return sprintSpeed;
    }

    /** Сила серого анимированного «белого шума» поверх картинки, 0..1 (с порога лёгкой болезни он уже едва заметен). */
    public double getNoise() {
        return noise;
    }

    /** Сила покачивания картинки («плывёт»), 0..1. */
    public double getSway() {
        return sway;
    }

    /** Затемнение по краям экрана, 0..1. */
    public double getVignette() {
        return vignette;
    }

    /** Общее потемнение экрана, 0..1. */
    public double getDarkness() {
        return darkness;
    }

    /** Сила пульса 0..1 (0: пульса нет, он появляется с 0.5 на пороге смертельной дозы). */
    public double getPulse() {
        return pulse;
    }

    /**
     * Сколько здоровья в секунду отнимает доза (0, пока она ниже 10%). Здоровье в единицах Minecraft: 2 единицы это одно сердечко.
     * От 0.03 в секунду на зелёном уровне (около 1 единицы за полминуты) до 1.2 у предела.
     */
    public double getDamagePerSecond() {
        return damagePerSecond;
    }

    /** Заметен ли урон: с красного уровня он «бьёт» (мигание, звук), ниже здоровье уходит тихо. */
    public boolean isDamageVisible() {
        return damageVisible;
    }

    /** Доза дошла до предела (от 99.5%, на экране 100%): игрок погибает. */
    public boolean isFatal() {
        return fatal;
    }

    /** Мешает ли заражение естественному восстановлению здоровья: да, с первого уровня (10%). */
    public boolean blocksNaturalRegen() {
        return regenBlocked;
    }

    /** Не действуют ли аптечки и бинты: да, на смертельной дозе (с 90%): сначала нужен антирад. */
    public boolean blocksHealing() {
        return healingBlocked;
    }

    /** Сила красной пульсации экрана, 0..1 (с красного уровня). */
    public double getDamageTint() {
        return damageTint;
    }

    /** Ударов в минуту: 70 на пороге, до 125 на пределе. */
    public double getPulseBpm() {
        return pulse <= 0.0 ? 0.0 : 70.0 + 55.0 * (pulse - 0.5) / 0.5;
    }

    /**
     * Форма удара сердца внутри одного периода: {@code phase} 0..1 от начала удара. Два толчка («тук-тук») с затуханием,
     * значение 0..1. По ней пульсируют виньетка и затемнение, и в этот же момент звучит удар.
     */
    public static double pulseEnvelope(double phase) {
        double p = phase - Math.floor(phase);
        double first = Math.exp(-p * 14.0);
        double q = p - 0.28;
        double second = q < 0.0 ? 0.0 : 0.65 * Math.exp(-q * 14.0);
        return Math.min(1.0, first + second);
    }
}
