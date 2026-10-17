package ru.despitechernobyl.core.pda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RigidTrackTest {

    private static final float S = (float) Math.sqrt(0.5);

    private static float[] transform(float[] m, float x, float y, float z) {
        return new float[]{
                m[0] * x + m[4] * y + m[8] * z + m[12],
                m[1] * x + m[5] * y + m[9] * z + m[13],
                m[2] * x + m[6] * y + m[10] * z + m[14]};
    }

    private RigidTrack two(float[] t0, float[] t1, float[] q0, float[] q1) {
        return new RigidTrack(
                new float[]{t0[0], t0[1], t0[2], t1[0], t1[1], t1[2]},
                new float[]{q0[0], q0[1], q0[2], q0[3], q1[0], q1[1], q1[2], q1[3]},
                new float[]{1, 1, 1, 1, 1, 1});
    }

    @Test
    public void identityTrackGivesIdentityMatrix() {
        RigidTrack track = new RigidTrack(new float[3], new float[]{0, 0, 0, 1}, new float[]{1, 1, 1});
        float[] m = new float[16];
        track.sampleMatrix(0, m);
        float[] expected = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
        for (int i = 0; i < 16; i++) {
            assertEquals(expected[i], m[i], 1e-6);
        }
    }

    @Test
    public void translationIsInterpolatedLinearly() {
        RigidTrack t = two(new float[]{0, 0, 0}, new float[]{2, 4, 6}, new float[]{0, 0, 0, 1}, new float[]{0, 0, 0, 1});
        float[] m = new float[16];
        t.sampleMatrix(0.5, m);
        assertEquals(1f, m[12], 1e-6);
        assertEquals(2f, m[13], 1e-6);
        assertEquals(3f, m[14], 1e-6);
    }

    @Test
    public void rotationMapsPointsCorrectly() {
        // 90 градусов вокруг оси Y: точка (0,0,-1) уходит в (-1,0,0)
        RigidTrack t = new RigidTrack(new float[3], new float[]{0, S, 0, S}, new float[]{1, 1, 1});
        float[] m = new float[16];
        t.sampleMatrix(0, m);
        float[] p = transform(m, 0, 0, -1);
        assertEquals(-1f, p[0], 1e-5);
        assertEquals(0f, p[1], 1e-5);
        assertEquals(0f, p[2], 1e-5);
    }

    @Test
    public void scaleAndTranslationCombine() {
        RigidTrack t = new RigidTrack(new float[]{1, 2, 3}, new float[]{0, 0, 0, 1}, new float[]{2, 2, 2});
        float[] m = new float[16];
        t.sampleMatrix(0, m);
        float[] p = transform(m, 1, 1, 1);
        assertEquals(3f, p[0], 1e-6);
        assertEquals(4f, p[1], 1e-6);
        assertEquals(5f, p[2], 1e-6);
    }

    @Test
    public void quaternionInterpolationTakesShortestPathAndStaysNormalised() {
        // q и -q это один поворот: середина не должна «проворачиваться» через ноль
        RigidTrack t = two(new float[3], new float[3], new float[]{0, 0, 0, 1}, new float[]{0, 0, 0, -1});
        float[] m = new float[16];
        t.sampleMatrix(0.5, m);
        assertEquals(1f, m[0], 1e-5);
        assertEquals(1f, m[5], 1e-5);
        assertEquals(1f, m[10], 1e-5);
    }

    @Test
    public void rotationMidpointIsHalfAngle() {
        // от 0 до 90 градусов вокруг Y: на середине 45 градусов
        RigidTrack t = two(new float[3], new float[3], new float[]{0, 0, 0, 1}, new float[]{0, S, 0, S});
        float[] m = new float[16];
        t.sampleMatrix(0.5, m);
        float[] p = transform(m, 0, 0, -1);
        assertEquals(-Math.sin(Math.PI / 4), p[0], 2e-2);
        assertEquals(-Math.cos(Math.PI / 4), p[2], 2e-2);
    }

    @Test
    public void inverseMatrixUndoesTheMatrixForAnyPose() {
        float qx = 0.2f, qy = -0.5f, qz = 0.3f, qw = 0.78f;
        float len = (float) Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
        RigidTrack t = new RigidTrack(new float[]{1.5f, -2f, 3f}, new float[]{qx / len, qy / len, qz / len, qw / len},
                new float[]{2f, 0.5f, 3f});
        float[] m = new float[16];
        float[] inv = new float[16];
        t.sampleMatrix(0, m);
        t.sampleInverseMatrix(0, inv);
        float[] p = transform(m, 0.7f, -1.1f, 2.3f);
        float[] back = transform(inv, p[0], p[1], p[2]);
        assertEquals(0.7f, back[0], 1e-4);
        assertEquals(-1.1f, back[1], 1e-4);
        assertEquals(2.3f, back[2], 1e-4);
    }

    @Test
    public void cameraInverseMovesCameraToOriginLookingDownMinusZ() {
        // камера в точке (0, 0, 5) без поворота: точка (0, 0, 0) должна оказаться перед ней, на (0, 0, -5)
        RigidTrack cam = new RigidTrack(new float[]{0, 0, 5}, new float[]{0, 0, 0, 1}, new float[]{1, 1, 1});
        float[] inv = new float[16];
        cam.sampleInverseMatrix(0, inv);
        float[] p = transform(inv, 0, 0, 0);
        assertEquals(0f, p[0], 1e-6);
        assertEquals(0f, p[1], 1e-6);
        assertEquals(-5f, p[2], 1e-6);
    }

    @Test
    public void framesOutOfRangeAreClamped() {
        RigidTrack t = two(new float[]{0, 0, 0}, new float[]{5, 0, 0}, new float[]{0, 0, 0, 1}, new float[]{0, 0, 0, 1});
        float[] m = new float[16];
        t.sampleMatrix(-3, m);
        assertEquals(0f, m[12], 1e-6);
        t.sampleMatrix(99, m);
        assertEquals(5f, m[12], 1e-6);
        assertEquals(2, t.frameCount());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMismatchedFrameCounts() {
        new RigidTrack(new float[6], new float[4], new float[3]);
    }

    @Test
    public void partValidatesMesh() {
        RigidTrack track = new RigidTrack(new float[3], new float[]{0, 0, 0, 1}, new float[]{1, 1, 1});
        PdaPart ok = new PdaPart("p", "t", new float[9], new float[9], new float[6], new int[]{0, 1, 2}, track);
        assertTrue(ok.indices.length == 3);
        try {
            new PdaPart("p", "t", new float[9], new float[9], new float[6], new int[]{0, 1, 3}, track);
            throw new AssertionError("index out of range must be rejected");
        } catch (IllegalArgumentException expected) {
            // ожидаемо
        }
    }
}
