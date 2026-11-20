package ru.despitechernobyl.core.itemanim;

import ru.despitechernobyl.core.pda.RigidTrack;

/**
 * Сетка со «смешанными» весами (руки: у локтя вершина принадлежит плечу и предплечью сразу), которую каждый кадр сгибаем сами,
 * как в Blender: положение вершины это сумма (вес × матрица кости × исходное положение). Без этого сгиб рвался бы на куски.
 * Это правила (ядро): без Minecraft.
 */
public final class SkinnedPart {

    public final String name;
    public final String texture;
    /** Маленькая пиксельная текстура (кожа Стива): рисовать без сглаживания. */
    public final boolean pixel;
    public final boolean blend;
    public final float[] positions; // x, y, z на вершину, в позе привязки
    public final float[] normals;
    public final float[] uvs;
    public final int[] indices;
    /** По 4 номера костей и 4 веса на вершину (сумма весов 1). */
    public final int[] joints;
    public final float[] weights;
    /** Дорожки костей: матрица «кость на кадре × обратная матрица привязки». */
    public final RigidTrack[] jointTracks;

    public SkinnedPart(String name, String texture, boolean pixel, boolean blend, float[] positions, float[] normals,
                       float[] uvs, int[] indices, int[] joints, float[] weights, RigidTrack[] jointTracks) {
        int vertices = positions.length / 3;
        if (positions.length % 3 != 0 || normals.length != vertices * 3 || uvs.length != vertices * 2
                || indices.length % 3 != 0 || joints.length != vertices * 4 || weights.length != vertices * 4) {
            throw new IllegalArgumentException("inconsistent skinned mesh arrays in part " + name);
        }
        for (int index : indices) {
            if (index < 0 || index >= vertices) {
                throw new IllegalArgumentException("index out of range in part " + name + ": " + index);
            }
        }
        for (int j : joints) {
            if (j < 0 || j >= jointTracks.length) {
                throw new IllegalArgumentException("joint out of range in part " + name + ": " + j);
            }
        }
        this.name = name;
        this.texture = texture;
        this.pixel = pixel;
        this.blend = blend;
        this.positions = positions;
        this.normals = normals;
        this.uvs = uvs;
        this.indices = indices;
        this.joints = joints;
        this.weights = weights;
        this.jointTracks = jointTracks;
    }

    public int vertexCount() {
        return positions.length / 3;
    }

    /** Матрицы костей на кадре (по 16 чисел по столбцам на кость). */
    public float[][] jointMatrices(double frame) {
        float[][] m = new float[jointTracks.length][16];
        for (int j = 0; j < jointTracks.length; j++) {
            jointTracks[j].sampleMatrix(frame, m[j]);
        }
        return m;
    }

    /**
     * Сгибает сетку: записывает положения и нормали вершин на кадре в {@code outPositions} и {@code outNormals}
     * (той же длины, что {@link #positions}). Нормали поворачиваются той же смесью матриц и нормализуются.
     */
    public void skin(float[][] jointMatrices, float[] outPositions, float[] outNormals) {
        int vertices = vertexCount();
        for (int v = 0; v < vertices; v++) {
            float px = positions[v * 3], py = positions[v * 3 + 1], pz = positions[v * 3 + 2];
            float nx = normals[v * 3], ny = normals[v * 3 + 1], nz = normals[v * 3 + 2];
            float ox = 0f, oy = 0f, oz = 0f, mx = 0f, my = 0f, mz = 0f;
            for (int k = 0; k < 4; k++) {
                float w = weights[v * 4 + k];
                if (w <= 0f) {
                    continue;
                }
                float[] m = jointMatrices[joints[v * 4 + k]];
                ox += w * (m[0] * px + m[4] * py + m[8] * pz + m[12]);
                oy += w * (m[1] * px + m[5] * py + m[9] * pz + m[13]);
                oz += w * (m[2] * px + m[6] * py + m[10] * pz + m[14]);
                mx += w * (m[0] * nx + m[4] * ny + m[8] * nz);
                my += w * (m[1] * nx + m[5] * ny + m[9] * nz);
                mz += w * (m[2] * nx + m[6] * ny + m[10] * nz);
            }
            outPositions[v * 3] = ox;
            outPositions[v * 3 + 1] = oy;
            outPositions[v * 3 + 2] = oz;
            float len = (float) Math.sqrt(mx * mx + my * my + mz * mz);
            if (len > 1e-8f) {
                mx /= len;
                my /= len;
                mz /= len;
            }
            outNormals[v * 3] = mx;
            outNormals[v * 3 + 1] = my;
            outNormals[v * 3 + 2] = mz;
        }
    }
}
