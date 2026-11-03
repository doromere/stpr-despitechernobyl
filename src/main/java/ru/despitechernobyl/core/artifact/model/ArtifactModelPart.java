package ru.despitechernobyl.core.artifact.model;

/**
 * Одна часть 3D-модели артефакта (один материал): вершины, нормали, развёртка, треугольники и (по желанию) данные анимации, запечённые
 * инструментом {@code tools/prepare_artifact_model.py}: покадровая матрица узла, или матрицы костей и веса вершин (скелет), или смещения
 * форм-ключей с их весами по кадрам. Здесь только расчёт положения вершин в нужном кадре, без Minecraft и OpenGL (проверяется тестами).
 * Матрицы лежат по столбцам, как в OpenGL: по 16 чисел на кадр. Если в массиве один кадр, то часть не меняется со временем.
 */
public final class ArtifactModelPart {

    private final int texture;
    private final boolean blend;
    private final boolean doubleSided;
    private final float[] pos;
    private final float[] nrm;
    private final float[] uv;
    private final int[] idx;
    /** Матрицы узла по кадрам (16 на кадр) или null, если есть скелет. */
    private final float[] mat;
    private final int joints;
    private final int[] jointIndex;
    private final float[] jointWeight;
    private final float[] jointMatrix;
    private final int targets;
    private final float[][] deltas;
    private final float[] morphWeights;

    public ArtifactModelPart(int texture, boolean blend, boolean doubleSided, float[] pos, float[] nrm, float[] uv, int[] idx, float[] mat,
                             int joints, int[] jointIndex, float[] jointWeight, float[] jointMatrix,
                             int targets, float[][] deltas, float[] morphWeights) {
        int n = pos.length / 3;
        if (pos.length % 3 != 0 || nrm.length != pos.length || uv.length != n * 2 || idx.length % 3 != 0) {
            throw new IllegalArgumentException("bad mesh array sizes");
        }
        for (int i : idx) {
            if (i < 0 || i >= n) {
                throw new IllegalArgumentException("triangle index out of range: " + i);
            }
        }
        boolean skinned = joints > 0;
        if (skinned) {
            if (jointIndex == null || jointWeight == null || jointMatrix == null || jointIndex.length != n * 4 || jointWeight.length != n * 4
                    || jointMatrix.length == 0 || jointMatrix.length % (joints * 16) != 0) {
                throw new IllegalArgumentException("bad skin arrays");
            }
            for (int j : jointIndex) {
                if (j < 0 || j >= joints) {
                    throw new IllegalArgumentException("joint index out of range: " + j);
                }
            }
        } else if (mat == null || mat.length == 0 || mat.length % 16 != 0) {
            throw new IllegalArgumentException("bad matrix array");
        }
        if (targets > 0) {
            if (deltas == null || deltas.length != targets || morphWeights == null || morphWeights.length == 0 || morphWeights.length % targets != 0) {
                throw new IllegalArgumentException("bad morph arrays");
            }
            for (float[] d : deltas) {
                if (d.length != pos.length) {
                    throw new IllegalArgumentException("bad morph delta size");
                }
            }
        }
        this.texture = texture;
        this.blend = blend;
        this.doubleSided = doubleSided;
        this.pos = pos;
        this.nrm = nrm;
        this.uv = uv;
        this.idx = idx;
        this.mat = skinned ? null : mat;
        this.joints = joints;
        this.jointIndex = jointIndex;
        this.jointWeight = jointWeight;
        this.jointMatrix = jointMatrix;
        this.targets = targets;
        this.deltas = deltas;
        this.morphWeights = morphWeights;
    }

    public int getTexture() {
        return texture;
    }

    public boolean isBlend() {
        return blend;
    }

    public boolean isDoubleSided() {
        return doubleSided;
    }

    public int vertexCount() {
        return pos.length / 3;
    }

    public int triangleCount() {
        return idx.length / 3;
    }

    public float[] basePositions() {
        return pos;
    }

    public float[] baseNormals() {
        return nrm;
    }

    public float[] uvs() {
        return uv;
    }

    public int[] indices() {
        return idx;
    }

    public boolean isSkinned() {
        return joints > 0;
    }

    public boolean hasMorph() {
        return targets > 0;
    }

    /** Меняется ли форма части со временем (скелет или формы-ключи с несколькими кадрами): тогда вершины считаются на процессоре каждый кадр. */
    public boolean deformsOverTime() {
        return (isSkinned() && jointMatrix.length > joints * 16) || (hasMorph() && morphWeights.length > targets);
    }

    /** Без скелета и без форм-ключей: форма неизменна, меняется только матрица узла (если она анимирована). */
    public boolean isRigid() {
        return !isSkinned() && !hasMorph();
    }

    /** Меняется ли что-нибудь со временем. */
    public boolean isAnimated() {
        return deformsOverTime() || (mat != null && mat.length > 16);
    }

    private static int slot(int frame, int count) {
        return count <= 1 ? 0 : Math.floorMod(frame, count);
    }

    /** Смещение (в числах) матрицы узла этого кадра внутри {@link #matrices()}; -1, если у части скелет. */
    public int matrixOffset(int frame) {
        return mat == null ? -1 : slot(frame, mat.length / 16) * 16;
    }

    public float[] matrices() {
        return mat;
    }

    /**
     * Положения вершин до матрицы узла: основа плюс формы-ключи этого кадра (без скелета). Для части со скелетом это положения в «позе
     * покоя» плюс формы-ключи. Записывает {@code 3 * vertexCount()} чисел в {@code out}.
     */
    public void localPositions(int frame, float[] out) {
        System.arraycopy(pos, 0, out, 0, pos.length);
        if (targets > 0) {
            int w0 = slot(frame, morphWeights.length / targets) * targets;
            for (int t = 0; t < targets; t++) {
                float w = morphWeights[w0 + t];
                if (w == 0.0f) {
                    continue;
                }
                float[] d = deltas[t];
                for (int i = 0; i < out.length; i++) {
                    out[i] += d[i] * w;
                }
            }
        }
    }

    /**
     * Итоговые положения и нормали вершин в нормализованном пространстве модели (самая большая сторона 1, по центру, низ на нуле) в этом кадре.
     * {@code outNormals} может быть null, если нормали не нужны.
     */
    public void evaluate(int frame, float[] outPositions, float[] outNormals) {
        localPositions(frame, outPositions);
        int n = vertexCount();
        if (isSkinned()) {
            int count = jointMatrix.length / (joints * 16);
            int base = slot(frame, count) * joints * 16;
            float[] local = outPositions.clone();
            for (int v = 0; v < n; v++) {
                float x = local[v * 3];
                float y = local[v * 3 + 1];
                float z = local[v * 3 + 2];
                float nx = nrm[v * 3];
                float ny = nrm[v * 3 + 1];
                float nz = nrm[v * 3 + 2];
                float sx = 0, sy = 0, sz = 0, tx = 0, ty = 0, tz = 0;
                for (int k = 0; k < 4; k++) {
                    float w = jointWeight[v * 4 + k];
                    if (w == 0.0f) {
                        continue;
                    }
                    int o = base + jointIndex[v * 4 + k] * 16;
                    sx += w * (jointMatrix[o] * x + jointMatrix[o + 4] * y + jointMatrix[o + 8] * z + jointMatrix[o + 12]);
                    sy += w * (jointMatrix[o + 1] * x + jointMatrix[o + 5] * y + jointMatrix[o + 9] * z + jointMatrix[o + 13]);
                    sz += w * (jointMatrix[o + 2] * x + jointMatrix[o + 6] * y + jointMatrix[o + 10] * z + jointMatrix[o + 14]);
                    tx += w * (jointMatrix[o] * nx + jointMatrix[o + 4] * ny + jointMatrix[o + 8] * nz);
                    ty += w * (jointMatrix[o + 1] * nx + jointMatrix[o + 5] * ny + jointMatrix[o + 9] * nz);
                    tz += w * (jointMatrix[o + 2] * nx + jointMatrix[o + 6] * ny + jointMatrix[o + 10] * nz);
                }
                outPositions[v * 3] = sx;
                outPositions[v * 3 + 1] = sy;
                outPositions[v * 3 + 2] = sz;
                if (outNormals != null) {
                    normalize(outNormals, v * 3, tx, ty, tz);
                }
            }
            return;
        }
        int o = matrixOffset(frame);
        for (int v = 0; v < n; v++) {
            float x = outPositions[v * 3];
            float y = outPositions[v * 3 + 1];
            float z = outPositions[v * 3 + 2];
            outPositions[v * 3] = mat[o] * x + mat[o + 4] * y + mat[o + 8] * z + mat[o + 12];
            outPositions[v * 3 + 1] = mat[o + 1] * x + mat[o + 5] * y + mat[o + 9] * z + mat[o + 13];
            outPositions[v * 3 + 2] = mat[o + 2] * x + mat[o + 6] * y + mat[o + 10] * z + mat[o + 14];
            if (outNormals != null) {
                float nx = nrm[v * 3];
                float ny = nrm[v * 3 + 1];
                float nz = nrm[v * 3 + 2];
                normalize(outNormals, v * 3, mat[o] * nx + mat[o + 4] * ny + mat[o + 8] * nz, mat[o + 1] * nx + mat[o + 5] * ny + mat[o + 9] * nz,
                        mat[o + 2] * nx + mat[o + 6] * ny + mat[o + 10] * nz);
            }
        }
    }

    /**
     * Положения и нормали для рисования, когда матрица узла применяется отдельно (через OpenGL): основа плюс формы-ключи; при скелете сразу
     * итог (матрицы костей уже включают всё). Возвращает true, если матрицу узла после этого применять не надо (скелет).
     */
    public boolean deform(int frame, float[] outPositions, float[] outNormals) {
        if (isSkinned()) {
            evaluate(frame, outPositions, outNormals);
            return true;
        }
        localPositions(frame, outPositions);
        if (outNormals != null) {
            System.arraycopy(nrm, 0, outNormals, 0, nrm.length);
        }
        return false;
    }

    private static void normalize(float[] out, int at, float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l < 1.0e-8f) {
            out[at] = 0.0f;
            out[at + 1] = 1.0f;
            out[at + 2] = 0.0f;
        } else {
            out[at] = x / l;
            out[at + 1] = y / l;
            out[at + 2] = z / l;
        }
    }
}
