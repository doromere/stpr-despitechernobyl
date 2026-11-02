package ru.despitechernobyl.mc.client.emission;

import java.util.List;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import ru.despitechernobyl.core.emission.SkyLightning;

/**
 * Рисует небесные молнии-деревья лентами лицом к камере (камера в начале координат, как в проходе неба). Четыре прохода: широкое слабое
 * фиолетовое сияние, среднее сиреневое, тонкая светлая сердцевина и белая раскалённая нить (цвета с референса автора: фиолетово-белые молнии на
 * красном небе).
 *
 * Чтобы молния не выглядела линией или набором прямоугольников:
 * <ul>
 * <li>поперёк ленты свет падает мягко, как гауссов колокол (в середине яркая нить, к краям плавно гаснет), а не ровной полосой;</li>
 * <li>слои складываются не сложением, а «наибольшим» ({@code GL_MAX}): в местах, где соседние звенья ленты перекрываются на изгибе, нет ярких
 *     квадратов, а цвета лежат поверх неба, не заливая его;</li>
 * <li>ствол сужается к низу, ветви тоньше и к кончику гаснут, у мелких веточек нет белой сердцевины;</li>
 * <li>молния растёт сверху вниз за ~0.07 с, как ведущий разряд, а не появляется целиком.</li>
 * </ul>
 * Ширина постоянна на экране (задаётся в пикселях).
 */
@SideOnly(Side.CLIENT)
final class SkyBoltDraw {

    /** Время, за которое молния «прорастает» от тучи к земле, секунд. */
    static final double GROW_SECONDS = 0.07;

    private static final float[][] PALETTE = {{0.52F, 0.20F, 1.0F}, {0.78F, 0.60F, 1.0F}, {0.94F, 0.88F, 1.0F}, {1.0F, 1.0F, 1.0F}};

    private SkyBoltDraw() {
    }

    /**
     * @param bolts нити молнии на единичной сфере (первая это ствол)
     * @param radius радиус, на который выносим молнию (точки умножаются на него)
     * @param worldPerPixel размер одного пикселя экрана в блоках на единицу расстояния (2 tan(fov/2) / высота экрана)
     * @param halfPx полуширина ствола в пикселях
     * @param brightness яркость 0..1
     * @param age возраст молнии, секунд (первые доли секунды она растёт вниз)
     */
    static void draw(List<SkyLightning.Bolt> bolts, double radius, double worldPerPixel, double halfPx, double brightness, double age) {
        draw(bolts, radius, worldPerPixel, halfPx, brightness, age, null, -2.0);
    }

    /**
     * То же, но нити, которых в кадре заведомо нет, не строятся. {@code view} это направление взгляда (единичный вектор), {@code cosLimit} косинус
     * угла от него до самого дальнего угла экрана плюс запас на ширину свечения: нить, все точки которой дальше этого угла, не видна.
     */
    static void draw(List<SkyLightning.Bolt> bolts, double radius, double worldPerPixel, double halfPx, double brightness, double age,
                     double[] view, double cosLimit) {
        if (brightness < 0.01 || bolts.isEmpty()) {
            return;
        }
        double[][] trunk = bolts.get(0).pts;
        double topY = trunk[0][1];
        double bottomY = trunk[trunk.length - 1][1];
        double g = Math.min(1.0, age / GROW_SECONDS);
        g = 1.0 - (1.0 - g) * (1.0 - g);
        double front = g >= 1.0 ? -2.0 : topY - g * (topY - bottomY); // ниже этой высоты молния ещё не дошла

        GL14.glBlendEquation(GL14.GL_MAX);
        for (SkyLightning.Bolt b : bolts) {
            double a = brightness * b.power;
            if (a < 0.02) {
                continue;
            }
            if (view != null && !inView(b.pts, view, cosLimit)) {
                continue;
            }
            double[][] pts = clip(b.pts, front);
            if (pts.length < 2) {
                continue;
            }
            boolean trunkLike = b.depth == 0;
            double taper = b.depth == 0 ? 1.0 : b.depth == 1 ? 0.60 : 0.38;
            double half = halfPx * taper * worldPerPixel * radius;
            double endWidth = trunkLike ? 0.42 : 0.30;
            double endAlpha = trunkLike ? 0.70 : 0.06;
            ribbon(pts, 3, radius, half * 10.0, endWidth, endAlpha, 5, PALETTE[0], (float) (a * 0.42));
            ribbon(pts, 2, radius, half * 4.0, endWidth, endAlpha, 5, PALETTE[1], (float) Math.min(1.0, a * 1.0));
            ribbon(pts, 1, radius, half * 1.7, endWidth, endAlpha, 5, PALETTE[2], (float) Math.min(1.0, a * 2.0));
            if (b.depth <= 1) {
                ribbon(pts, 1, radius, half * 0.65, endWidth, endAlpha, 5, PALETTE[3], (float) Math.min(1.0, a * 2.6));
            }
        }
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
    }

    /** Есть ли у нити хоть одна точка в конусе взгляда (точки на единичной сфере, густые: пропустить видимую нить между ними нельзя). */
    private static boolean inView(double[][] pts, double[] view, double cosLimit) {
        for (double[] p : pts) {
            if (p[0] * view[0] + p[1] * view[1] + p[2] * view[2] >= cosLimit) {
                return true;
            }
        }
        return false;
    }

    /** Часть нити, которая уже выросла: идёт от начала, пока точки не опустятся ниже {@code front} (высота на единичной сфере). */
    private static double[][] clip(double[][] pts, double front) {
        if (front <= -1.5) {
            return pts;
        }
        int n = 0;
        while (n < pts.length && pts[n][1] >= front) {
            n++;
        }
        if (n >= pts.length) {
            return pts;
        }
        if (n < 2) {
            return new double[0][];
        }
        double[][] out = new double[n][];
        System.arraycopy(pts, 0, out, 0, n);
        return out;
    }

    /**
     * Лента вдоль нити. {@code stride} это шаг по точкам (для широкого слабого сияния хватает редких точек), {@code lateral} число вершин поперёк
     * (3 это линейный спад, 5 это мягкий колокол). Цвет умножен на яркость заранее (смешивание {@code GL_MAX}), поэтому тусклая молния
     * тёмная, а не прозрачная.
     */
    private static void ribbon(double[][] unitPts, int stride, double radius, double half, double endWidth, double endAlpha, int lateral,
                               float[] c, float a) {
        double[][] src = stride <= 1 ? unitPts : decimate(unitPts, stride);
        int n = src.length;
        if (n < 2) {
            return;
        }
        double[][] pts = new double[n][3];
        double[][] side = new double[n][3];
        float[] alongA = new float[n];
        for (int i = 0; i < n; i++) {
            pts[i][0] = src[i][0] * radius;
            pts[i][1] = src[i][1] * radius;
            pts[i][2] = src[i][2] * radius;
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
            double s = i / (double) (n - 1);
            double w = half * (1.0 - (1.0 - endWidth) * s); // к нижнему концу тоньше
            side[i][0] = sx / len * w;
            side[i][1] = sy / len * w;
            side[i][2] = sz / len * w;
            alongA[i] = (float) (1.0 - (1.0 - endAlpha) * (endAlpha < 0.3 ? s * s : s));
        }
        float[] prof = new float[lateral];
        for (int k = 0; k < lateral; k++) {
            double m = -1.0 + 2.0 * k / (lateral - 1);
            prof[k] = (k == 0 || k == lateral - 1) ? 0.0F : (float) Math.exp(-2.8 * m * m);
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < n - 1; i++) {
            for (int k = 0; k < lateral - 1; k++) {
                double m0 = -1.0 + 2.0 * k / (lateral - 1);
                double m1 = -1.0 + 2.0 * (k + 1) / (lateral - 1);
                vertex(buf, pts[i], side[i], m0, c, a * alongA[i] * prof[k]);
                vertex(buf, pts[i + 1], side[i + 1], m0, c, a * alongA[i + 1] * prof[k]);
                vertex(buf, pts[i + 1], side[i + 1], m1, c, a * alongA[i + 1] * prof[k + 1]);
                vertex(buf, pts[i], side[i], m1, c, a * alongA[i] * prof[k + 1]);
            }
        }
        tess.draw();
    }

    private static void vertex(BufferBuilder buf, double[] p, double[] s, double m, float[] c, float a) {
        float k = Math.min(1.0F, Math.max(0.0F, a));
        buf.pos(p[0] + s[0] * m, p[1] + s[1] * m, p[2] + s[2] * m).color(c[0] * k, c[1] * k, c[2] * k, 1.0F).endVertex();
    }

    /** Каждая {@code stride}-я точка, последняя сохраняется. */
    private static double[][] decimate(double[][] p, int stride) {
        int n = p.length;
        int m = (n - 1) / stride + 1;
        boolean tail = (n - 1) % stride != 0;
        double[][] out = new double[m + (tail ? 1 : 0)][];
        for (int i = 0; i < m; i++) {
            out[i] = p[i * stride];
        }
        if (tail) {
            out[m] = p[n - 1];
        }
        return out;
    }
}
