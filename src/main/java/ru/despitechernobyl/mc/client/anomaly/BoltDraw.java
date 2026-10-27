package ru.despitechernobyl.mc.client.anomaly;

import java.util.List;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.core.anomaly.ElectraBolts;

/**
 * Общее рисование молний-лент для «Электры» и «Плазмы»: каждая нить это лента лицом к камере, толщина постоянна на экране. Перед рисованием
 * кадра вызвать {@link #setCamera}. Рисует тремя проходами (широкое слабое сияние, среднее, тонкая яркая сердцевина), цвета проходов задаёт палитра.
 */
final class BoltDraw {

    /** Палитра: цвета широкого, среднего и тонкого проходов (по три канала 0..1). */
    static final float[][] BLUE = {{0.25F, 0.42F, 1.0F}, {0.45F, 0.62F, 1.0F}, {0.95F, 0.97F, 1.0F}};
    /** Синяя палитра плазмы (чуть насыщеннее и холоднее голубой «Электры», чтобы аномалии различались). */
    static final float[][] PLASMA = {{0.04F, 0.32F, 1.0F}, {0.25F, 0.62F, 1.0F}, {0.88F, 0.97F, 1.0F}};

    /** Толщина нити в пикселях (полуширина) при высоте экрана 1080; на другом экране масштабируется. */
    static final double HALF_PX = 1.6;

    private static double camX;
    private static double camY;
    private static double camZ;
    /** Размер пикселя в блоках на единицу расстояния: 2 / (pr[5] × высота экрана). */
    private static double pixelScale;
    private static double halfPx;

    private BoltDraw() {
    }

    /** Камера этого кадра: глаз {@code (x, y, z)}, элемент проекции {@code pr5} (pr[5]) и высота экрана в пикселях. */
    static void setCamera(double x, double y, double z, double pr5, int screenHeight) {
        camX = x;
        camY = y;
        camZ = z;
        pixelScale = 2.0 / (Math.max(0.1, pr5) * screenHeight);
        halfPx = HALF_PX * screenHeight / 1080.0;
    }

    /** Рисует нити тремя проходами. Толщина постоянна на экране (около 2.5 пикселей). */
    static void bolts(List<ElectraBolts.Bolt> bolts, double alpha, float[][] palette) {
        bolts(bolts, alpha, palette, 1.0);
    }

    /** То же, но толщина нити умножается на {@code thickness} (1 = обычная). */
    static void bolts(List<ElectraBolts.Bolt> bolts, double alpha, float[][] palette, double thickness) {
        if (alpha < 0.01) {
            return;
        }
        for (ElectraBolts.Bolt b : bolts) {
            double a = alpha * b.power;
            if (a < 0.02) {
                continue;
            }
            double taper = (b.depth == 0 ? 1.0 : b.depth == 1 ? 0.78 : 0.6) * thickness;
            if (b.depth < 2) {
                ribbon(b.pts, halfPx * taper * 7.0, palette[0][0], palette[0][1], palette[0][2], (float) (a * 0.10));
            }
            ribbon(b.pts, halfPx * taper * 3.0, palette[1][0], palette[1][1], palette[1][2], (float) (a * 0.36));
            ribbon(b.pts, halfPx * taper, palette[2][0], palette[2][1], palette[2][2], (float) Math.min(1.0, a * 1.1));
        }
    }

    /**
     * Лента вдоль ломаной: повёрнута лицом к камере, полуширина в каждой точке {@code halfPixels} пикселей экрана (дальше шире в блоках, ближе уже,
     * но не тоньше 4 мм). Поперёк ленты яркость идёт градиентом (яркая середина, прозрачные края), к концу нить сужается и тускнеет.
     */
    private static void ribbon(double[][] pts, double halfPixels, float r, float g, float b, float a) {
        int n = pts.length;
        if (n < 2) {
            return;
        }
        double[][] side = new double[n][3];
        for (int i = 0; i < n; i++) {
            double[] p0 = pts[Math.max(0, i - 1)];
            double[] p1 = pts[Math.min(n - 1, i + 1)];
            double dx = p1[0] - p0[0];
            double dy = p1[1] - p0[1];
            double dz = p1[2] - p0[2];
            double vx = camX - pts[i][0];
            double vy = camY - pts[i][1];
            double vz = camZ - pts[i][2];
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
            double dist = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double half = Math.max(halfPixels * pixelScale * dist, 0.004) * (1.0 - 0.55 * i / (double) (n - 1));
            side[i][0] = sx / len * half;
            side[i][1] = sy / len * half;
            side[i][2] = sz / len * half;
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < n - 1; i++) {
            float a0 = a * (1.0F - 0.65F * i / (float) (n - 1));
            float a1 = a * (1.0F - 0.65F * (i + 1) / (float) (n - 1));
            double[] c0 = pts[i];
            double[] c1 = pts[i + 1];
            double[] s0 = side[i];
            double[] s1 = side[i + 1];
            buf.pos(c0[0] - s0[0], c0[1] - s0[1], c0[2] - s0[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c0[0], c0[1], c0[2]).color(r, g, b, a0).endVertex();
            buf.pos(c1[0], c1[1], c1[2]).color(r, g, b, a1).endVertex();
            buf.pos(c1[0] - s1[0], c1[1] - s1[1], c1[2] - s1[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c0[0], c0[1], c0[2]).color(r, g, b, a0).endVertex();
            buf.pos(c0[0] + s0[0], c0[1] + s0[1], c0[2] + s0[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c1[0] + s1[0], c1[1] + s1[1], c1[2] + s1[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c1[0], c1[1], c1[2]).color(r, g, b, a1).endVertex();
        }
        tess.draw();
    }
}
