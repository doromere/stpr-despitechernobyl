package ru.despitechernobyl.core.npc;

/**
 * Чистая математика камеры для диалога с NPC (без Minecraft):
 * расчёт углов на собеседника, сдвиг взгляда вправо (чтобы NPC стоял в левой трети экрана),
 * плавный зум поля зрения и глубина фокуса для размытия фона.
 */
public final class DialogCameraMath {

    public static final float DEFAULT_TARGET_FOV = 42.0F;
    public static final float DEFAULT_LEFT_FRAME_YAW_DEG = 14.5F;
    public static final float DEFAULT_BLEND_SECONDS = 0.25F;

    public static final class Framing {
        public final float yaw;
        public final float pitch;
        public final float distance;

        public Framing(float yaw, float pitch, float distance) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.distance = distance;
        }
    }

    private DialogCameraMath() {
    }

    /**
     * Считает углы камеры Minecraft (yaw/pitch), при которых точка {@code (tx, ty, tz)} оказывается
     * в левой части экрана (сдвинутой от центра за счёт прибавки {@code yawOffsetDeg} к yaw).
     */
    public static Framing frameLeft(double eyeX, double eyeY, double eyeZ,
                                    double tx, double ty, double tz,
                                    float yawOffsetDeg) {
        double dx = tx - eyeX;
        double dy = ty - eyeY;
        double dz = tz - eyeZ;
        double horiz = Math.hypot(dx, dz);
        double dist = Math.sqrt(horiz * horiz + dy * dy);
        if (horiz < 1e-4) {
            return new Framing(yawOffsetDeg, 0.0F, (float) dist);
        }
        float aimYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float aimPitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
        return new Framing(aimYaw + yawOffsetDeg, clampPitch(aimPitch), (float) dist);
    }

    /** Угол поворота (yaw), чтобы NPC в точке (nx, nz) смотрел прямо на игрока (px, pz). */
    public static float faceYaw(double fromX, double fromZ, double toX, double toZ) {
        double dx = toX - fromX;
        double dz = toZ - fromZ;
        if (Math.hypot(dx, dz) < 1e-4) {
            return 0.0F;
        }
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Плавная S-кривая 0..1 для анимации приближения камеры. */
    public static float smoothstep(float t) {
        float c = Math.max(0.0F, Math.min(1.0F, t));
        return c * c * (3.0F - 2.0F * c);
    }

    /** Кратчайшая угловая интерполяция в градусах с учётом перехода через ±180°. */
    public static float lerpAngle(float fromDeg, float toDeg, float t) {
        float diff = wrapDegrees(toDeg - fromDeg);
        return fromDeg + diff * t;
    }

    public static float wrapDegrees(float deg) {
        float v = deg % 360.0F;
        if (v >= 180.0F) {
            v -= 360.0F;
        }
        if (v < -180.0F) {
            v += 360.0F;
        }
        return v;
    }

    public static float clampPitch(float pitch) {
        return Math.max(-85.0F, Math.min(85.0F, pitch));
    }

    /** Подбирает целевой FOV для зума по дистанции до NPC, чтобы на близком расстоянии собеседника не обрезало. */
    public static float targetFovForDistance(float distance) {
        if (distance <= 1.2F) {
            return 54.0F;
        }
        if (distance >= 2.4F) {
            return DEFAULT_TARGET_FOV;
        }
        float t = (distance - 1.2F) / (2.4F - 1.2F);
        return 54.0F + (DEFAULT_TARGET_FOV - 54.0F) * smoothstep(t);
    }
}
