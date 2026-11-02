package ru.despitechernobyl.core.radiation;

/**
 * Термическое заражение (жар: горячие зоны, перегрев): как накопленная доза «перегрева» влияет на игрока. Одно место, где задан баланс:
 * сервер берёт отсюда урон, запрет лечения, выносливость и скорость бега, клиент рисует жаркое марево, тёплый оттенок и красную виньетку.
 * Значения плавные: у порога эффект только начинает проявляться. Пороги из {@link RadiationSettings} (10% / 30% / 60% / 90%).
 *
 * Отличия от остальных заражений:
 *  - тело остывает быстрее (перегрев выводится 0.05 в секунду против 0.03 у остальных): достаточно выйти из зоны и подождать;
 *  - урон сильнее химии и пси, но слабее радиации (ожоги);
 *  - выносливость страдает умеренно: восстановление падает до 45%, запас до 80% (человек быстро устаёт на жаре);
 *  - на экране не «таяние» и не двоение, а жаркое марево: картинка колышется вертикальными волнами снизу вверх, при высоких дозах слепит.
 *
 * Это правила (ядро): без Minecraft.
 */
public final class ThermalEffects {

    /** С какой доли предела игрок погибает: 99.5% (на экране 100%). */
    public static final double FATAL_SHARE = RadiationEffects.FATAL_SHARE;

    /** Скорость набора перегрева в зонах по уровням 1..5 (доза в секунду) и естественное остывание 0.05 в секунду. */
    private static final RadiationSettings DEFAULTS =
            new RadiationSettings(100.0, 0.10, 0.30, 0.60, 0.90, 0.05, new double[] {0.15, 0.5, 1.2, 3.0, 7.0});

    /** Температура воздуха без жара, °C: от неё считается показание в зоне. */
    public static final double AMBIENT_CELSIUS = 25.0;
    /** Во сколько градусов растёт показание с корнем из силы зоны: уровень 1 около 52°C, уровень 5 около 210°C. */
    private static final double CELSIUS_PER_ROOT = 70.0;

    public static final ThermalEffects NONE = new ThermalEffects(1.0, 1.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, false, false, false, false);

    private final double staminaRegen;
    private final double staminaMax;
    private final double sprintSpeed;
    private final double tint;
    private final double vignette;
    private final double haze;
    private final double glare;
    private final double damagePerSecond;
    private final double breath;
    private final boolean fatal;
    private final boolean damageVisible;
    private final boolean regenBlocked;
    private final boolean healingBlocked;

    private ThermalEffects(double staminaRegen, double staminaMax, double sprintSpeed, double tint, double vignette, double haze,
                           double glare, double damagePerSecond, double breath, boolean fatal, boolean damageVisible, boolean regenBlocked,
                           boolean healingBlocked) {
        this.staminaRegen = staminaRegen;
        this.staminaMax = staminaMax;
        this.sprintSpeed = sprintSpeed;
        this.tint = tint;
        this.vignette = vignette;
        this.haze = haze;
        this.glare = glare;
        this.damagePerSecond = damagePerSecond;
        this.breath = breath;
        this.fatal = fatal;
        this.damageVisible = damageVisible;
        this.regenBlocked = regenBlocked;
        this.healingBlocked = healingBlocked;
    }

    /** Настройки дозы перегрева (предел, пороги, скорость набора по уровням зоны, остывание). */
    public static RadiationSettings settings() {
        return DEFAULTS;
    }

    /** Эффекты для дозы {@code dose} (в единицах предела из настроек). */
    public static ThermalEffects at(RadiationSettings settings, double dose) {
        double share = Double.isNaN(dose) ? 0.0 : Math.max(0.0, Math.min(1.0, dose / settings.getMaxDose()));
        double low = settings.getLowAt();
        double medium = settings.getMediumAt();
        double high = settings.getHighAt();
        double lethal = settings.getLethalAt();
        if (share < low) {
            return NONE;
        }
        // выносливость: восстановление падает до 45%, запас до 80% (на жаре устаёшь быстрее)
        double regen = 1.0 - 0.15 * RadiationEffects.ramp(share, low, medium) - 0.20 * RadiationEffects.ramp(share, medium, high)
                - 0.20 * RadiationEffects.ramp(share, high, 1.0);
        double max = 1.0 - 0.20 * RadiationEffects.ramp(share, medium, 1.0);
        double sprint = 1.0 - 0.1 * RadiationEffects.ramp(share, high, 1.0);
        // тёплый оттенок: едва заметный с 10%, дальше всё гуще
        double tint = 0.12 * RadiationEffects.ramp(share, low, medium) + 0.88 * RadiationEffects.ramp(share, medium, 1.0);
        // красноватая виньетка «по мере степени»: растёт на каждом уровне
        double vignette = 0.15 * RadiationEffects.ramp(share, low, medium) + 0.35 * RadiationEffects.ramp(share, medium, high)
                + 0.5 * RadiationEffects.ramp(share, high, 1.0);
        // жаркое марево: вертикальные волны картинки
        double haze = 0.12 * RadiationEffects.ramp(share, low, medium) + 0.48 * RadiationEffects.ramp(share, medium, high)
                + 0.4 * RadiationEffects.ramp(share, high, 1.0);
        // слепящий белый налёт: только на тяжёлых дозах
        double glare = 0.3 * RadiationEffects.ramp(share, medium, high) + 0.7 * RadiationEffects.ramp(share, high, 1.0);
        // медленное «дыхание» оттенка и виньетки: с жёлтого уровня
        double breath = RadiationEffects.ramp(share, medium, 1.0);
        // здоровье в секунду: 10% 0.025, 30% 0.08, 60% 0.25, 90% 0.60, 100% 1.10 (2 единицы это одно сердечко)
        double damage = RadiationEffects.interpolate(share, new double[] {low, medium, high, lethal, 1.0}, new double[] {0.025, 0.08, 0.25, 0.60, 1.10});
        return new ThermalEffects(regen, max, sprint, tint, vignette, haze, glare, damage, breath, share >= FATAL_SHARE, share >= high,
                share >= medium, share >= lethal);
    }

    /**
     * Показание температуры в окне, °C, для силы зоны {@code rawRate} (доза в секунду до защиты): без жара воздух
     * {@value #AMBIENT_CELSIUS}°C, дальше растёт с корнем из силы (центр зоны уровня 1 около 52°C, уровня 5 около 210°C).
     */
    public static double temperatureCelsius(double rawRate) {
        double rate = Double.isNaN(rawRate) ? 0.0 : Math.max(0.0, rawRate);
        return AMBIENT_CELSIUS + CELSIUS_PER_ROOT * Math.sqrt(rate);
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

    /** Сила тёплого (оранжевого) оттенка на экране, 0..1. */
    public double getTint() {
        return tint;
    }

    /** Затемнение по краям экрана (красноватое), 0..1. */
    public double getVignette() {
        return vignette;
    }

    /** Сила жаркого марева (вертикальные волны картинки), 0..1. */
    public double getHaze() {
        return haze;
    }

    /** Сила слепящего налёта (картинка выцветает к белому), 0..1; только с красного уровня заметна. */
    public double getGlare() {
        return glare;
    }

    /** Сила медленного «дыхания» оттенка и виньетки, 0..1 (с жёлтого уровня). */
    public double getBreath() {
        return breath;
    }

    /** Сколько здоровья в секунду отнимает жар (0, пока доза ниже 10%). */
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

    /** Мешает ли жар естественному восстановлению здоровья: да, с жёлтого уровня (30%). */
    public boolean blocksNaturalRegen() {
        return regenBlocked;
    }

    /** Не действуют ли аптечки и бинты: да, на смертельной дозе (с 90%): сначала нужен охлаждающий гель. */
    public boolean blocksHealing() {
        return healingBlocked;
    }
}
