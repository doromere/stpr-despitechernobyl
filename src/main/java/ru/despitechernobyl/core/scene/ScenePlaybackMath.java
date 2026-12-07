package ru.despitechernobyl.core.scene;

import java.util.List;

/**
 * Чистая математика проигрывания скриптовых сцен (без Minecraft):
 * расчёт активного кадра, плавного smoothstep, углов наведения камеры, затемнения и кинополос.
 */
public final class ScenePlaybackMath {

    public static final class Sample {
        public final int shotIndex;
        public final float shotProgress;
        public final boolean returning;
        public final float returnProgress;
        public final float fadeAlpha;
        public final float letterboxFactor;
        public final boolean finished;

        public Sample(int shotIndex, float shotProgress, boolean returning, float returnProgress,
                      float fadeAlpha, float letterboxFactor, boolean finished) {
            this.shotIndex = shotIndex;
            this.shotProgress = shotProgress;
            this.returning = returning;
            this.returnProgress = returnProgress;
            this.fadeAlpha = fadeAlpha;
            this.letterboxFactor = letterboxFactor;
            this.finished = finished;
        }
    }

    private ScenePlaybackMath() {
    }

    public static float clamp01(double v) {
        if (v <= 0.0 || Double.isNaN(v)) {
            return 0.0F;
        }
        return v >= 1.0 ? 1.0F : (float) v;
    }

    public static float smoothstep(float t) {
        float x = clamp01(t);
        return x * x * (3.0F - 2.0F * x);
    }

    public static double lerp(double a, double b, float t) {
        return a + (b - a) * t;
    }

    public static float lerpFloat(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** Интерполяция углов по кратчайшей дуге в градусах. */
    public static float lerpAngle(float fromDeg, float toDeg, float t) {
        float diff = ((toDeg - fromDeg) % 360.0F + 540.0F) % 360.0F - 180.0F;
        return fromDeg + diff * t;
    }

    /** Угол yaw в системе Minecraft для взгляда из (fx, fz) в точку (tx, tz). */
    public static float lookAtYaw(double fx, double fz, double tx, double tz) {
        double dx = tx - fx;
        double dz = tz - fz;
        return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
    }

    /** Угол pitch в системе Minecraft для взгляда из (fx, fy, fz) в (tx, ty, tz). */
    public static float lookAtPitch(double fx, double fy, double fz, double tx, double ty, double tz) {
        double dx = tx - fx;
        double dy = ty - fy;
        double dz = tz - fz;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.max(1.0e-5, horiz))));
        return Math.max(-89.0F, Math.min(89.0F, pitch));
    }

    /** Рассчитывает состояние проигрывания сцены в момент времени {@code elapsedSeconds}. */
    public static Sample sample(SceneDefinition scene, double elapsedSeconds) {
        if (scene == null || scene.getShots().isEmpty()) {
            return new Sample(-1, 1.0F, false, 1.0F, 0.0F, 0.0F, true);
        }
        double total = scene.totalDurationSeconds();
        if (elapsedSeconds >= total) {
            return new Sample(scene.getShots().size() - 1, 1.0F, false, 1.0F, 0.0F, 0.0F, true);
        }
        double t = Math.max(0.0, elapsedSeconds);

        // Плавное затемнение (fade in в начале, fade out в конце)
        float fade = 0.0F;
        if (scene.getFadeInSeconds() > 0.01F && t < scene.getFadeInSeconds()) {
            fade = Math.max(fade, 1.0F - smoothstep((float) (t / scene.getFadeInSeconds())));
        }
        if (scene.getFadeOutSeconds() > 0.01F && (total - t) < scene.getFadeOutSeconds()) {
            fade = Math.max(fade, 1.0F - smoothstep((float) ((total - t) / scene.getFadeOutSeconds())));
        }

        // Кинополосы для полноэкранного режима
        float bars = 0.0F;
        if (scene.getMode() == SceneMode.FULLSCREEN && scene.isLetterbox()) {
            double ramp = Math.min(0.45, total * 0.25);
            if (ramp > 0.01) {
                float in = smoothstep((float) (t / ramp));
                float out = smoothstep((float) ((total - t) / ramp));
                bars = Math.min(in, out);
            } else {
                bars = 1.0F;
            }
        }

        List<SceneShot> shots = scene.getShots();
        double acc = 0.0;
        for (int i = 0; i < shots.size(); i++) {
            double dur = shots.get(i).getDurationSeconds();
            if (t < acc + dur) {
                float local = clamp01((t - acc) / dur);
                return new Sample(i, local, false, 0.0F, fade, bars, false);
            }
            acc += dur;
        }

        // Фаза плавного возврата в режиме IN_DIALOG
        double rem = Math.max(0.0, t - acc);
        float ret = clamp01(rem / Math.max(0.05, scene.getReturnBlendSeconds()));
        return new Sample(shots.size() - 1, 1.0F, true, ret, fade, bars, false);
    }
}
