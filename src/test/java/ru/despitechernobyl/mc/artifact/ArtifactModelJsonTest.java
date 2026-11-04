package ru.despitechernobyl.mc.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.junit.Test;
import ru.despitechernobyl.core.artifact.model.ArtifactFx;
import ru.despitechernobyl.core.artifact.model.ArtifactModelData;
import ru.despitechernobyl.core.artifact.model.ArtifactModelPart;
import ru.despitechernobyl.mc.artifact.model.ArtifactModelJson;

/**
 * Образец модели (куб с анимацией узла, столбик со скелетом, коробка с формой-ключом) сделан {@code tools/prepare_artifact_model.py} из синтетического
 * .glb. Тест читает его и сверяет положения вершин в нескольких кадрах с расчётом по формулам: то есть проверяет и формат файла, и расчёт позы.
 */
public class ArtifactModelJsonTest {

    private static ArtifactModelData sample() throws IOException {
        try (InputStream in = ArtifactModelJsonTest.class.getResourceAsStream("/artifact_model_sample/probe.json")) {
            assertNotNull(in);
            return ArtifactModelJson.parse(in);
        }
    }

    private static final float[][] CUBE = {{-0.5f, -0.5f, -0.5f}, {0.5f, -0.5f, -0.5f}, {0.5f, 0.5f, -0.5f}, {-0.5f, 0.5f, -0.5f},
            {-0.5f, -0.5f, 0.5f}, {0.5f, -0.5f, 0.5f}, {0.5f, 0.5f, 0.5f}, {-0.5f, 0.5f, 0.5f}};

    /** Нормализация из инструмента для этого образца: размах 3.8, центр по X −0.1, низ по Y −0.5. */
    private static float[] norm(double x, double y, double z) {
        double s = 1.0 / 3.8;
        return new float[] {(float) ((x + 0.1) * s), (float) ((y + 0.5) * s), (float) (z * s)};
    }

    private static void assertClose(float[] expected, float[] got, int at, String what) {
        for (int i = 0; i < 3; i++) {
            assertEquals(what + " [" + i + "]", expected[i], got[at * 3 + i], 3e-4f);
        }
    }

    @Test
    public void headerAndPartsAreRead() throws IOException {
        ArtifactModelData m = sample();
        assertEquals("zz_probe", m.getName());
        assertEquals(60, m.getFrames());
        assertEquals(30.0, m.getFps(), 1e-9);
        assertEquals(0.35, m.getScale(), 1e-9);
        assertEquals(0.0, m.getSpin(), 1e-9); // анимированная модель по умолчанию не вращается
        assertTrue(m.isBob());
        assertFalse(m.isGlow());
        assertEquals(3, m.getParts().size());
        assertEquals(1, m.getTextures().size());
        assertEquals("artifact_models/zz_probe_0.png", m.getTextures().get(0));
        assertTrue(m.isAnimated());
        assertEquals(40, m.triangleCount());
        assertFalse(m.getParts().get(0).isSkinned());
        assertTrue(m.getParts().get(1).isSkinned());
        assertTrue(m.getParts().get(2).hasMorph());
    }

    @Test
    public void nodeAnimationMatchesTheFormula() throws IOException {
        ArtifactModelPart cube = sample().getParts().get(0);
        float[] out = new float[cube.vertexCount() * 3];
        int[] frames = {0, 15, 30, 45};
        int[] angle = {0, 90, 180, 270};
        double[] bob = {0.0, 0.2, 0.0, 0.2};
        for (int f = 0; f < frames.length; f++) {
            cube.evaluate(frames[f], out, null);
            double a = Math.toRadians(angle[f]);
            for (int v = 0; v < 8; v++) {
                double x = CUBE[v][0] * Math.cos(a) + CUBE[v][2] * Math.sin(a);
                double z = -CUBE[v][0] * Math.sin(a) + CUBE[v][2] * Math.cos(a);
                assertClose(norm(x - 1.5, CUBE[v][1] + bob[f], z), out, v, "cube frame " + frames[f] + " vertex " + v);
            }
        }
    }

    @Test
    public void skeletonAnimationMatchesTheFormula() throws IOException {
        ArtifactModelPart column = sample().getParts().get(1);
        float[] out = new float[column.vertexCount() * 3];
        float[] nrm = new float[out.length];
        int[] frames = {0, 15, 30, 45};
        double[] degrees = {0, 30, 0, -30};
        double[][] ring = {{0.2, 0.2}, {-0.2, 0.2}, {-0.2, -0.2}, {0.2, -0.2}};
        for (int f = 0; f < frames.length; f++) {
            column.evaluate(frames[f], out, nrm);
            double a = Math.toRadians(degrees[f]);
            for (int r = 0; r < 3; r++) {
                for (int k = 0; k < 4; k++) {
                    double x = ring[k][0];
                    double y = r;
                    double z = ring[k][1];
                    // кость 2 качается вокруг оси Z в точке (0, 1, 0)
                    double rx = x * Math.cos(a) - (y - 1.0) * Math.sin(a);
                    double ry = x * Math.sin(a) + (y - 1.0) * Math.cos(a) + 1.0;
                    double ex = r == 0 ? x : r == 2 ? rx : 0.5 * x + 0.5 * rx;
                    double ey = r == 0 ? y : r == 2 ? ry : 0.5 * y + 0.5 * ry;
                    assertClose(norm(ex, ey, z), out, r * 4 + k, "column frame " + frames[f] + " ring " + r);
                }
            }
            for (int v = 0; v < column.vertexCount(); v++) {
                float len = (float) Math.sqrt(nrm[v * 3] * nrm[v * 3] + nrm[v * 3 + 1] * nrm[v * 3 + 1] + nrm[v * 3 + 2] * nrm[v * 3 + 2]);
                assertEquals("normals stay unit length", 1.0f, len, 1e-4f);
            }
        }
    }

    @Test
    public void shapeKeyAnimationMatchesTheFormula() throws IOException {
        ArtifactModelPart box = sample().getParts().get(2);
        float[] out = new float[box.vertexCount() * 3];
        int[] frames = {0, 15, 30, 45};
        double[] weight = {0.0, 0.5, 1.0, 0.5};
        for (int f = 0; f < frames.length; f++) {
            box.evaluate(frames[f], out, null);
            for (int v = 0; v < 8; v++) {
                double x = CUBE[v][0] * 0.6 * (1.0 + weight[f]);
                assertClose(norm(x + 1.5, CUBE[v][1] * 0.6 + 0.5, CUBE[v][2] * 0.6), out, v, "box frame " + frames[f] + " vertex " + v);
            }
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void foreignJsonIsRejectedWithAnUnderstandableError() throws IOException {
        ArtifactModelJson.parse(new ByteArrayInputStream("{\"hello\": 1}".getBytes("UTF-8")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void brokenJsonIsRejected() throws IOException {
        ArtifactModelJson.parse(new ByteArrayInputStream("{\"format\":\"despitechernobyl-artifact-model\",\"version\":1,\"name\":\"x\"".getBytes("UTF-8")));
    }

    private static final String TINY = "{\"format\":\"despitechernobyl-artifact-model\",\"version\":1,\"name\":\"tiny\",\"fps\":30,\"frames\":1,"
            + "\"scale\":0.5,\"lift\":0.1,\"spin\":10,\"bob\":false,\"glow\":true,\"size\":[0.7,1.0,0.7],%FX%\"textures\":[\"artifact_models/tiny_0.png\"],"
            + "\"parts\":[{\"tex\":0,\"blend\":false,\"double\":false,\"pos\":[0,0,0,1,0,0,0,1,0],\"nrm\":[0,0,1,0,0,1,0,0,1],\"uv\":[0,0,1,0,0,1],"
            + "\"idx\":[0,1,2],\"mat\":[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1]}]}";

    private static ArtifactModelData tiny(String fxJson) throws IOException {
        return ArtifactModelJson.parse(new ByteArrayInputStream(TINY.replace("%FX%", fxJson).getBytes("UTF-8")));
    }

    @Test
    public void effectsBlockIsReadWithAllItsParts() throws IOException {
        ArtifactModelData m = tiny("\"fx\":{\"color\":[0.2,0.4,1.0],\"halo\":{\"size\":2.2,\"alpha\":0.45,\"pulse\":0.25,\"speed\":0.5},"
                + "\"ground\":{\"size\":2.6,\"alpha\":0.35},\"emissive\":{\"gain\":0.5,\"pulse\":0.3,\"speed\":0.5},"
                + "\"sparks\":{\"count\":8,\"size\":0.06,\"rise\":0.8,\"spread\":0.45,\"life\":1.5},"
                + "\"arcs\":{\"count\":3,\"length\":0.75,\"period\":0.9,\"alpha\":0.9},"
                + "\"opacity\":{\"value\":0.7,\"pulse\":0.1,\"speed\":0.4,\"additive\":true}},");
        ArtifactFx fx = m.getFx();
        assertTrue(fx.hasHalo() && fx.hasGround() && fx.hasEmissive() && fx.hasSparks() && fx.hasArcs() && fx.hasTranslucency() && fx.isAdditive());
        assertEquals(0.4f, fx.getColor()[1], 1e-6f);
        assertEquals(2.2, fx.getHaloSize(), 1e-9);
        assertEquals(8, fx.getSparkCount());
        assertEquals(3, fx.getArcCount());
        assertEquals(0.7, fx.getOpacity(), 1e-9);
        assertEquals(0.7, m.getSize()[0], 1e-9);
        assertEquals(1.0, m.getHeight(), 1e-9);
        assertFalse(m.isBob());
        assertTrue(m.isGlow());
    }

    @Test
    public void modelWithoutEffectsHasEmptyOnes() throws IOException {
        assertTrue(tiny("").getFx().isEmpty());
        assertTrue(sample().getFx().isEmpty()); // старый файл (без блока fx и размера) читается как раньше
        assertEquals(1.0, sample().getHeight(), 1e-9);
    }
}
