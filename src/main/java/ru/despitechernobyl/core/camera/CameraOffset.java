package ru.despitechernobyl.core.camera;

/**
 * Поправка к направлению камеры в градусах. Это чисто визуальный сдвиг:
 * реальное направление взгляда игрока (прицел) он не меняет.
 *
 * Знаки: pitch > 0 камера смотрит вниз, yaw > 0 камера поворачивается вправо,
 * roll > 0 голова наклоняется вправо (по часовой стрелке на экране),
 * down > 0 камера опускается вниз на столько блоков.
 */
public final class CameraOffset {

    public static final CameraOffset ZERO = new CameraOffset(0f, 0f, 0f, 0f);

    public final float pitch;
    public final float yaw;
    public final float roll;
    public final float down;

    public CameraOffset(float pitch, float yaw, float roll) {
        this(pitch, yaw, roll, 0f);
    }

    public CameraOffset(float pitch, float yaw, float roll, float down) {
        this.pitch = pitch;
        this.yaw = yaw;
        this.roll = roll;
        this.down = down;
    }

    /** Линейная интерполяция между двумя тиками (t = partialTicks, 0..1). */
    public static CameraOffset lerp(CameraOffset from, CameraOffset to, float t) {
        return new CameraOffset(
                from.pitch + (to.pitch - from.pitch) * t,
                from.yaw + (to.yaw - from.yaw) * t,
                from.roll + (to.roll - from.roll) * t,
                from.down + (to.down - from.down) * t);
    }
}
