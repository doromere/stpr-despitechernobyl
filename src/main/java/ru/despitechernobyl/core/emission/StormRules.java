package ru.despitechernobyl.core.emission;

/**
 * Числа бури выброса для вида на экране: насколько всё краснеет, густеет туман и темнеет, как часто бьют молнии, как «дышит» небо, как выглядит
 * одна вспышка во времени. Чем выше стадия, тем страшнее: туман гуще и темнее, молнии чаще, дыхание неба быстрее. Всё без Minecraft, с тестами
 * ({@code StormRulesTest}); рисует это клиент ({@code mc/client/emission/EmissionStorm}, {@code EmissionSkyDome}, {@code EmissionEffects}).
 */
public final class StormRules {

    private StormRules() {
    }

    private static double clamp01(double x) {
        return Math.max(0.0, Math.min(1.0, x));
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Сила бури 0..1 по этапу: покой 0, предупреждение 1 едва заметно, предупреждение 2 заметно, дальше растёт со стадией. */
    public static double intensity(EmissionPhase phase, int stage) {
        switch (phase) {
            case WARNING_1:
                return 0.10;
            case WARNING_2:
                return 0.45;
            case WAVE:
                return stage <= 1 ? 0.70 : stage == 2 ? 0.85 : 1.0;
            default:
                return 0.0;
        }
    }

    /** Через сколько секунд бьёт следующая молния: {минимум, максимум}; {-1, -1}: молний нет. */
    public static double[] strikeDelayRange(EmissionPhase phase, int stage) {
        switch (phase) {
            case WARNING_2:
                return new double[] {6.0, 12.0};
            case WAVE:
                return stage <= 1 ? new double[] {3.0, 7.0} : stage == 2 ? new double[] {2.0, 5.0} : new double[] {1.0, 3.0};
            default:
                return new double[] {-1.0, -1.0};
        }
    }

    /** Сколько молний в одном ударе: {минимум, максимум}. */
    public static int[] boltsPerStrike(EmissionPhase phase, int stage) {
        if (phase == EmissionPhase.WAVE) {
            return stage <= 1 ? new int[] {1, 1} : stage == 2 ? new int[] {1, 2} : new int[] {2, 3};
        }
        return new int[] {1, 1};
    }

    /** Сколько молний сразу при ударе выброса (залп): 3, 4 и 5 по стадиям. */
    public static int burstBolts(int stage) {
        return 2 + Math.max(1, Math.min(3, stage));
    }

    /** Через сколько секунд после вспышки слышен гром (чем дальше молния, тем позже): случайно от 0.3 до 2.8. */
    public static double thunderDelay(double random01) {
        return 0.3 + 2.5 * clamp01(random01);
    }

    /** Громкость грома 0..1: ближе (меньше задержка) громче; залп громче одиночной молнии. */
    public static double thunderVolume(double delaySeconds, boolean burst) {
        double near = 1.0 - clamp01((delaySeconds - 0.3) / 2.5);
        return clamp01((0.35 + 0.45 * near) * (burst ? 1.0 : 0.8));
    }

    /** Блеск одной молнии в момент {@code t} секунд от начала: резкая вспышка, провал, вторая вспышка и затухание (всего около 0.6 с). */
    public static double strikeBrightness(double t) {
        if (t < 0.0 || t > LIFE_SECONDS) {
            return 0.0;
        }
        if (t < 0.05) {
            return 1.0;
        }
        if (t < 0.10) {
            return lerp(1.0, 0.18, (t - 0.05) / 0.05);
        }
        if (t < 0.14) {
            return lerp(0.18, 0.95, (t - 0.10) / 0.04);
        }
        double fade = (t - 0.14) / (LIFE_SECONDS - 0.14);
        return 0.95 * (1.0 - fade) * (1.0 - fade);
    }

    /**
     * Через сколько секунд после предыдущей вспыхивает следующий «очаг» света внутри туч (без ветвистой молнии, просто туча подсвечивается
     * изнутри): {min, max}; чем сильнее буря, тем чаще. При очень слабой буре (меньше 0.2) их нет: {-1, -1}.
     */
    public static double[] sheetDelayRange(double intensity) {
        if (Double.isNaN(intensity) || intensity < 0.2) {
            return new double[] {-1.0, -1.0};
        }
        double k = Math.min(1.0, intensity);
        return new double[] {lerp(2.2, 0.5, k), lerp(5.0, 1.6, k)};
    }

    /** Сколько живёт одна молния, секунд. */
    public static final double LIFE_SECONDS = 0.62;

    /**
     * Затемнение после вспышки (мир на миг становится темнее обычного): сразу после вспышки 0, на 0.3 с самое тёмное, к 0.9 с проходит.
     * Это страшнее ровного света: глаза «привыкают» и мир проваливается во тьму.
     */
    public static double blackout(double sinceStrike) {
        if (sinceStrike < 0.25 || sinceStrike > 1.2) {
            return 0.0;
        }
        double x = (sinceStrike - 0.25) / 0.95;
        return Math.sin(Math.PI * Math.pow(x, 0.6));
    }

    /** Период «дыхания» неба, секунды: чем выше стадия, тем чаще и тревожнее. */
    public static double breathPeriod(EmissionPhase phase, int stage) {
        if (phase == EmissionPhase.WAVE) {
            return stage <= 1 ? 7.0 : stage == 2 ? 5.5 : 4.0;
        }
        return 9.0;
    }

    /** Дыхание неба 0..1 в момент {@code seconds}: плавно туда и обратно. */
    public static double breath(double seconds, double period) {
        return 0.5 - 0.5 * Math.cos(2.0 * Math.PI * seconds / Math.max(0.5, period));
    }

    /**
     * Во сколько раз туман ближе обычного (где туман полностью закрывает вид): 1 в покое, 0.81 в предупреждении 2, 0.64 / 0.51 / 0.38 по
     * стадиям. На дальности прорисовки 192 блока на третьей стадии видно примерно на 73 блока.
     */
    public static double fogEndScale(double intensity) {
        double i = clamp01(intensity);
        return 1.0 - 0.62 * Math.pow(i, 1.5);
    }

    /** Где туман начинается, в долях от его конца: сначала далеко (0.5), на третьей стадии почти вплотную (0.1). */
    public static double fogStartScale(double intensity) {
        return 0.5 - 0.4 * clamp01(intensity);
    }

    /** Цвет тумана (красный, зелёный, синий 0..1): янтарно-красный в предупреждении, к третьей стадии тёмно-кровавый. */
    public static double[] fogColor(double intensity) {
        double t = clamp01((intensity - 0.45) / 0.55);
        return new double[] {lerp(0.62, 0.40, t), lerp(0.20, 0.045, t), lerp(0.07, 0.03, t)};
    }

    /** Во сколько раз мир умножается по каналам (красный, зелёный, синий): синий и зелёный уходят, мир краснеет. */
    public static double[] gradeMultiply(double intensity) {
        double i = clamp01(intensity);
        return new double[] {1.0, 1.0 - 0.45 * i, 1.0 - 0.68 * i};
    }

    /**
     * Цвет мира во время вспышки молнии: молния освещает всё белым светом, красный налёт на миг бледнеет, потом возвращается. Без этого
     * красное умножение перекрашивало бы белые молнии в оранжевые. {@code flash} 0..1 (блеск молний), при 1 налёт ослабевает на 90%.
     */
    public static double[] gradeMultiply(double intensity, double flash) {
        double[] g = gradeMultiply(intensity);
        double lift = GRADE_LIFT * clamp01(flash);
        for (int i = 0; i < g.length; i++) {
            g[i] += (1.0 - g[i]) * lift;
        }
        return g;
    }

    /** Насколько вспышка осветляет цвет мира (доля от красного налёта). */
    private static final double GRADE_LIFT = 0.9;

    /** Прозрачность тёмно-красной вуали на весь экран. */
    public static double veilAlpha(double intensity) {
        return 0.05 + 0.20 * clamp01(intensity);
    }

    /** Прозрачность виньетки (тёмные углы), 0..1: края сжимаются с силой бури. */
    public static double vignetteAlpha(double intensity, double breath) {
        double i = clamp01(intensity);
        return clamp01(i * (0.40 + 0.25 * breath));
    }
}
