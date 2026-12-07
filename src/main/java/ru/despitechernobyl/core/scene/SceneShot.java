package ru.despitechernobyl.core.scene;

/**
 * Один кадр (шаг) скриптовой сцены: тип, длительность, точка камеры/цели, FOV, субтитр и звук.
 */
public final class SceneShot {

    public static final double MIN_DURATION = 0.3;
    public static final double MAX_DURATION = 30.0;
    public static final double DEFAULT_DURATION = 2.5;
    public static final float MIN_FOV = 25.0F;
    public static final float MAX_FOV = 100.0F;
    public static final float DEFAULT_FOV = 54.0F;

    private final SceneShotType type;
    private final double durationSeconds;
    private final double camX;
    private final double camY;
    private final double camZ;
    private final float camYaw;
    private final float camPitch;
    private final double targetX;
    private final double targetY;
    private final double targetZ;
    private final String targetNpcId;
    private final float fov;
    private final String speaker;
    private final String subtitle;
    private final String soundId;

    private SceneShot(Builder b) {
        this.type = b.type == null ? SceneShotType.LOOK_AT_POINT : b.type;
        this.durationSeconds = clamp(b.durationSeconds, MIN_DURATION, MAX_DURATION);
        this.camX = b.camX;
        this.camY = b.camY;
        this.camZ = b.camZ;
        this.camYaw = b.camYaw;
        this.camPitch = clampPitch(b.camPitch);
        this.targetX = b.targetX;
        this.targetY = b.targetY;
        this.targetZ = b.targetZ;
        this.targetNpcId = norm(b.targetNpcId, 64);
        this.fov = (float) clamp(b.fov, MIN_FOV, MAX_FOV);
        this.speaker = norm(b.speaker, 64);
        this.subtitle = norm(b.subtitle, 240);
        this.soundId = norm(b.soundId, 128);
    }

    public SceneShotType getType() {
        return type;
    }

    public double getDurationSeconds() {
        return durationSeconds;
    }

    public double getCamX() {
        return camX;
    }

    public double getCamY() {
        return camY;
    }

    public double getCamZ() {
        return camZ;
    }

    public float getCamYaw() {
        return camYaw;
    }

    public float getCamPitch() {
        return camPitch;
    }

    public double getTargetX() {
        return targetX;
    }

    public double getTargetY() {
        return targetY;
    }

    public double getTargetZ() {
        return targetZ;
    }

    public String getTargetNpcId() {
        return targetNpcId;
    }

    public float getFov() {
        return fov;
    }

    public String getSpeaker() {
        return speaker;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public String getSoundId() {
        return soundId;
    }

    public Builder toBuilder() {
        return new Builder()
                .type(type)
                .durationSeconds(durationSeconds)
                .camera(camX, camY, camZ, camYaw, camPitch)
                .target(targetX, targetY, targetZ)
                .targetNpcId(targetNpcId)
                .fov(fov)
                .speaker(speaker)
                .subtitle(subtitle)
                .soundId(soundId);
    }

    private static double clamp(double v, double min, double max) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return min;
        }
        return Math.max(min, Math.min(max, v));
    }

    private static float clampPitch(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) {
            return 0.0F;
        }
        return Math.max(-89.0F, Math.min(89.0F, v));
    }

    private static String norm(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    public static final class Builder {
        private SceneShotType type = SceneShotType.LOOK_AT_POINT;
        private double durationSeconds = DEFAULT_DURATION;
        private double camX;
        private double camY = 64.0;
        private double camZ;
        private float camYaw;
        private float camPitch;
        private double targetX;
        private double targetY = 64.0;
        private double targetZ;
        private String targetNpcId = "";
        private float fov = DEFAULT_FOV;
        private String speaker = "";
        private String subtitle = "";
        private String soundId = "";

        public Builder type(SceneShotType v) {
            this.type = v;
            return this;
        }

        public Builder durationSeconds(double v) {
            this.durationSeconds = v;
            return this;
        }

        public Builder camera(double x, double y, double z, float yaw, float pitch) {
            this.camX = x;
            this.camY = y;
            this.camZ = z;
            this.camYaw = yaw;
            this.camPitch = pitch;
            return this;
        }

        public Builder target(double x, double y, double z) {
            this.targetX = x;
            this.targetY = y;
            this.targetZ = z;
            return this;
        }

        public Builder targetNpcId(String v) {
            this.targetNpcId = v;
            return this;
        }

        public Builder fov(float v) {
            this.fov = v;
            return this;
        }

        public Builder speaker(String v) {
            this.speaker = v;
            return this;
        }

        public Builder subtitle(String v) {
            this.subtitle = v;
            return this;
        }

        public Builder soundId(String v) {
            this.soundId = v;
            return this;
        }

        public SceneShot build() {
            return new SceneShot(this);
        }
    }
}
