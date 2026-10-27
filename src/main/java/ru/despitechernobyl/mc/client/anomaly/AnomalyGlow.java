package ru.despitechernobyl.mc.client.anomaly;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

/**
 * Общие мелочи рисования для аномалий: оси камеры в этом кадре (чтобы поворачивать свечения лицом к игроку), мягкое круглое свечение
 * и плоское пятно света на земле. Профиль яркости гладкий (28 колец), поэтому нет видимых «ступенек». Состояние OpenGL (смешивание, глубина)
 * задаёт вызывающий.
 */
@SideOnly(Side.CLIENT)
final class AnomalyGlow {

    private static final int RINGS = 28;
    private static final double[] RING_R = new double[RINGS + 1];
    private static final double[] RING_A = new double[RINGS + 1];

    static {
        for (int i = 0; i <= RINGS; i++) {
            double r = (double) i / RINGS;
            RING_R[i] = r;
            double k = 1.0 - r * r * (3.0 - 2.0 * r); // 1 в центре, 0 на краю, без изломов
            RING_A[i] = k * k;
        }
    }

    /** Оси камеры (вправо по горизонтали и вверх) в этом кадре. */
    static double rightX;
    static double rightZ;
    static double upX;
    static double upY;
    static double upZ;

    private AnomalyGlow() {
    }

    /** Считает оси камеры по повороту наблюдателя {@code view} (с интерполяцией {@code pt}). */
    static void setCamera(Entity view, double pt) {
        double yaw = Math.toRadians(view.prevRotationYaw + (view.rotationYaw - view.prevRotationYaw) * pt);
        double pitch = Math.toRadians(view.prevRotationPitch + (view.rotationPitch - view.prevRotationPitch) * pt);
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double rl = Math.sqrt(fz * fz + fx * fx);
        rightX = rl < 1.0e-6 ? 1.0 : -fz / rl;
        rightZ = rl < 1.0e-6 ? 0.0 : fx / rl;
        upX = -rightZ * fy;
        upY = fx * rightZ - fz * rightX;
        upZ = rightX * fy;
        double ul = Math.sqrt(upX * upX + upY * upY + upZ * upZ);
        upX /= ul;
        upY /= ul;
        upZ /= ul;
    }

    /** Мягкое круглое свечение лицом к камере: яркость падает от центра к краю по плавному профилю. */
    static void glow(double x, double y, double z, double radius, double alpha, float r, float g, float b) {
        if (alpha <= 0.004) {
            return;
        }
        int steps = 20;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int k = 0; k + 1 < RING_R.length; k++) {
            double r0 = RING_R[k] * radius;
            double r1 = RING_R[k + 1] * radius;
            float a0 = (float) (RING_A[k] * alpha);
            float a1 = (float) (RING_A[k + 1] * alpha);
            for (int j = 0; j < steps; j++) {
                double ang0 = Math.PI * 2.0 * j / steps;
                double ang1 = Math.PI * 2.0 * (j + 1) / steps;
                vertex(buf, x, y, z, r0, ang0, r, g, b, a0);
                vertex(buf, x, y, z, r1, ang0, r, g, b, a1);
                vertex(buf, x, y, z, r1, ang1, r, g, b, a1);
                vertex(buf, x, y, z, r0, ang1, r, g, b, a0);
            }
        }
        tess.draw();
    }

    private static void vertex(BufferBuilder buf, double x, double y, double z, double rad, double ang, float r, float g, float b, float a) {
        double c = Math.cos(ang) * rad;
        double s = Math.sin(ang) * rad;
        buf.pos(x + rightX * c + upX * s, y + upY * s, z + rightZ * c + upZ * s).color(r, g, b, a).endVertex();
    }

    /** Плоское пятно света на земле: яркое в центре и прозрачное по краю, профиль тот же гладкий. */
    static void ground(double x, double y, double z, double radius, double alpha, float r, float g, float b) {
        if (alpha <= 0.004) {
            return;
        }
        int steps = 28;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int k = 0; k + 1 < RING_R.length; k++) {
            double r0 = RING_R[k] * radius;
            double r1 = RING_R[k + 1] * radius;
            float a0 = (float) (RING_A[k] * alpha);
            float a1 = (float) (RING_A[k + 1] * alpha);
            for (int j = 0; j < steps; j++) {
                double ang0 = Math.PI * 2.0 * j / steps;
                double ang1 = Math.PI * 2.0 * (j + 1) / steps;
                buf.pos(x + Math.cos(ang0) * r0, y, z + Math.sin(ang0) * r0).color(r, g, b, a0).endVertex();
                buf.pos(x + Math.cos(ang0) * r1, y, z + Math.sin(ang0) * r1).color(r, g, b, a1).endVertex();
                buf.pos(x + Math.cos(ang1) * r1, y, z + Math.sin(ang1) * r1).color(r, g, b, a1).endVertex();
                buf.pos(x + Math.cos(ang1) * r0, y, z + Math.sin(ang1) * r0).color(r, g, b, a0).endVertex();
            }
        }
        tess.draw();
    }
}
