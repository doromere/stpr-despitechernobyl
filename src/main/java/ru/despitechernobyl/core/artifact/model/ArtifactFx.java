package ru.despitechernobyl.core.artifact.model;

/**
 * Эффекты вокруг артефакта (делают его красивее): мягкий ореол, свечение на земле, свечение самой модели, прозрачность, искры, электрические дуги.
 * Все размеры в «размерах модели»: 1 это самая большая сторона модели, поэтому эффекты растут и уменьшаются вместе с моделью (параметр
 * {@code scale}). Нулевое значение (размер, число, прозрачность) значит «эффекта нет». Данные лежат в блоке {@code fx} файла модели
 * {@code artifact_models/<имя>.json}: их пишет {@code tools/prepare_artifact_model.py} по готовым наборам ({@code --fx glow} и другие) и их можно править руками.
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactFx {

    public static final ArtifactFx NONE = new Builder().build();

    private final float[] color;
    private final double haloSize;
    private final double haloAlpha;
    private final double haloPulse;
    private final double haloSpeed;
    private final double groundSize;
    private final double groundAlpha;
    private final double emissiveGain;
    private final double emissivePulse;
    private final double emissiveSpeed;
    private final int sparkCount;
    private final double sparkSize;
    private final double sparkRise;
    private final double sparkSpread;
    private final double sparkLife;
    private final int arcCount;
    private final double arcLength;
    private final double arcPeriod;
    private final double arcAlpha;
    private final double opacity;
    private final double opacityPulse;
    private final double opacitySpeed;
    private final boolean additive;

    private ArtifactFx(Builder b) {
        this.color = b.color.clone();
        this.haloSize = Math.max(0.0, b.haloSize);
        this.haloAlpha = clamp01(b.haloAlpha);
        this.haloPulse = clamp01(b.haloPulse);
        this.haloSpeed = Math.max(0.0, b.haloSpeed);
        this.groundSize = Math.max(0.0, b.groundSize);
        this.groundAlpha = clamp01(b.groundAlpha);
        this.emissiveGain = Math.max(0.0, Math.min(3.0, b.emissiveGain));
        this.emissivePulse = clamp01(b.emissivePulse);
        this.emissiveSpeed = Math.max(0.0, b.emissiveSpeed);
        this.sparkCount = Math.max(0, Math.min(MAX_SPARKS, b.sparkCount));
        this.sparkSize = Math.max(0.0, b.sparkSize);
        this.sparkRise = Math.max(0.0, b.sparkRise);
        this.sparkSpread = Math.max(0.0, b.sparkSpread);
        this.sparkLife = Math.max(0.2, b.sparkLife);
        this.arcCount = Math.max(0, Math.min(MAX_ARCS, b.arcCount));
        this.arcLength = Math.max(0.0, b.arcLength);
        this.arcPeriod = Math.max(0.1, b.arcPeriod);
        this.arcAlpha = clamp01(b.arcAlpha);
        this.opacity = b.opacity <= 0.0 ? 1.0 : Math.min(1.0, Math.max(0.05, b.opacity));
        this.opacityPulse = clamp01(b.opacityPulse);
        this.opacitySpeed = Math.max(0.0, b.opacitySpeed);
        this.additive = b.additive;
    }

    /** Больше искр и дуг на один артефакт не рисуется (запас по скорости). */
    public static final int MAX_SPARKS = 40;
    public static final int MAX_ARCS = 8;

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    /** Цвет эффектов: красный, зелёный, синий, 0..1. */
    public float[] getColor() {
        return color.clone();
    }

    public double getHaloSize() {
        return haloSize;
    }

    public double getHaloAlpha() {
        return haloAlpha;
    }

    /** Насколько ореол «дышит», 0..1 (доля яркости). */
    public double getHaloPulse() {
        return haloPulse;
    }

    /** Сколько раз в секунду ореол проходит полный цикл «дыхания». */
    public double getHaloSpeed() {
        return haloSpeed;
    }

    public double getGroundSize() {
        return groundSize;
    }

    public double getGroundAlpha() {
        return groundAlpha;
    }

    /** Сила свечения самой модели: поверх неё ещё раз рисуется её текстура цветом эффектов с добавлением света (0: нет). */
    public double getEmissiveGain() {
        return emissiveGain;
    }

    public double getEmissivePulse() {
        return emissivePulse;
    }

    public double getEmissiveSpeed() {
        return emissiveSpeed;
    }

    public int getSparkCount() {
        return sparkCount;
    }

    public double getSparkSize() {
        return sparkSize;
    }

    /** На сколько размеров модели искра поднимается за свою жизнь. */
    public double getSparkRise() {
        return sparkRise;
    }

    /** Радиус облака, из которого вылетают искры (в размерах модели). */
    public double getSparkSpread() {
        return sparkSpread;
    }

    /** Сколько секунд живёт одна искра. */
    public double getSparkLife() {
        return sparkLife;
    }

    public int getArcCount() {
        return arcCount;
    }

    /** Длина дуги в размерах модели. */
    public double getArcLength() {
        return arcLength;
    }

    /** Как часто одна дуга вспыхивает, секунд между вспышками (в среднем). */
    public double getArcPeriod() {
        return arcPeriod;
    }

    public double getArcAlpha() {
        return arcAlpha;
    }

    /** Прозрачность самой модели: 1 непрозрачная, меньше значит просвечивает. */
    public double getOpacity() {
        return opacity;
    }

    public double getOpacityPulse() {
        return opacityPulse;
    }

    public double getOpacitySpeed() {
        return opacitySpeed;
    }

    /** Рисовать модель «светом» (складывая с фоном): тёмное исчезает, светлое светится. */
    public boolean isAdditive() {
        return additive;
    }

    public boolean hasHalo() {
        return haloSize > 0.0 && haloAlpha > 0.0;
    }

    public boolean hasGround() {
        return groundSize > 0.0 && groundAlpha > 0.0;
    }

    public boolean hasEmissive() {
        return emissiveGain > 0.0;
    }

    public boolean hasSparks() {
        return sparkCount > 0 && sparkSize > 0.0;
    }

    public boolean hasArcs() {
        return arcCount > 0 && arcLength > 0.0 && arcAlpha > 0.0;
    }

    public boolean hasTranslucency() {
        return opacity < 1.0;
    }

    /** Нет ни одного эффекта. */
    public boolean isEmpty() {
        return !hasHalo() && !hasGround() && !hasEmissive() && !hasSparks() && !hasArcs() && !hasTranslucency() && !additive;
    }

    /** Собирает набор эффектов; всё, что не задано, выключено. */
    public static final class Builder {
        float[] color = {0.55F, 0.75F, 1.0F};
        double haloSize;
        double haloAlpha;
        double haloPulse;
        double haloSpeed = 0.5;
        double groundSize;
        double groundAlpha;
        double emissiveGain;
        double emissivePulse;
        double emissiveSpeed = 0.5;
        int sparkCount;
        double sparkSize = 0.05;
        double sparkRise = 0.8;
        double sparkSpread = 0.45;
        double sparkLife = 1.5;
        int arcCount;
        double arcLength = 0.7;
        double arcPeriod = 1.0;
        double arcAlpha = 1.0;
        double opacity = 1.0;
        double opacityPulse;
        double opacitySpeed = 0.4;
        boolean additive;

        public Builder color(float r, float g, float b) {
            this.color = new float[] {clamp(r), clamp(g), clamp(b)};
            return this;
        }

        public Builder halo(double size, double alpha, double pulse, double speed) {
            haloSize = size;
            haloAlpha = alpha;
            haloPulse = pulse;
            haloSpeed = speed;
            return this;
        }

        public Builder ground(double size, double alpha) {
            groundSize = size;
            groundAlpha = alpha;
            return this;
        }

        public Builder emissive(double gain, double pulse, double speed) {
            emissiveGain = gain;
            emissivePulse = pulse;
            emissiveSpeed = speed;
            return this;
        }

        public Builder sparks(int count, double size, double rise, double spread, double life) {
            sparkCount = count;
            sparkSize = size;
            sparkRise = rise;
            sparkSpread = spread;
            sparkLife = life;
            return this;
        }

        public Builder arcs(int count, double length, double period, double alpha) {
            arcCount = count;
            arcLength = length;
            arcPeriod = period;
            arcAlpha = alpha;
            return this;
        }

        public Builder opacity(double value, double pulse, double speed, boolean additiveMode) {
            opacity = value;
            opacityPulse = pulse;
            opacitySpeed = speed;
            additive = additiveMode;
            return this;
        }

        private static float clamp(float v) {
            return Math.max(0.0F, Math.min(1.0F, v));
        }

        public ArtifactFx build() {
            return new ArtifactFx(this);
        }
    }
}
