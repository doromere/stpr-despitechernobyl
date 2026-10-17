package ru.despitechernobyl.core.pda;

/**
 * Покадровая анимация жёсткого объекта: положение, поворот (кватернион x, y, z, w) и масштаб на каждом кадре.
 * Между кадрами положение и масштаб смешиваются линейно, поворот по кратчайшему пути (nlerp).
 * Это правила (ядро): без Minecraft.
 */
public final class RigidTrack {

    private final float[] translation; // 3 числа на кадр
    private final float[] rotation;    // 4 числа на кадр
    private final float[] scale;       // 3 числа на кадр
    private final int frames;

    public RigidTrack(float[] translation, float[] rotation, float[] scale) {
        if (translation.length % 3 != 0 || rotation.length % 4 != 0 || scale.length % 3 != 0) {
            throw new IllegalArgumentException("bad track array lengths");
        }
        this.frames = translation.length / 3;
        if (frames < 1 || rotation.length / 4 != frames || scale.length / 3 != frames) {
            throw new IllegalArgumentException("track arrays must have the same non-zero frame count");
        }
        this.translation = translation.clone();
        this.rotation = rotation.clone();
        this.scale = scale.clone();
    }

    public int frameCount() {
        return frames;
    }

    /**
     * Записывает матрицу 4x4 (порядок столбцов, как в OpenGL) положения объекта на кадре {@code frame}
     * (дробный кадр допустим; за пределами берётся ближайший крайний).
     */
    public void sampleMatrix(double frame, float[] out) {
        double f = frame < 0 ? 0 : (frame > frames - 1 ? frames - 1 : frame);
        int i0 = (int) Math.floor(f);
        int i1 = Math.min(i0 + 1, frames - 1);
        float k = (float) (f - i0);

        float tx = lerp(translation[i0 * 3], translation[i1 * 3], k);
        float ty = lerp(translation[i0 * 3 + 1], translation[i1 * 3 + 1], k);
        float tz = lerp(translation[i0 * 3 + 2], translation[i1 * 3 + 2], k);
        float sx = lerp(scale[i0 * 3], scale[i1 * 3], k);
        float sy = lerp(scale[i0 * 3 + 1], scale[i1 * 3 + 1], k);
        float sz = lerp(scale[i0 * 3 + 2], scale[i1 * 3 + 2], k);

        float ax = rotation[i0 * 4], ay = rotation[i0 * 4 + 1], az = rotation[i0 * 4 + 2], aw = rotation[i0 * 4 + 3];
        float bx = rotation[i1 * 4], by = rotation[i1 * 4 + 1], bz = rotation[i1 * 4 + 2], bw = rotation[i1 * 4 + 3];
        if (ax * bx + ay * by + az * bz + aw * bw < 0f) { // кратчайший путь
            bx = -bx;
            by = -by;
            bz = -bz;
            bw = -bw;
        }
        float qx = lerp(ax, bx, k), qy = lerp(ay, by, k), qz = lerp(az, bz, k), qw = lerp(aw, bw, k);
        float len = (float) Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
        if (len < 1e-8f) {
            qx = 0f;
            qy = 0f;
            qz = 0f;
            qw = 1f;
        } else {
            qx /= len;
            qy /= len;
            qz /= len;
            qw /= len;
        }

        // Матрица T * R * S, хранится по столбцам.
        float r00 = 1 - 2 * (qy * qy + qz * qz), r01 = 2 * (qx * qy - qz * qw), r02 = 2 * (qx * qz + qy * qw);
        float r10 = 2 * (qx * qy + qz * qw), r11 = 1 - 2 * (qx * qx + qz * qz), r12 = 2 * (qy * qz - qx * qw);
        float r20 = 2 * (qx * qz - qy * qw), r21 = 2 * (qy * qz + qx * qw), r22 = 1 - 2 * (qx * qx + qy * qy);
        out[0] = r00 * sx;  out[1] = r10 * sx;  out[2] = r20 * sx;  out[3] = 0f;
        out[4] = r01 * sy;  out[5] = r11 * sy;  out[6] = r21 * sy;  out[7] = 0f;
        out[8] = r02 * sz;  out[9] = r12 * sz;  out[10] = r22 * sz; out[11] = 0f;
        out[12] = tx;       out[13] = ty;       out[14] = tz;       out[15] = 1f;
    }

    private static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }
}
