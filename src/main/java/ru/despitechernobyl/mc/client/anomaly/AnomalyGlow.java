package ru.despitechernobyl.mc.client.anomaly;

import java.nio.ByteBuffer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Общие мелочи рисования для аномалий: оси камеры в этом кадре (чтобы поворачивать свечения лицом к игроку), мягкое круглое свечение
 * и плоское пятно света на земле. Профиль яркости гладкий (те же 28 колец, что рисовались раньше полигонами), поэтому нет видимых «ступенек».
 * Раньше каждое свечение это 560 четырёхугольников (больше двух тысяч вершин и столько же синусов и косинусов за кадр на каждое); теперь это
 * один квадрат с готовой картинкой профиля (256 на 256, строится один раз): вид тот же, а работы для процессора в сотни раз меньше.
 * Состояние OpenGL (смешивание, глубина) задаёт вызывающий; текстуры у вызывающего выключены и после вызова остаются выключенными.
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

    private static final int TEX_SIZE = 256;
    private static int profileTexture = -1;

    /** Яркость профиля на расстоянии {@code r} (0 центр, 1 край) от центра: ломаная по тем же кольцам, что раньше. */
    static double profile(double r) {
        if (r >= 1.0) {
            return 0.0;
        }
        double f = r * RINGS;
        int k = (int) f;
        return RING_A[k] + (RING_A[k + 1] - RING_A[k]) * (f - k);
    }

    /** Картинка профиля: белая, прозрачность по расстоянию от центра; цвет и общая яркость приходят цветом вершин. */
    private static void bindProfile() {
        if (profileTexture < 0 || !GL11.glIsTexture(profileTexture)) {
            ByteBuffer buf = BufferUtils.createByteBuffer(TEX_SIZE * TEX_SIZE * 4);
            for (int y = 0; y < TEX_SIZE; y++) {
                double dy = (y + 0.5) / TEX_SIZE * 2.0 - 1.0;
                for (int x = 0; x < TEX_SIZE; x++) {
                    double dx = (x + 0.5) / TEX_SIZE * 2.0 - 1.0;
                    double a = profile(Math.sqrt(dx * dx + dy * dy));
                    buf.put((byte) 255).put((byte) 255).put((byte) 255).put((byte) Math.round(a * 255.0));
                }
            }
            buf.flip();
            profileTexture = GlStateManager.generateTexture();
            GlStateManager.bindTexture(profileTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, TEX_SIZE, TEX_SIZE, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        } else {
            GlStateManager.bindTexture(profileTexture);
        }
        GlStateManager.enableTexture2D();
    }

    /** Мягкое круглое свечение лицом к камере: яркость падает от центра к краю по плавному профилю. */
    static void glow(double x, double y, double z, double radius, double alpha, float r, float g, float b) {
        if (alpha <= 0.004) {
            return;
        }
        bindProfile();
        float a = (float) alpha;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        // углы квадрата в плоскости, повёрнутой к камере (вправо по горизонтали и вверх)
        double rx = rightX * radius;
        double rz = rightZ * radius;
        double ux = upX * radius;
        double uy = upY * radius;
        double uz = upZ * radius;
        buf.pos(x - rx - ux, y - uy, z - rz - uz).tex(0.0, 1.0).color(r, g, b, a).endVertex();
        buf.pos(x + rx - ux, y - uy, z + rz - uz).tex(1.0, 1.0).color(r, g, b, a).endVertex();
        buf.pos(x + rx + ux, y + uy, z + rz + uz).tex(1.0, 0.0).color(r, g, b, a).endVertex();
        buf.pos(x - rx + ux, y + uy, z - rz + uz).tex(0.0, 0.0).color(r, g, b, a).endVertex();
        tess.draw();
        GlStateManager.disableTexture2D();
    }

    /** Плоское пятно света на земле: яркое в центре и прозрачное по краю, профиль тот же гладкий. */
    static void ground(double x, double y, double z, double radius, double alpha, float r, float g, float b) {
        if (alpha <= 0.004) {
            return;
        }
        bindProfile();
        float a = (float) alpha;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        buf.pos(x - radius, y, z - radius).tex(0.0, 0.0).color(r, g, b, a).endVertex();
        buf.pos(x - radius, y, z + radius).tex(0.0, 1.0).color(r, g, b, a).endVertex();
        buf.pos(x + radius, y, z + radius).tex(1.0, 1.0).color(r, g, b, a).endVertex();
        buf.pos(x + radius, y, z - radius).tex(1.0, 0.0).color(r, g, b, a).endVertex();
        tess.draw();
        GlStateManager.disableTexture2D();
    }
}
