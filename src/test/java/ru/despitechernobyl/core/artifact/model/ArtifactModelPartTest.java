package ru.despitechernobyl.core.artifact.model;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class ArtifactModelPartTest {

    private static final float[] TRI = {0, 0, 0, 1, 0, 0, 0, 1, 0};
    private static final float[] NRM = {0, 0, 1, 0, 0, 1, 0, 0, 1};
    private static final float[] UV = {0, 0, 1, 0, 0, 1};
    private static final int[] IDX = {0, 1, 2};

    private static float[] translate(float x, float y, float z) {
        return new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1};
    }

    private static float[] concat(float[]... arrays) {
        int n = 0;
        for (float[] a : arrays) {
            n += a.length;
        }
        float[] r = new float[n];
        int at = 0;
        for (float[] a : arrays) {
            System.arraycopy(a, 0, r, at, a.length);
            at += a.length;
        }
        return r;
    }

    private static ArtifactModelPart rigid(float[] mat) {
        return new ArtifactModelPart(0, false, false, TRI, NRM, UV, IDX, mat, 0, null, null, null, 0, null, null);
    }

    @Test
    public void staticPartUsesOneMatrixForEveryFrame() {
        ArtifactModelPart p = rigid(translate(1, 2, 3));
        assertTrue(p.isRigid());
        assertFalse(p.isAnimated());
        assertEquals(0, p.matrixOffset(0));
        assertEquals(0, p.matrixOffset(57));
        float[] out = new float[9];
        p.evaluate(5, out, null);
        assertArrayEquals(new float[] {1, 2, 3, 2, 2, 3, 1, 3, 3}, out, 1e-6f);
    }

    @Test
    public void animatedNodeLoopsOverItsFrames() {
        ArtifactModelPart p = rigid(concat(translate(0, 0, 0), translate(0, 1, 0), translate(0, 2, 0)));
        assertTrue(p.isAnimated());
        assertFalse(p.deformsOverTime());
        float[] out = new float[9];
        p.evaluate(1, out, null);
        assertEquals(1.0f, out[1], 1e-6f);
        p.evaluate(4, out, null); // 4 % 3 = 1
        assertEquals(1.0f, out[1], 1e-6f);
        p.evaluate(-1, out, null); // зациклено и назад: -1 → кадр 2
        assertEquals(2.0f, out[1], 1e-6f);
    }

    @Test
    public void morphAddsWeightedDeltasPerFrame() {
        float[] delta = {0, 0, 0, 2, 0, 0, 0, 0, 0}; // вторая вершина уезжает по X на 2 * вес
        ArtifactModelPart p = new ArtifactModelPart(0, false, false, TRI, NRM, UV, IDX, translate(0, 0, 0), 0, null, null, null,
                1, new float[][] {delta}, new float[] {0.0f, 0.5f, 1.0f});
        assertTrue(p.hasMorph());
        assertTrue(p.deformsOverTime());
        float[] out = new float[9];
        p.evaluate(0, out, null);
        assertEquals(1.0f, out[3], 1e-6f);
        p.evaluate(1, out, null);
        assertEquals(2.0f, out[3], 1e-6f);
        p.evaluate(2, out, null);
        assertEquals(3.0f, out[3], 1e-6f);
    }

    @Test
    public void skinBlendsJointsByWeightAndTurnsNormals() {
        // кость 0 стоит на месте, кость 1 поднята на 2 по Y; у второй вершины веса пополам, у третьей вся кость 1
        int[] ji = {0, 0, 0, 0, 0, 1, 0, 0, 1, 0, 0, 0};
        float[] jw = {1, 0, 0, 0, 0.5f, 0.5f, 0, 0, 1, 0, 0, 0};
        float[] jm = concat(translate(0, 0, 0), translate(0, 2, 0));
        ArtifactModelPart p = new ArtifactModelPart(0, false, false, TRI, NRM, UV, IDX, null, 2, ji, jw, jm, 0, null, null);
        assertTrue(p.isSkinned());
        assertEquals(-1, p.matrixOffset(0));
        float[] pos = new float[9];
        float[] nrm = new float[9];
        p.evaluate(0, pos, nrm);
        assertArrayEquals(new float[] {0, 0, 0}, Arrays.copyOfRange(pos, 0, 3), 1e-6f);
        assertArrayEquals(new float[] {1, 1, 0}, Arrays.copyOfRange(pos, 3, 6), 1e-6f); // (1,0,0) пополам: 0 и 2 → y = 1
        assertArrayEquals(new float[] {0, 3, 0}, Arrays.copyOfRange(pos, 6, 9), 1e-6f);
        assertArrayEquals(new float[] {0, 0, 1}, Arrays.copyOfRange(nrm, 0, 3), 1e-6f);
    }

    @Test
    public void deformReportsWhetherTheNodeMatrixIsAlreadyIncluded() {
        float[] pos = new float[9];
        float[] nrm = new float[9];
        assertFalse(rigid(translate(0, 5, 0)).deform(0, pos, nrm));
        assertArrayEquals(TRI, pos, 1e-6f); // без матрицы узла: она применяется отдельно
        int[] ji = new int[12];
        float[] jw = {1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0};
        ArtifactModelPart skinned = new ArtifactModelPart(0, false, false, TRI, NRM, UV, IDX, null, 1, ji, jw, translate(0, 5, 0), 0, null, null);
        assertTrue(skinned.deform(0, pos, nrm));
        assertEquals(5.0f, pos[1], 1e-6f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void brokenTriangleIndexIsRejected() {
        new ArtifactModelPart(0, false, false, TRI, NRM, UV, new int[] {0, 1, 3}, translate(0, 0, 0), 0, null, null, null, 0, null, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void missingMatrixWithoutSkinIsRejected() {
        new ArtifactModelPart(0, false, false, TRI, NRM, UV, IDX, null, 0, null, null, null, 0, null, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void jointIndexOutOfRangeIsRejected() {
        new ArtifactModelPart(0, false, false, TRI, NRM, UV, IDX, null, 1, new int[] {0, 0, 0, 0, 0, 0, 0, 0, 2, 0, 0, 0},
                new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0}, translate(0, 0, 0), 0, null, null);
    }

    @Test
    public void modelFrameWrapsAndStaticModelStaysAtZero() {
        ArtifactModelPart p = rigid(translate(0, 0, 0));
        ArtifactModelData still = new ArtifactModelData("x", 30, 1, 0.35, 0, 25, true, false, Collections.singletonList("t.png"), Collections.singletonList(p));
        assertEquals(0, still.frameAt(123.4));
        assertFalse(still.isAnimated());
        ArtifactModelData moving = new ArtifactModelData("y", 10, 20, 0.35, 0, 0, true, false, Collections.singletonList("t.png"),
                Collections.singletonList(rigid(concat(translate(0, 0, 0), translate(0, 1, 0)))));
        assertEquals(0, moving.frameAt(0.05));
        assertEquals(5, moving.frameAt(0.5));
        assertEquals(0, moving.frameAt(2.0)); // 20 кадров по 10 к/с: ровно два секунды и снова нулевой
        assertEquals(3, moving.frameAt(2.35));
        assertTrue(moving.isAnimated());
    }

    @Test(expected = IllegalArgumentException.class)
    public void modelNeedsAnExistingTextureNumber() {
        new ArtifactModelData("z", 30, 1, 0.35, 0, 0, true, false, Collections.<String>emptyList(), Collections.singletonList(rigid(translate(0, 0, 0))));
    }
}
