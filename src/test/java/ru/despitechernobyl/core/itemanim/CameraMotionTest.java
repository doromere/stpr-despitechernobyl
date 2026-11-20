package ru.despitechernobyl.core.itemanim;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class CameraMotionTest {

    private static double[] quat(double degrees, double x, double y, double z) {
        double h = Math.toRadians(degrees) / 2;
        double s = Math.sin(h);
        return new double[] {x * s, y * s, z * s, Math.cos(h)};
    }

    @Test
    public void noRotationGivesNothing() {
        CameraMotion.AxisAngle a = CameraMotion.worldRotation(0, 0, 0, 1, 1.0);
        assertEquals(0.0, a.degrees, 0);
    }

    @Test
    public void worldTurnsOppositeToTheCamera() {
        // камера опускает взгляд на 8 градусов (поворот вокруг -X), мир поворачивается обратно
        double[] q = quat(8, -1, 0, 0);
        CameraMotion.AxisAngle a = CameraMotion.worldRotation(q[0], q[1], q[2], q[3], 1.0);
        assertEquals(-8.0, a.degrees, 1e-9);
        assertEquals(-1.0, a.x, 1e-9);
        assertEquals(0.0, a.y, 1e-9);
    }

    @Test
    public void strengthScalesTheAngle() {
        double[] q = quat(8, 0, 1, 0);
        assertEquals(-4.0, CameraMotion.worldRotation(q[0], q[1], q[2], q[3], 0.5).degrees, 1e-9);
        assertEquals(0.0, CameraMotion.worldRotation(q[0], q[1], q[2], q[3], 0.0).degrees, 0);
    }

    @Test
    public void oppositeSignQuaternionIsTheSameRotation() {
        double[] q = quat(5, 0, 0, 1);
        CameraMotion.AxisAngle a = CameraMotion.worldRotation(q[0], q[1], q[2], q[3], 1.0);
        CameraMotion.AxisAngle b = CameraMotion.worldRotation(-q[0], -q[1], -q[2], -q[3], 1.0);
        assertEquals(a.degrees, b.degrees, 1e-9);
        assertEquals(a.z, b.z, 1e-9);
    }
    /** Матрица поворота (по столбцам, как в OpenGL) обратно в кватернион: тот же поворот. */
    @Test
    public void quaternionFromMatrixRoundTrips() {
        double[][] cases = {quat(8, -1, 0, 0), quat(30, 0, 1, 0), quat(170, 0, 0, 1), quat(120, 0.6, 0.0, 0.8)};
        for (double[] q : cases) {
            ru.despitechernobyl.core.pda.RigidTrack t = new ru.despitechernobyl.core.pda.RigidTrack(new float[] {0, 0, 0},
                    new float[] {(float) q[0], (float) q[1], (float) q[2], (float) q[3]}, new float[] {1, 1, 1});
            float[] m = new float[16];
            t.sampleMatrix(0, m);
            double[] r = CameraMotion.quaternion(m);
            double dot = Math.abs(r[0] * q[0] + r[1] * q[1] + r[2] * q[2] + r[3] * q[3]);
            assertEquals(1.0, dot, 1e-5);
        }
    }
}
