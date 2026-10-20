package ru.despitechernobyl.core.radiation;

/**
 * Заражение химией (отравление, токсичные зоны): как накопленная доза яда влияет на игрока. Одно место, где задан баланс:
 * сервер берёт отсюда урон, запрет лечения и скорость бега, клиент рисует зелёную «тающую» картинку и виньетку.
 * Значения плавные: у порога эффект только начинает проявляться. Пороги из {@link RadiationSettings} (10% / 30% / 60% / 90%).
 * Отличия от радиации: здоровье само не восстанавливается только с 30% (а не с 10%), урон слабее, бег замедляется меньше.
 *
 * Это правила (ядро): без Minecraft.
 */
public final class ToxicEffects {

    /** С какой доли предела игрок погибает: 99.5% (на экране 100%). */
    public static final double FATAL_SHARE = RadiationEffects.FATAL_SHARE;

    /** Скорость набора яда в зонах по уровням 1..5 (доза в секунду) и естественное выведение 0.03 в секунду. */
    private static final RadiationSettings DEFAULTS =
            new RadiationSettings(100.0, 0.10, 0.30, 0.60, 0.90, 0.03, new double[] {0.15, 0.5, 1.2, 3.0, 7.0});

    /** Показываемое значение «мг/м³»: сила в зоне (доза в секунду) умножается на это число (уровень 1 в ядре даёт 6, уровень 5 даёт 280). */
    public static final double DISPLAY_FACTOR = 40.0;

    public static final ToxicEffects NONE = new ToxicEffects(1.0, 1.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, false, false, false, false);

    private final double staminaRegen;
    private final double staminaMax;
    private final double sprintSpeed;
    private final double tint;
    private final double vignette;
    private final double melt;
    private final double damagePerSecond;
    private final double breath;
    private final boolean fatal;
    private final boolean damageVisible;
    private final boolean regenBlocked;
    private final boolean healingBlocked;

    private ToxicEffects(double staminaRegen, double staminaMax, double sprintSpeed, double tint, double vignette, double melt,
                         double damagePerSecond, double breath, boolean fatal, boolean damageVisible, boolean regenBlocked,
                         boolean healingBlocked) {
        this.staminaRegen = staminaRegen;
        this.staminaMax = staminaMax;
        this.sprintSpeed = sprintSpeed;
        this.tint = tint;
        this.vignette = vignette;
        this.melt = melt;
        this.damagePerSecond = damagePerSecond;
        this.breath = breath;
        this.fatal = fatal;
        this.damageVisible = damageVisible;
        this.regenBlocked = regenBlocked;
        this.healingBlocked = healingBlocked;
    }

    /** Настройки дозы яда (предел, пороги, скорость набора по уровням зоны, выведение). */
    public static RadiationSettings settings() {
        return DEFAULTS;
    }

    /** Эффекты для дозы {@code dose} (в единицах предела из настроек). */
    public static ToxicEffects at(RadiationSettings settings, double dose) {
        double share = Double.isNaN(dose) ? 0.0 : Math.max(0.0, Math.min(1.0, dose / settings.getMaxDose()));
        double low = settings.getLowAt();
        double medium = settings.getMediumAt();
        double high = settings.getHighAt();
        double lethal = settings.getLethalAt();
        if (share < low) {
            return NONE;
        }
        double regen = 1.0 - 0.2 * RadiationEffects.ramp(share, low, medium) - 0.2 * RadiationEffects.ramp(share, medium, 1.0);
        double max = 1.0 - 0.3 * RadiationEffects.ramp(share, medium, 1.0);
        double sprint = 1.0 - 0.1 * RadiationEffects.ramp(share, high, 1.0);
        // зелёный оттенок: едва заметный с 10%, дальше всё гуще
        double tint = 0.12 * RadiationEffects.ramp(share, low, medium) + 0.88 * RadiationEffects.ramp(share, medium, 1.0);
        // виньетка «по мере степени заражения»: растёт на каждом уровне
        double vignette = 0.15 * RadiationEffects.ramp(share, low, medium) + 0.35 * RadiationEffects.ramp(share, medium, high)
                + 0.5 * RadiationEffects.ramp(share, high, 1.0);
        // «таяние» картинки (плавное колебание полос экрана)
        double melt = 0.1 * RadiationEffects.ramp(share, low, medium) + 0.5 * RadiationEffects.ramp(share, medium, high)
                + 0.4 * RadiationEffects.ramp(share, high, 1.0);
        // медленное «дыхание» оттенка и виньетки: с жёлтого уровня
        double breath = RadiationEffects.ramp(share, medium, 1.0);
        // здоровье в секунду: 10% 0.02, 30% 0.06, 60% 0.20, 90% 0.50, 100% 1.00 (2 единицы это одно сердечко)
        double damage = RadiationEffects.interpolate(share, new double[] {low, medium, high, lethal, 1.0}, new double[] {0.02, 0.06, 0.20, 0.50, 1.00});
        return new ToxicEffects(regen, max, sprint, tint, vignette, melt, damage, breath, share >= FATAL_SHARE, share >= high,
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

    /** Сила зелёного оттенка на экране, 0..1. */
    public double getTint() {
        return tint;
    }

    /** Затемнение по краям экрана (зеленоватое), 0..1. */
    public double getVignette() {
        return vignette;
    }

    /** Сила «таяния» картинки (колебание полос), 0..1. */
    public double getMelt() {
        return melt;
    }

    /** Сила медленного «дыхания» оттенка и виньетки, 0..1 (с жёлтого уровня). */
    public double getBreath() {
        return breath;
    }

    /** Сколько здоровья в секунду отнимает яд (0, пока доза ниже 10%). */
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

    /** Мешает ли яд естественному восстановлению здоровья: да, с жёлтого уровня (30%). */
    public boolean blocksNaturalRegen() {
        return regenBlocked;
    }

    /** Не действуют ли аптечки и бинты: да, на смертельной дозе (с 90%): сначала нужен антидот. */
    public boolean blocksHealing() {
        return healingBlocked;
    }
}
