package ru.despitechernobyl.mc.client.pda;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import ru.despitechernobyl.core.pda.PdaClipId;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;

/**
 * Многоклиповая 60 FPS модель 3D-ПДА (pda_v2.json из tools/prepare_pda.py):
 * - жёсткие части (корпус ПДА + 6 отдельных кнопок — рисуются быстрыми display list);
 * - скиновые части (руки со сгибами в локтях — пересчитываются каждый кадр);
 * - живой 3D-экран (4 вершины с выровненными UV для FBO и 4 локальных угла для 3D-рейкаста мыши);
 * - 10 клипов анимации (дорожки для всех частей, костей, экрана и камеры).
 */
public final class PdaV2Model {

    public static final class RigidMesh {
        public final PdaPart mesh;
        public final boolean pixel;
        public final boolean blend;

        public RigidMesh(PdaPart mesh, boolean pixel, boolean blend) {
            this.mesh = mesh;
            this.pixel = pixel;
            this.blend = blend;
        }
    }

    public static final class SkinnedMesh {
        public final String name;
        public final String texture;
        public final boolean pixel;
        public final boolean blend;
        public final float[] positions;
        public final float[] normals;
        public final float[] uvs;
        public final int[] indices;
        public final int[] joints;
        public final float[] weights;
        public final int jointCount;

        public SkinnedMesh(String name, String texture, boolean pixel, boolean blend,
                           float[] positions, float[] normals, float[] uvs, int[] indices,
                           int[] joints, float[] weights, int jointCount) {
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
            this.jointCount = jointCount;
        }

        public int vertexCount() {
            return positions.length / 3;
        }

        /** Сгибает вершины и нормали по текущим матрицам костей. */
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

    public static final class ScreenMesh {
        public final String name;
        public final float[] positions;
        public final float[] normals;
        public final float[] uvs;
        public final int[] indices;
        /** 12 float: локальные координаты 4 углов [TL, TR, BR, BL]. */
        public final float[] corners;

        public ScreenMesh(String name, float[] positions, float[] normals, float[] uvs, int[] indices, float[] corners) {
            this.name = name;
            this.positions = positions;
            this.normals = normals;
            this.uvs = uvs;
            this.indices = indices;
            this.corners = corners;
        }
    }

    public static final class ClipData {
        public final int frames;
        public final RigidTrack[] rigidTracks;
        public final RigidTrack[][] skinnedJointTracks;
        public final RigidTrack screenTrack;
        public final RigidTrack cameraMotion;

        public ClipData(int frames, RigidTrack[] rigidTracks, RigidTrack[][] skinnedJointTracks,
                        RigidTrack screenTrack, RigidTrack cameraMotion) {
            this.frames = frames;
            this.rigidTracks = rigidTracks;
            this.skinnedJointTracks = skinnedJointTracks;
            this.screenTrack = screenTrack;
            this.cameraMotion = cameraMotion;
        }
    }

    public final double fps;
    public final double fovY;
    public final String textureDir;
    public final List<RigidMesh> rigidParts;
    public final List<SkinnedMesh> skinnedParts;
    public final ScreenMesh screen;
    public final EnumMap<PdaClipId, ClipData> clips;

    public PdaV2Model(double fps, double fovY, String textureDir,
                      List<RigidMesh> rigidParts, List<SkinnedMesh> skinnedParts,
                      ScreenMesh screen, EnumMap<PdaClipId, ClipData> clips) {
        this.fps = fps;
        this.fovY = fovY;
        this.textureDir = textureDir;
        this.rigidParts = rigidParts;
        this.skinnedParts = skinnedParts;
        this.screen = screen;
        this.clips = clips;
    }

    public ClipData clip(PdaClipId id) {
        ClipData c = clips.get(id);
        return c != null ? c : clips.get(PdaClipId.IDLE);
    }

    public Map<PdaClipId, Integer> frameCounts() {
        EnumMap<PdaClipId, Integer> map = new EnumMap<>(PdaClipId.class);
        for (Map.Entry<PdaClipId, ClipData> e : clips.entrySet()) {
            map.put(e.getKey(), e.getValue().frames);
        }
        return map;
    }
}
