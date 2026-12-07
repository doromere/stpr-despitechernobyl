package ru.despitechernobyl.core.pda;

/**
 * Процедурная инерция рук с ПДА в стиле Gunslinger (см. docs/43-animation-study-gunslinger.md):
 * отставание при повороте мыши, крен при стрейфе (±2°), мягкое покачивание при ходьбе,
 * двухфазный импульс приземления и лёгкий толчок при получении урона.
 * В режиме зума автоматически гасится на 92%, чтобы текст на экране не дрожал.
 * Это правила (ядро): без Minecraft и OpenGL.
 */
public final class PdaInertia {

    private double yawLag;
    private double pitchLag;
    private double strafeRoll;
    private double strafeShiftX;
    private double forwardShiftZ;

    private double walkPhase;
    private double walkAmount;

    private double landOffset;
    private double landVelocity;

    private double damageKick;
    private double damageVelocity;

    private boolean wasOnGround = true;

    public void reset() {
        yawLag = 0.0;
        pitchLag = 0.0;
        strafeRoll = 0.0;
        strafeShiftX = 0.0;
        forwardShiftZ = 0.0;
        walkPhase = 0.0;
        walkAmount = 0.0;
        landOffset = 0.0;
        landVelocity = 0.0;
        damageKick = 0.0;
        damageVelocity = 0.0;
        wasOnGround = true;
    }

    /** Лёгкий толчок рук при получении урона (ПДА не убирается). */
    public void triggerDamageImpulse() {
        damageVelocity -= 0.16;
    }

    /**
     * Обновляет инерцию на шаг {@code dt} (секунды).
     *
     * @param deltaYawDeg   поворот головы по горизонтали за кадр (градусы)
     * @param deltaPitchDeg поворот головы по вертикали за кадр (градусы)
     * @param strafe        движение боком (-1..+1, положительно вправо)
     * @param forward       движение вперёд/назад (-1..+1)
     * @param horizSpeed    горизонтальная скорость игрока (блоков/тик, ~0.22 при ходьбе)
     * @param verticalVel   вертикальная скорость (блоков/тик)
     * @param onGround      стоит ли игрок на земле
     * @param sprinting     бежит ли игрок
     */
    public void update(double dt, double deltaYawDeg, double deltaPitchDeg,
                       double strafe, double forward, double horizSpeed,
                       double verticalVel, boolean onGround, boolean sprinting) {
        if (dt <= 0.0) {
            return;
        }
        double clampedDt = Math.min(0.05, dt);

        // 1. Отставание от поворота мыши (inertion_speed = 10/с, max offset ~0.03 м)
        double lookDecay = Math.exp(-10.0 * clampedDt);
        yawLag = clamp(yawLag * lookDecay - deltaYawDeg * 0.0018, -0.032, 0.032);
        pitchLag = clamp(pitchLag * lookDecay - deltaPitchDeg * 0.0016, -0.028, 0.028);

        // 2. Стрейф: крен ±2° и сдвиг ±0.01 м (как в pda_show.ltx)
        double moveAlpha = 1.0 - Math.exp(-9.0 * clampedDt);
        double targetRoll = clamp(-strafe, -1.0, 1.0) * 2.0; // градусы
        double targetStrafeX = clamp(-strafe, -1.0, 1.0) * 0.010;
        double targetFwdZ = clamp(forward, -1.0, 1.0) * 0.008;
        strafeRoll += (targetRoll - strafeRoll) * moveAlpha;
        strafeShiftX += (targetStrafeX - strafeShiftX) * moveAlpha;
        forwardShiftZ += (targetFwdZ - forwardShiftZ) * moveAlpha;

        // 3. Покачивание при ходьбе / беге
        double targetWalk = onGround ? clamp(horizSpeed / 0.22, 0.0, sprinting ? 1.45 : 1.0) : 0.0;
        walkAmount += (targetWalk - walkAmount) * (1.0 - Math.exp(-8.0 * clampedDt));
        if (walkAmount > 0.01) {
            double freq = sprinting ? 11.5 : 8.2;
            walkPhase = (walkPhase + clampedDt * freq) % (Math.PI * 2.0);
        }

        // 4. Прыжок / падение / двухфазное приземление (пружина с затуханием)
        if (!wasOnGround && onGround) {
            double impact = clamp(-verticalVel * 0.35, 0.04, 0.22);
            landVelocity -= impact * 2.4;
        } else if (wasOnGround && !onGround && verticalVel > 0.15) {
            landVelocity += 0.10;
        }
        wasOnGround = onGround;

        double airOffset = onGround ? 0.0 : clamp(-verticalVel * 0.03, -0.022, 0.022);
        double springK = 85.0;
        double damping = 12.5;
        double acc = -springK * (landOffset - airOffset) - damping * landVelocity;
        landVelocity += acc * clampedDt;
        landOffset = clamp(landOffset + landVelocity * clampedDt, -0.045, 0.035);

        // 5. Импульс урона
        double dmgAcc = -110.0 * damageKick - 14.0 * damageVelocity;
        damageVelocity += dmgAcc * clampedDt;
        damageKick = clamp(damageKick + damageVelocity * clampedDt, -0.035, 0.025);
    }

    /** Итоговый сдвиг по X в camera-space (метры). */
    public double offsetX(double zoomBlend, double scale) {
        double att = attenuation(zoomBlend) * scale;
        double bobX = Math.sin(walkPhase) * 0.0065 * walkAmount;
        return (yawLag + strafeShiftX + bobX) * att;
    }

    /** Итоговый сдвиг по Y в camera-space (метры). */
    public double offsetY(double zoomBlend, double scale) {
        double att = attenuation(zoomBlend) * scale;
        double bobY = -Math.abs(Math.cos(walkPhase)) * 0.0055 * walkAmount;
        return (pitchLag + bobY + landOffset + damageKick) * att;
    }

    /** Итоговый сдвиг по Z в camera-space (метры). */
    public double offsetZ(double zoomBlend, double scale) {
        double att = attenuation(zoomBlend) * scale;
        return forwardShiftZ * att;
    }

    /** Крен (roll) вокруг оси Z (градусы). */
    public double rollDeg(double zoomBlend, double scale) {
        double att = attenuation(zoomBlend) * scale;
        double bobRoll = Math.sin(walkPhase) * 0.45 * walkAmount;
        return (strafeRoll + bobRoll + yawLag * 25.0 + damageKick * 90.0) * att;
    }

    /** Тангаж (pitch) вокруг оси X (градусы). */
    public double pitchDeg(double zoomBlend, double scale) {
        double att = attenuation(zoomBlend) * scale;
        return (pitchLag * 45.0 + landOffset * 55.0 + damageKick * 80.0) * att;
    }

    /** Рыскание (yaw) вокруг оси Y (градусы). */
    public double yawDeg(double zoomBlend, double scale) {
        double att = attenuation(zoomBlend) * scale;
        return (-yawLag * 50.0) * att;
    }

    /**
     * Записывает матрицу 4×4 (column-major OpenGL) смещения и поворота инерции.
     */
    public void writeMatrix(double zoomBlend, double scale, float[] out) {
        double tx = offsetX(zoomBlend, scale);
        double ty = offsetY(zoomBlend, scale);
        double tz = offsetZ(zoomBlend, scale);
        double rx = Math.toRadians(pitchDeg(zoomBlend, scale));
        double ry = Math.toRadians(yawDeg(zoomBlend, scale));
        double rz = Math.toRadians(rollDeg(zoomBlend, scale));

        double cx = Math.cos(rx), sx = Math.sin(rx);
        double cy = Math.cos(ry), sy = Math.sin(ry);
        double cz = Math.cos(rz), sz = Math.sin(rz);

        // R = Rz * Ry * Rx
        double r00 = cz * cy;
        double r01 = cz * sy * sx - sz * cx;
        double r02 = cz * sy * cx + sz * sx;
        double r10 = sz * cy;
        double r11 = sz * sy * sx + cz * cx;
        double r12 = sz * sy * cx - cz * sx;
        double r20 = -sy;
        double r21 = cy * sx;
        double r22 = cy * cx;

        out[0] = (float) r00;  out[1] = (float) r10;  out[2] = (float) r20;  out[3] = 0f;
        out[4] = (float) r01;  out[5] = (float) r11;  out[6] = (float) r21;  out[7] = 0f;
        out[8] = (float) r02;  out[9] = (float) r12;  out[10] = (float) r22; out[11] = 0f;
        out[12] = (float) tx;  out[13] = (float) ty;  out[14] = (float) tz;  out[15] = 1f;
    }

    private static double attenuation(double zoomBlend) {
        double z = clamp(zoomBlend, 0.0, 1.0);
        return 1.0 - 0.92 * z;
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
