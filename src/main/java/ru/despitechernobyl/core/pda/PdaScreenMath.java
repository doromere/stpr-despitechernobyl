package ru.despitechernobyl.core.pda;

/**
 * Точный 3D-рейкаст курсора мыши в плоскость 3D-экрана ПДА.
 * Преобразует нормализованные координаты курсора экрана (NDC) и параметры перспективы
 * в координаты клика (u, v) в [0..1]×[0..1] (u: слева направо, v: сверху вниз — как в 2D UI).
 * Это правила (ядро): без Minecraft и OpenGL.
 */
public final class PdaScreenMath {

    public static final class Hit {
        public final boolean inside;
        /** Горизонталь на экране ПДА [0..1], 0 = левый край, 1 = правый. */
        public final float u;
        /** Вертикаль на экране ПДА [0..1], 0 = верхний край, 1 = нижний (как в 2D UI). */
        public final float v;

        public Hit(boolean inside, float u, float v) {
            this.inside = inside;
            this.u = u;
            this.v = v;
        }
    }

    public static final Hit MISS = new Hit(false, -1.0F, -1.0F);

    private PdaScreenMath() {
    }

    /**
     * Умножает 4 локальных угла экрана (12 float: TL, TR, BR, BL) на column-major матрицу 4×4
     * и записывает их положения в системе координат камеры в {@code outCamCorners12}.
     */
    public static void transformCorners(float[] mat16, float[] localCorners12, float[] outCamCorners12) {
        for (int i = 0; i < 4; i++) {
            int o = i * 3;
            float x = localCorners12[o];
            float y = localCorners12[o + 1];
            float z = localCorners12[o + 2];
            outCamCorners12[o] = mat16[0] * x + mat16[4] * y + mat16[8] * z + mat16[12];
            outCamCorners12[o + 1] = mat16[1] * x + mat16[5] * y + mat16[9] * z + mat16[13];
            outCamCorners12[o + 2] = mat16[2] * x + mat16[6] * y + mat16[10] * z + mat16[14];
        }
    }

    /**
     * Перемножает две column-major матрицы 4×4: {@code out = a * b}.
     */
    public static void mulMat4(float[] a, float[] b, float[] out) {
        for (int col = 0; col < 4; col++) {
            float b0 = b[col * 4];
            float b1 = b[col * 4 + 1];
            float b2 = b[col * 4 + 2];
            float b3 = b[col * 4 + 3];
            out[col * 4] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3;
            out[col * 4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3;
            out[col * 4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3;
            out[col * 4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3;
        }
    }

    /**
     * Смешивает две column-major аффинные матрицы поэлементно (достаточно для короткого 80 мс кроссфейда).
     */
    public static void lerpMat4(float[] a, float[] b, float t, float[] out) {
        float it = 1.0F - t;
        for (int i = 0; i < 16; i++) {
            out[i] = a[i] * it + b[i] * t;
        }
    }

    /**
     * Пересечение луча курсора (ndcX, ndcY ∈ [-1..+1]) с 4-угольником экрана ПДА в camera-space.
     *
     * @param ndcX        -1 слева .. +1 справа
     * @param ndcY        -1 снизу .. +1 сверху
     * @param fovYDeg     вертикальное поле зрения перспективы (градусы)
     * @param aspect      отношение ширины экрана к высоте
     * @param shiftX      проекционный сдвиг X (как в GlStateManager.translate(shiftX, shiftY, 0))
     * @param shiftY      проекционный сдвиг Y
     * @param camCorners  12 float в camera-space: [TLx,TLy,TLz, TRx,TRy,TRz, BRx,BRy,BRz, BLx,BLy,BLz]
     */
    public static Hit raycast(double ndcX, double ndcY, double fovYDeg, double aspect,
                              double shiftX, double shiftY, float[] camCorners) {
        if (camCorners == null || camCorners.length < 12 || fovYDeg <= 1.0 || aspect <= 0.01) {
            return MISS;
        }
        double tanHalf = Math.tan(Math.toRadians(fovYDeg * 0.5));
        double rx = (ndcX - shiftX) * aspect * tanHalf;
        double ry = (ndcY - shiftY) * tanHalf;
        double rz = -1.0;

        // Углы экрана в camera-space
        double tlx = camCorners[0], tly = camCorners[1], tlz = camCorners[2];
        double trx = camCorners[3], try_ = camCorners[4], trz = camCorners[5];
        double blx = camCorners[9], bly = camCorners[10], blz = camCorners[11];

        // Базис плоскости экрана от левого верхнего угла: eu = TR - TL, ev = BL - TL
        double eux = trx - tlx, euy = try_ - tly, euz = trz - tlz;
        double evx = blx - tlx, evy = bly - tly, evz = blz - tlz;

        // Нормаль плоскости n = eu x ev
        double nx = euy * evz - euz * evy;
        double ny = euz * evx - eux * evz;
        double nz = eux * evy - euy * evx;

        double denom = nx * rx + ny * ry + nz * rz;
        if (Math.abs(denom) < 1e-8) {
            return MISS;
        }
        double t = (nx * tlx + ny * tly + nz * tlz) / denom;
        if (t <= 0.0) {
            return MISS;
        }

        // Точка пересечения P = t * ray, смещение d = P - TL
        double dx = t * rx - tlx;
        double dy = t * ry - tly;
        double dz = t * rz - tlz;

        // Решаем 2×2 систему Грама: u*(eu·eu) + v*(eu·ev) = d·eu; u*(eu·ev) + v*(ev·ev) = d·ev
        double a00 = eux * eux + euy * euy + euz * euz;
        double a01 = eux * evx + euy * evy + euz * evz;
        double a11 = evx * evx + evy * evy + evz * evz;
        double det = a00 * a11 - a01 * a01;
        if (Math.abs(det) < 1e-10) {
            return MISS;
        }
        double b0 = dx * eux + dy * euy + dz * euz;
        double b1 = dx * evx + dy * evy + dz * evz;
        double u = (b0 * a11 - b1 * a01) / det;
        double v = (a00 * b1 - a01 * b0) / det;

        boolean inside = u >= 0.0 && u <= 1.0 && v >= 0.0 && v <= 1.0;
        return new Hit(inside, (float) u, (float) v);
    }
}
