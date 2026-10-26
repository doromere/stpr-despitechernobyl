package ru.despitechernobyl.mc.client.anomaly;

import java.nio.ByteBuffer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Проходы «света» аномалий (Электра, Жарка) поверх кадра мира: копируем цвет (и глубину) кадра в текстуры и перерисовываем кадр через {@link AnomalyLightShader}.
 * Сначала проход света и затемнения (до молний, чтобы молнии не темнели), потом проход свечения (после молний, чтобы они засияли): свечение
 * считается только от разницы между кадром с молниями и кадром без них, поэтому яркое небо или облака не светятся.
 */
@SideOnly(Side.CLIENT)
final class AnomalyLightPost {

    /** Параметры одного прохода. Не нужные для режима поля игнорируются. */
    static final class Params {
        int mode;
        double centerU;
        double centerV;
        double[] centerEye = new double[3];
        double[] proj = new double[4];
        double lightRadius;
        double light;
        double dark;
        double bloom;
        double bloomPx;
        double regionPx;
        /** Цвет света на поверхностях и цвет свечения (0..1 по каналам). По умолчанию голубой, как у электричества. */
        double[] tint = {0.55, 0.72, 1.0};
        double[] bloomTint = {0.6, 0.78, 1.0};
    }

    /** Куда копировать кадр: основной (кадр для света и свечения) или опорный (кадр без молний: из разницы получается «только молнии»). */
    static final int SCENE = 0;
    static final int BASE = 1;

    /**
     * Считает положение точки мира {@code (x, y, z)} (обычно ядро аномалии) в координатах камеры и на экране (0..1) и кладёт в {@code p}.
     * Ложь, если точка за спиной камеры. {@code (px, py, pz)} это положение ног наблюдателя: вершины мира рисуются относительно ног, а в видовой
     * матрице уже есть смещение на высоту глаз.
     */
    static boolean fillCenter(Params p, double x, double y, double z, float[] mv, float[] pr, double px, double py, double pz) {
        double dx = x - px;
        double dy = y - py;
        double dz = z - pz;
        double ex = mv[0] * dx + mv[4] * dy + mv[8] * dz + mv[12];
        double ey = mv[1] * dx + mv[5] * dy + mv[9] * dz + mv[13];
        double ez = mv[2] * dx + mv[6] * dy + mv[10] * dz + mv[14];
        p.centerEye[0] = ex;
        p.centerEye[1] = ey;
        p.centerEye[2] = ez;
        double cw = pr[3] * ex + pr[7] * ey + pr[11] * ez + pr[15];
        if (cw < 0.05) {
            p.centerU = 0.5;
            p.centerV = 0.5;
            return false;
        }
        p.centerU = ((pr[0] * ex + pr[4] * ey + pr[8] * ez + pr[12]) / cw) * 0.5 + 0.5;
        p.centerV = ((pr[1] * ex + pr[5] * ey + pr[9] * ez + pr[13]) / cw) * 0.5 + 0.5;
        return true;
    }

    private static int sceneTexture = -1;
    private static int baseTexture = -1;
    private static int depthTexture = -1;
    private static int texW;
    private static int texH;

    private AnomalyLightPost() {
    }

    /** Копирует цвет кадра в текстуру {@code target} ({@link #SCENE} или {@link #BASE}) и, если {@code withDepth}, глубину. */
    static void capture(int w, int h, int target, boolean withDepth) {
        if (sceneTexture < 0) {
            sceneTexture = GlStateManager.generateTexture();
            baseTexture = GlStateManager.generateTexture();
            depthTexture = GlStateManager.generateTexture();
            texW = 0;
        }
        if (texW != w || texH != h) {
            for (int tex : new int[] {sceneTexture, baseTexture}) {
                GlStateManager.bindTexture(tex);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                setupTexture(GL11.GL_LINEAR);
            }
            GlStateManager.bindTexture(depthTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, (ByteBuffer) null);
            setupTexture(GL11.GL_NEAREST);
            texW = w;
            texH = h;
        }
        GlStateManager.bindTexture(target == BASE ? baseTexture : sceneTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
        if (withDepth) {
            GlStateManager.bindTexture(depthTexture);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
        }
    }

    /** Цвет читаем с плавной фильтрацией (для свечения), глубину без неё (нужны точные числа). */
    private static void setupTexture(int filter) {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    /** Один проход шейдера поверх всего кадра: результат заменяет кадр (в режиме 0) или добавляет свечение (в режиме 1). */
    static void run(int w, int h, Params p) {
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.matrixMode(5889);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, w, 0.0, h, -1.0, 1.0);
        GlStateManager.matrixMode(5888);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(sceneTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
        GlStateManager.bindTexture(baseTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE2);
        GlStateManager.bindTexture(depthTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(AnomalyLightShader.program());
        GL20.glUniform2f(AnomalyLightShader.uScreen, w, h);
        GL20.glUniform1i(AnomalyLightShader.uScene, 0);
        GL20.glUniform1i(AnomalyLightShader.uBase, 1);
        GL20.glUniform1i(AnomalyLightShader.uDepth, 2);
        GL20.glUniform1f(AnomalyLightShader.uMode, p.mode);
        GL20.glUniform2f(AnomalyLightShader.uCenter, (float) p.centerU, (float) p.centerV);
        GL20.glUniform3f(AnomalyLightShader.uCenterEye, (float) p.centerEye[0], (float) p.centerEye[1], (float) p.centerEye[2]);
        GL20.glUniform4f(AnomalyLightShader.uProj, (float) p.proj[0], (float) p.proj[1], (float) p.proj[2], (float) p.proj[3]);
        GL20.glUniform1f(AnomalyLightShader.uLightR, (float) p.lightRadius);
        GL20.glUniform1f(AnomalyLightShader.uLight, (float) p.light);
        GL20.glUniform1f(AnomalyLightShader.uDark, (float) p.dark);
        GL20.glUniform1f(AnomalyLightShader.uBloom, (float) p.bloom);
        GL20.glUniform1f(AnomalyLightShader.uBloomPx, (float) p.bloomPx);
        GL20.glUniform1f(AnomalyLightShader.uRegionPx, (float) p.regionPx);
        GL20.glUniform3f(AnomalyLightShader.uTint, (float) p.tint[0], (float) p.tint[1], (float) p.tint[2]);
        GL20.glUniform3f(AnomalyLightShader.uBloomTint, (float) p.bloomTint[0], (float) p.bloomTint[1], (float) p.bloomTint[2]);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buf.pos(0.0, 0.0, 0.0).endVertex();
        buf.pos(w, 0.0, 0.0).endVertex();
        buf.pos(w, h, 0.0).endVertex();
        buf.pos(0.0, h, 0.0).endVertex();
        tess.draw();
        GL20.glUseProgram(0);

        GlStateManager.matrixMode(5889);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(5888);
        GlStateManager.popMatrix();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
