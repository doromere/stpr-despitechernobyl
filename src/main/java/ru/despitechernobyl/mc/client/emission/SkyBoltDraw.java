package ru.despitechernobyl.mc.client.emission;

import java.util.List;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.core.emission.SkyLightning;

/**
 * Рисует небесные молнии-деревья лентами лицом к камере (камера в начале координат, как в проходе неба). Три прохода: широкое слабое
 * фиолетовое сияние, среднее сиреневое, тонкая белая сердцевина (цвета с референса автора: фиолетово-белые молнии на красном небе). Ширина
 * постоянна на экране (задаётся в пикселях), ветви тоньше ствола.
 */
@SideOnly(Side.CLIENT)
final class SkyBoltDraw {

    private static final float[][] PALETTE = {{0.62F, 0.28F, 1.0F}, {0.86F, 0.70F, 1.0F}, {1.0F, 0.98F, 1.0F}};

    private SkyBoltDraw() {
    }

    /**
     * @param bolts нити молнии на единичной сфере
     * @param radius радиус, на который выносим молнию (точки умножаются на него)
     * @param worldPerPixel размер одного пикселя экрана в блоках на единицу расстояния (2 tan(fov/2) / высота экрана)
     * @param halfPx полуширина ствола в пикселях
     * @param brightness яркость 0..1
     */
    static void draw(List<SkyLightning.Bolt> bolts, double radius, double worldPerPixel, double halfPx, double brightness) {
        if (brightness < 0.01) {
            return;
        }
        for (SkyLightning.Bolt b : bolts) {
            double a = brightness * b.power;
            if (a < 0.02) {
                continue;
            }
            double taper = b.depth == 0 ? 1.0 : b.depth == 1 ? 0.62 : 0.42;
            double half = halfPx * taper * worldPerPixel * radius;
            ribbon(b.pts, radius, half * 7.5, PALETTE[0], (float) (a * 0.30));
            ribbon(b.pts, radius, half * 2.8, PALETTE[1], (float) Math.min(1.0, a * 0.90));
            ribbon(b.pts, radius, half, PALETTE[2], (float) Math.min(1.0, a * 1.7));
        }
    }

    private static void ribbon(double[][] unitPts, double radius, double half, float[] c, float a) {
        int n = unitPts.length;
        if (n < 2) {
            return;
        }
        double[][] pts = new double[n][3];
        double[][] side = new double[n][3];
        for (int i = 0; i < n; i++) {
            pts[i][0] = unitPts[i][0] * radius;
            pts[i][1] = unitPts[i][1] * radius;
            pts[i][2] = unitPts[i][2] * radius;
        }
        for (int i = 0; i < n; i++) {
            double[] p0 = pts[Math.max(0, i - 1)];
            double[] p1 = pts[Math.min(n - 1, i + 1)];
            double dx = p1[0] - p0[0];
            double dy = p1[1] - p0[1];
            double dz = p1[2] - p0[2];
            // боковой вектор: поперёк нити и поперёк взгляда из начала координат на точку
            double vx = -pts[i][0];
            double vy = -pts[i][1];
            double vz = -pts[i][2];
            double sx = dy * vz - dz * vy;
            double sy = dz * vx - dx * vz;
            double sz = dx * vy - dy * vx;
            double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (len < 1.0e-12) {
                sx = 1.0;
                sy = 0.0;
                sz = 0.0;
                len = 1.0;
            }
            double w = half * (1.0 - 0.5 * i / (double) (n - 1)); // к нижнему концу тоньше
            side[i][0] = sx / len * w;
            side[i][1] = sy / len * w;
            side[i][2] = sz / len * w;
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < n - 1; i++) {
            float a0 = a * (1.0F - 0.55F * i / (float) (n - 1));
            float a1 = a * (1.0F - 0.55F * (i + 1) / (float) (n - 1));
            double[] c0 = pts[i];
            double[] c1 = pts[i + 1];
            double[] s0 = side[i];
            double[] s1 = side[i + 1];
            buf.pos(c0[0] - s0[0], c0[1] - s0[1], c0[2] - s0[2]).color(c[0], c[1], c[2], 0.0F).endVertex();
            buf.pos(c0[0], c0[1], c0[2]).color(c[0], c[1], c[2], a0).endVertex();
            buf.pos(c1[0], c1[1], c1[2]).color(c[0], c[1], c[2], a1).endVertex();
            buf.pos(c1[0] - s1[0], c1[1] - s1[1], c1[2] - s1[2]).color(c[0], c[1], c[2], 0.0F).endVertex();
            buf.pos(c0[0], c0[1], c0[2]).color(c[0], c[1], c[2], a0).endVertex();
            buf.pos(c0[0] + s0[0], c0[1] + s0[1], c0[2] + s0[2]).color(c[0], c[1], c[2], 0.0F).endVertex();
            buf.pos(c1[0] + s1[0], c1[1] + s1[1], c1[2] + s1[2]).color(c[0], c[1], c[2], 0.0F).endVertex();
            buf.pos(c1[0], c1[1], c1[2]).color(c[0], c[1], c[2], a1).endVertex();
        }
        tess.draw();
    }
}
