package ru.despitechernobyl.mc.client.emission;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import ru.despitechernobyl.core.emission.StormRules;

/**
 * Небо выброса вместо ванильного (ставится на время второго предупреждения и волны, см. {@code SkyHandler}): куб вокруг камеры с шейдером
 * {@link EmissionSkyShader} (живые багровые тучи без общего разворота, зарево, вспышки внутри туч) и поверх, складываясь со светом, небесные молнии-деревья
 * ({@link SkyBoltDraw}). Земля рисуется после неба и закрывает нижние концы молний. Силу и время берёт у {@link EmissionStorm}.
 */
@SideOnly(Side.CLIENT)
public final class EmissionSkyDome extends IRenderHandler {

    /** Куда направлено зарево: азимут (0 ось z, растёт к оси x) и высота над горизонтом, радианы; чуть уходит со временем. */
    private static final double GLOW_AZIMUTH = Math.toRadians(-40.0);
    private static final double GLOW_ELEVATION = Math.toRadians(32.0);
    private static final java.nio.FloatBuffer MODELVIEW = org.lwjgl.BufferUtils.createFloatBuffer(16);
    private static final java.nio.FloatBuffer PROJECTION = org.lwjgl.BufferUtils.createFloatBuffer(16);
    /** Толщина ствола молнии в пикселях экрана (полуширина). */
    private static final double BOLT_HALF_PX = 2.0;

    /** Умеет ли видеокарта шейдер неба выброса (собирается при первом вызове). */
    public static boolean available() {
        return EmissionSkyShader.ready();
    }

    /** Цвет тумана для земли и дали сейчас: красный по силе бури, «дышит» и вспыхивает вместе с молниями. */
    public static double[] fogColorNow() {
        double[] f = fogColor();
        double k = (0.92 + 0.08 * EmissionStorm.breath()) * (1.0 + 0.9 * EmissionStorm.skyFlash());
        return new double[] {Math.min(1.0, f[0] * k), Math.min(1.0, f[1] * k), Math.min(1.0, f[2] * k)};
    }

    @Override
    public void render(float partialTicks, WorldClient world, Minecraft mc) {
        double half = Math.max(8.0, Math.min(90.0, mc.gameSettings.renderDistanceChunks * 16.0 * Math.sqrt(2.0) / Math.sqrt(3.0) * 0.95));
        double time = EmissionStorm.clock();
        double intensity = EmissionStorm.intensity();
        double[] fog = fogColor();

        GlStateManager.disableFog();
        GlStateManager.disableAlpha();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.disableBlend();
        GlStateManager.disableTexture2D();

        GL20.glUseProgram(EmissionSkyShader.program());
        GL20.glUniform1f(EmissionSkyShader.uTime, (float) time);
        GL20.glUniform1f(EmissionSkyShader.uIntensity, (float) intensity);
        GL20.glUniform1f(EmissionSkyShader.uBreath, (float) EmissionStorm.breath());
        GL20.glUniform1f(EmissionSkyShader.uFlash, (float) EmissionStorm.skyFlash());
        GL20.glUniform1f(EmissionSkyShader.uFade, (float) EmissionSky.factor());
        double az = GLOW_AZIMUTH + 0.06 * Math.sin(time * 0.05);
        double el = GLOW_ELEVATION + 0.05 * Math.sin(time * 0.037 + 1.0);
        double[] glow = {Math.cos(el) * Math.sin(az), Math.sin(el), Math.cos(el) * Math.cos(az)};
        GL20.glUniform3f(EmissionSkyShader.uGlowDir, (float) glow[0], (float) glow[1], (float) glow[2]);
        GL20.glUniform3f(EmissionSkyShader.uFog, (float) fog[0], (float) fog[1], (float) fog[2]);
        for (int i = 0; i < 4; i++) {
            double[] s = EmissionStorm.spot(i);
            GL20.glUniform4f(EmissionSkyShader.SPOT[i], (float) s[0], (float) s[1], (float) s[2], (float) s[3]);
        }
        drawCube(half);
        GL20.glUseProgram(0);

        // молнии: ленты с мягким краем, слои берут наибольшее (см. SkyBoltDraw)
        List<EmissionStorm.Strike> strikes = EmissionStorm.strikes();
        if (!strikes.isEmpty()) {
            double fovRad = Math.toRadians(Math.max(30.0, Math.min(110.0, mc.gameSettings.fovSetting)));
            double worldPerPixel = 2.0 * Math.tan(fovRad / 2.0) / Math.max(1, mc.displayHeight);
            double halfPx = BOLT_HALF_PX * mc.displayHeight / 1080.0;
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
            // куда смотрит камера и насколько широк кадр: нити вне кадра не строим
            MODELVIEW.clear();
            PROJECTION.clear();
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW);
            GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
            double[] view = null;
            double cosLimit = -2.0;
            double fx = -MODELVIEW.get(2);
            double fy = -MODELVIEW.get(6);
            double fz = -MODELVIEW.get(10);
            double fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
            double p0 = PROJECTION.get(0);
            double p5 = PROJECTION.get(5);
            if (fl > 0.5 && p0 > 1.0e-3 && p5 > 1.0e-3) {
                view = new double[] {fx / fl, fy / fl, fz / fl};
                double corner = Math.atan(Math.sqrt(1.0 / (p0 * p0) + 1.0 / (p5 * p5)));
                double limit = corner + 0.12; // запас на ширину свечения нити
                cosLimit = limit >= Math.PI ? -2.0 : Math.cos(limit);
            }
            SkyBoltDraw.begin();
            for (EmissionStorm.Strike s : strikes) {
                SkyBoltDraw.draw(s, half * 0.92, worldPerPixel, halfPx * (s.burst ? 1.5 : 1.0), s.brightness() * EmissionSky.factor(), s.age, view, cosLimit);
            }
            SkyBoltDraw.end();
        }

        GlStateManager.enableTexture2D();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
    }

    /** Цвет тумана выброса сейчас (тот же, что даёт ему SkyHandler): шейдер сводит дымку у горизонта к нему, чтобы шва с землёй не было. */
    static double[] fogColor() {
        return StormRules.fogColor(EmissionStorm.intensity());
    }

    private static void drawCube(double h) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        // шесть граней куба вокруг камеры; направление для шейдера это сама позиция вершины
        double[][] c = {
                {1, -1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1}, {-1, -1, 1, -1, 1, 1, -1, 1, -1, -1, -1, -1},
                {-1, 1, -1, -1, 1, 1, 1, 1, 1, 1, 1, -1}, {-1, -1, 1, -1, -1, -1, 1, -1, -1, 1, -1, 1},
                {-1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1, 1}, {1, -1, -1, -1, -1, -1, -1, 1, -1, 1, 1, -1}};
        for (double[] f : c) {
            for (int v = 0; v < 4; v++) {
                buf.pos(f[v * 3] * h, f[v * 3 + 1] * h, f[v * 3 + 2] * h).endVertex();
            }
        }
        tess.draw();
    }
}
