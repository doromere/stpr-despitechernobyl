package ru.despitechernobyl.core.radiation;

/**
 * Пси-излучение (пси-поля): как накопленная доза влияет на игрока. Одно место, где задан баланс:
 * сервер берёт отсюда урон, запрет лечения, выносливость и скорость бега, клиент рисует фиолетовое «дрожание» и виньетку.
 * Значения плавные: у порога эффект только начинает проявляться. Пороги из {@link RadiationSettings} (10% / 30% / 60% / 90%).
 * Главное отличие: бьёт по выносливости: запас падает до 45%, а восстановление почти пропадает (до 5% от обычного).
 * Здоровье уходит мягко, как у химии. «Рассудок» в окне это 100% минус доза.
 *
 * Это правила (ядро): без Minecraft.
 */
public final class PsiEffects {

    /** С какой доли предела игрок погибает: 99.5% (на экране 100%). */
    public static final double FATAL_SHARE = RadiationEffects.FATAL_SHARE;

    /** Скорость набора дозы в зонах по уровням 1..5 (доза в секунду) и естественное выведение 0.03 в секунду. */
    private static final RadiationSettings DEFAULTS =
            new RadiationSettings(100.0, 0.10, 0.30, 0.60, 0.90, 0.03, new double[] {0.15, 0.5, 1.2, 3.0, 7.0});

    /** Доля обычной выносливости, которая остаётся при дозе 100%: запас падает до 45%. */
    public static final double MIN_STAMINA_MAX = 0.45;

    public static final PsiEffects NONE = new PsiEffects(1.0, 1.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, false, false, false, false);

    private final double staminaRegen;
    private final double staminaMax;
    private final double sprintSpeed;
    private final double tint;
    private final double vignette;
    private final double wobble;
    private final double damagePerSecond;
    private final double breath;
    private final boolean fatal;
    private final boolean damageVisible;
    private final boolean regenBlocked;
    private final boolean healingBlocked;

    private PsiEffects(double staminaRegen, double staminaMax, double sprintSpeed, double tint, double vignette, double wobble,
                         double damagePerSecond, double breath, boolean fatal, boolean damageVisible, boolean regenBlocked,
                         boolean healingBlocked) {
        this.staminaRegen = staminaRegen;
        this.staminaMax = staminaMax;
        this.sprintSpeed = sprintSpeed;
        this.tint = tint;
        this.vignette = vignette;
        this.wobble = wobble;
        this.damagePerSecond = damagePerSecond;
        this.breath = breath;
        this.fatal = fatal;
        this.damageVisible = damageVisible;
        this.regenBlocked = regenBlocked;
        this.healingBlocked = healingBlocked;
    }

    /** Настройки дозы пси-излучения (предел, пороги, скорость набора по уровням зоны, выведение). */
    public static RadiationSettings settings() {
        return DEFAULTS;
    }

    /** Эффекты для дозы {@code dose} (в единицах предела из настроек). */
    public static PsiEffects at(RadiationSettings settings, double dose) {
        double share = Double.isNaN(dose) ? 0.0 : Math.max(0.0, Math.min(1.0, dose / settings.getMaxDose()));
        double low = settings.getLowAt();
        double medium = settings.getMediumAt();
        double high = settings.getHighAt();
        double lethal = settings.getLethalAt();
        if (share < low) {
            return NONE;
        }
        // выносливость: восстановление почти пропадает (до 5%), запас падает до 45% при 100%
        double regen = 1.0 - 0.65 * RadiationEffects.ramp(share, low, medium) - 0.23 * RadiationEffects.ramp(share, medium, high)
                - 0.07 * RadiationEffects.ramp(share, high, 1.0);
        double max = 1.0 - 0.25 * RadiationEffects.ramp(share, low, medium) - 0.15 * RadiationEffects.ramp(share, medium, high)
                - 0.15 * RadiationEffects.ramp(share, high, 1.0);
        double sprint = 1.0 - 0.05 * RadiationEffects.ramp(share, high, 1.0);
        // фиолетовый оттенок: едва заметный с 10%, дальше всё гуще
        double tint = 0.12 * RadiationEffects.ramp(share, low, medium) + 0.88 * RadiationEffects.ramp(share, medium, 1.0);
        // виньетка «по мере степени»: растёт на каждом уровне
        double vignette = 0.15 * RadiationEffects.ramp(share, low, medium) + 0.35 * RadiationEffects.ramp(share, medium, high)
                + 0.5 * RadiationEffects.ramp(share, high, 1.0);
        // «дрожание»: двоение и лёгкая рябь картинки
        double wobble = 0.1 * RadiationEffects.ramp(share, low, medium) + 0.5 * RadiationEffects.ramp(share, medium, high)
                + 0.4 * RadiationEffects.ramp(share, high, 1.0);
        // медленное «дыхание» оттенка и виньетки: с жёлтого уровня
        double breath = RadiationEffects.ramp(share, medium, 1.0);
        // здоровье в секунду: 10% 0.02, 30% 0.06, 60% 0.20, 90% 0.50, 100% 1.00 (2 единицы это одно сердечко)
        double damage = RadiationEffects.interpolate(share, new double[] {low, medium, high, lethal, 1.0}, new double[] {0.02, 0.06, 0.20, 0.50, 1.00});
        return new PsiEffects(regen, max, sprint, tint, vignette, wobble, damage, breath, share >= FATAL_SHARE, share >= high,
                share >= medium, share >= lethal);
    }

    /** Во сколько раз медленнее восстанавливается выносливость (1 = как обычно). */
    public double getStaminaRegenMultiplier() {
        return staminaRegen;
    }

    /** Во сколько раз меньше запас выносливости. */
    public double getStaminaMaxMultiplier() {
        return staminaMax;
    }

    /** Множитель скорости бега (1 = как обычно). */
    public double getSprintSpeedMultiplier() {
        return sprintSpeed;
    }

    /** Сила фиолетового оттенка на экране, 0..1. */
    public double getTint() {
        return tint;
    }

    /** Затемнение по краям экрана (фиолетовое), 0..1. */
    public double getVignette() {
        return vignette;
    }

    /** Сила «дрожания» картинки (двоение и рябь), 0..1. */
    public double getWobble() {
        return wobble;
    }

    /** Сила медленного «дыхания» оттенка и виньетки, 0..1 (с жёлтого уровня). */
    public double getBreath() {
        return breath;
    }

    /** Сколько здоровья в секунду отнимает излучение (0, пока доза ниже 10%). */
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

    /** Мешает ли излучение естественному восстановлению здоровья: да, с жёлтого уровня (30%). */
    public boolean blocksNaturalRegen() {
        return regenBlocked;
    }

    /** Не действуют ли аптечки и бинты: да, на смертельной дозе (с 90%): сначала нужен пси-блокатор. */
    public boolean blocksHealing() {
        return healingBlocked;
    }
}
