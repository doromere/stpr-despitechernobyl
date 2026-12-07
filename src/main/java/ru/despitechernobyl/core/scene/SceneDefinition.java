package ru.despitechernobyl.core.scene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Описание скриптовой сцены (мини-катсцены): режим, кинополосы, плавное затемнение и лента кадров.
 * По решению автора: без пропуска, игрок заморожен и неуязвим, без жестов NPC и без тряски камеры.
 */
public final class SceneDefinition {

    public static final float MAX_FADE_SECONDS = 3.0F;
    public static final float DEFAULT_FADE_SECONDS = 0.45F;
    public static final float DEFAULT_RETURN_SECONDS = 0.65F;

    private final String id;
    private final String title;
    private final SceneMode mode;
    private final boolean letterbox;
    private final float fadeInSeconds;
    private final float fadeOutSeconds;
    private final float returnBlendSeconds;
    private final List<SceneShot> shots;

    private SceneDefinition(Builder b) {
        this.id = b.id == null ? "" : b.id.trim();
        this.title = (b.title == null || b.title.trim().isEmpty()) ? this.id : b.title.trim();
        this.mode = b.mode == null ? SceneMode.FULLSCREEN : b.mode;
        this.letterbox = b.letterbox;
        this.fadeInSeconds = clamp(b.fadeInSeconds, 0.0F, MAX_FADE_SECONDS);
        this.fadeOutSeconds = clamp(b.fadeOutSeconds, 0.0F, MAX_FADE_SECONDS);
        this.returnBlendSeconds = clamp(b.returnBlendSeconds, 0.2F, 2.5F);
        this.shots = Collections.unmodifiableList(new ArrayList<>(b.shots));
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public SceneMode getMode() {
        return mode;
    }

    public boolean isLetterbox() {
        return letterbox;
    }

    public float getFadeInSeconds() {
        return fadeInSeconds;
    }

    public float getFadeOutSeconds() {
        return fadeOutSeconds;
    }

    public float getReturnBlendSeconds() {
        return returnBlendSeconds;
    }

    public List<SceneShot> getShots() {
        return shots;
    }

    /** Суммарная длительность всех кадров (плюс плавный возврат камеры в режиме внутри диалога). */
    public double totalDurationSeconds() {
        double sum = 0.0;
        for (SceneShot s : shots) {
            sum += s.getDurationSeconds();
        }
        if (mode == SceneMode.IN_DIALOG && !shots.isEmpty()) {
            sum += returnBlendSeconds;
        }
        return sum;
    }

    public Builder toBuilder() {
        Builder b = new Builder(id)
                .title(title)
                .mode(mode)
                .letterbox(letterbox)
                .fadeInSeconds(fadeInSeconds)
                .fadeOutSeconds(fadeOutSeconds)
                .returnBlendSeconds(returnBlendSeconds);
        for (SceneShot s : shots) {
            b.addShot(s);
        }
        return b;
    }

    private static float clamp(float v, float min, float max) {
        if (Float.isNaN(v) || Float.isInfinite(v)) {
            return min;
        }
        return Math.max(min, Math.min(max, v));
    }

    public static final class Builder {
        private final String id;
        private String title = "";
        private SceneMode mode = SceneMode.FULLSCREEN;
        private boolean letterbox = true;
        private float fadeInSeconds = DEFAULT_FADE_SECONDS;
        private float fadeOutSeconds = DEFAULT_FADE_SECONDS;
        private float returnBlendSeconds = DEFAULT_RETURN_SECONDS;
        private final List<SceneShot> shots = new ArrayList<>();

        public Builder(String id) {
            this.id = id;
        }

        public Builder title(String v) {
            this.title = v;
            return this;
        }

        public Builder mode(SceneMode v) {
            this.mode = v;
            return this;
        }

        public Builder letterbox(boolean v) {
            this.letterbox = v;
            return this;
        }

        public Builder fadeInSeconds(float v) {
            this.fadeInSeconds = v;
            return this;
        }

        public Builder fadeOutSeconds(float v) {
            this.fadeOutSeconds = v;
            return this;
        }

        public Builder returnBlendSeconds(float v) {
            this.returnBlendSeconds = v;
            return this;
        }

        public Builder addShot(SceneShot shot) {
            if (shot != null) {
                this.shots.add(shot);
            }
            return this;
        }

        public SceneDefinition build() {
            return new SceneDefinition(this);
        }
    }
}
