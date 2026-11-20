package ru.despitechernobyl.core.itemanim;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import ru.despitechernobyl.core.pda.RigidTrack;

public class SkinnedPartTest {

    private static RigidTrack still(float tx, float ty, float tz) {
        return new RigidTrack(new float[] {tx, ty, tz}, new float[] {0, 0, 0, 1}, new float[] {1, 1, 1});
    }

    /** Поворот на 90 градусов вокруг Z. */
    private static RigidTrack turned() {
        float s = (float) Math.sqrt(0.5);
        return new RigidTrack(new float[] {0, 0, 0}, new float[] {0, 0, s, s}, new float[] {1, 1, 1});
    }

    private static SkinnedPart twoVertexPart(RigidTrack a, RigidTrack b, float w0, float w1) {
        return new SkinnedPart("arm", "t00", true, false,
                new float[] {1, 0, 0, 1, 0, 0, 1, 0, 0}, new float[] {1, 0, 0, 1, 0, 0, 1, 0, 0},
                new float[] {0, 0, 0, 0, 0, 0}, new int[] {0, 1, 2},
                new int[] {0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0},
                new float[] {w0, w1, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0},
                new RigidTrack[] {a, b});
    }

    @Test
    public void singleBoneMovesVertexWithIt() {
        SkinnedPart p = twoVertexPart(still(0, 2, 0), still(0, 0, 0), 1, 0);
        float[] pos = new float[9];
        float[] nor = new float[9];
        p.skin(p.jointMatrices(0), pos, nor);
        assertEquals(1f, pos[0], 1e-6);
        assertEquals(2f, pos[1], 1e-6);
        // вершина 2 целиком на второй кости (без сдвига)
        assertEquals(1f, pos[6], 1e-6);
        assertEquals(0f, pos[7], 1e-6);
    }

    @Test
    public void blendedVertexLiesBetweenTwoBones() {
        SkinnedPart p = twoVertexPart(still(0, 0, 0), turned(), 0.5f, 0.5f);
        float[] pos = new float[9];
        float[] nor = new float[9];
        p.skin(p.jointMatrices(0), pos, nor);
        // (1,0,0) без поворота и (0,1,0) после поворота: середина (0.5, 0.5)
        assertEquals(0.5f, pos[0], 1e-6);
        assertEquals(0.5f, pos[1], 1e-6);
        // нормаль смешана и снова единичная
        assertEquals(1.0, Math.sqrt(nor[0] * nor[0] + nor[1] * nor[1] + nor[2] * nor[2]), 1e-5);
        assertEquals(nor[0], nor[1], 1e-6);
    }

    @Test
    public void fullyTurnedVertexAndNormalFollowTheBone() {
        SkinnedPart p = twoVertexPart(still(0, 0, 0), turned(), 0f, 1f);
        float[] pos = new float[9];
        float[] nor = new float[9];
        p.skin(p.jointMatrices(0), pos, nor);
        assertEquals(0f, pos[0], 1e-6);
        assertEquals(1f, pos[1], 1e-6);
        assertEquals(0f, nor[0], 1e-6);
        assertEquals(1f, nor[1], 1e-6);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsJointOutsideTheTracks() {
        new SkinnedPart("bad", "", false, false, new float[] {0, 0, 0}, new float[] {0, 0, 1}, new float[] {0, 0},
                new int[0], new int[] {3, 0, 0, 0}, new float[] {1, 0, 0, 0}, new RigidTrack[] {still(0, 0, 0)});
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsWrongWeightCount() {
        new SkinnedPart("bad", "", false, false, new float[] {0, 0, 0}, new float[] {0, 0, 1}, new float[] {0, 0},
                new int[0], new int[] {0, 0, 0, 0}, new float[] {1, 0}, new RigidTrack[] {still(0, 0, 0)});
    }
}
