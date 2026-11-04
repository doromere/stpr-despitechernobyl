package ru.despitechernobyl.mc.client.artifact;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.artifact.model.ArtifactFx;
import ru.despitechernobyl.core.artifact.model.ArtifactFxMath;

/**
 * Рисует эффекты вокруг артефакта на земле: свечение на земле, мягкий ореол, искры и электрические дуги (всё складывается со светом, без затенения).
 * Расчёт форм и времени лежит в {@code core/artifact/model/ArtifactFxMath} (тесты); здесь только рисование. Рисование ведётся в системе координат
 * «размеров модели» (1 это самая большая сторона модели): вызывающий переносит начало в точку над землёй и масштабирует.
 * Текстура пятна света {@code textures/fx/artifact_glow.png} (рисует {@code tools/gen_artifact_fx_textures.py}).
 */
@SideOnly(Side.CLIENT)
final class ArtifactFxRenderer {

    private static final ResourceLocation GLOW = new ResourceLocation(Reference.MOD_ID, "textures/fx/artifact_glow.png");
    /** Дальше этого расстояния (в блоках) искры и дуги не рисуются: издали их всё равно не видно. */
    static final double DETAIL_DISTANCE = 24.0;
    static final double FAR_DISTANCE = 64.0;

    private ArtifactFxRenderer() {
    }

    /** Общее состояние: свет складывается, затенения нет, глубина читается, но не пишется. Возвращает старый свет для {@link #end}. */
    static void begin() {
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.disableAlpha(); // иначе слабые края пятна света отбрасываются и остаётся диск с резкой границей
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
    }

    static void end(int brightnessForRender) {
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, brightnessForRender % 65536, brightnessForRender / 65536);
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        GlStateManager.enableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Свечение на земле: плоское мягкое пятно под артефактом (начало координат на земле). */
    static void ground(ArtifactFx fx, double seconds, long seed) {
        float[] c = fx.getColor();
        double breathe = ArtifactFxMath.breathe(fx.getHaloPulse(), fx.getHaloSpeed(), seconds, seed);
        double h = fx.getGroundSize() / 2.0;
        Minecraft.getMinecraft().getTextureManager().bindTexture(GLOW);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        float a = (float) (fx.getGroundAlpha() * breathe);
        buf.pos(-h, 0.0, -h).tex(0.0, 0.0).color(c[0], c[1], c[2], a).endVertex();
        buf.pos(-h, 0.0, h).tex(0.0, 1.0).color(c[0], c[1], c[2], a).endVertex();
        buf.pos(h, 0.0, h).tex(1.0, 1.0).color(c[0], c[1], c[2], a).endVertex();
        buf.pos(h, 0.0, -h).tex(1.0, 0.0).color(c[0], c[1], c[2], a).endVertex();
        tess.draw();
    }

    /** Мягкий ореол вокруг середины модели, всегда лицом к камере. */
    static void halo(ArtifactFx fx, RenderManager rm, double centerY, double seconds, long seed) {
        float[] c = fx.getColor();
        double breathe = ArtifactFxMath.breathe(fx.getHaloPulse(), fx.getHaloSpeed(), seconds, seed);
        Minecraft.getMinecraft().getTextureManager().bindTexture(GLOW);
        billboard(rm, 0.0, centerY, 0.0, fx.getHaloSize() / 2.0, c[0], c[1], c[2], (float) (fx.getHaloAlpha() * breathe));
    }

    /** Искры: маленькие яркие точки, что поднимаются от модели и гаснут. */
    static void sparks(ArtifactFx fx, RenderManager rm, double height, double seconds, long seed) {
        float[] c = fx.getColor();
        float r = 0.5F + 0.5F * c[0];
        float g = 0.5F + 0.5F * c[1];
        float b = 0.5F + 0.5F * c[2];
        Minecraft.getMinecraft().getTextureManager().bindTexture(GLOW);
        ArtifactFxMath.Spark spark = new ArtifactFxMath.Spark();
        for (int i = 0; i < fx.getSparkCount(); i++) {
            ArtifactFxMath.spark(fx, seed, i, seconds, height, spark);
            if (spark.alpha <= 0.01) {
                continue;
            }
            billboard(rm, spark.x, spark.y, spark.z, spark.size, r, g, b, (float) spark.alpha);
        }
    }

    /** Электрические дуги: короткие ломаные вспышки вокруг модели (толстый тусклый слой и тонкий яркий поверх, плюс вспышка у основания). */
    static void arcs(ArtifactFx fx, RenderManager rm, double centerY, double seconds, long seed) {
        float[] c = fx.getColor();
        ArtifactFxMath.Flash flash = new ArtifactFxMath.Flash();
        double[] center = {0.0, centerY, 0.0};
        boolean any = false;
        for (int i = 0; i < fx.getArcCount(); i++) {
            if (ArtifactFxMath.arc(fx, seed, i, seconds, flash) == null) {
                continue;
            }
            if (!any) {
                GlStateManager.disableTexture2D();
                any = true;
            }
            List<double[][]> lines = ArtifactFxMath.arcShape(flash.shape, center, fx.getArcLength());
            float k = (float) (flash.brightness * fx.getArcAlpha());
            GL11.glLineWidth(6.0F);
            for (double[][] line : lines) {
                strip(line, c[0], c[1], c[2], 0.22F * k);
            }
            GL11.glLineWidth(2.2F);
            for (double[][] line : lines) {
                strip(line, 0.55F + 0.45F * c[0], 0.55F + 0.45F * c[1], 0.55F + 0.45F * c[2], Math.min(1.0F, 0.95F * k));
            }
        }
        if (any) {
            GL11.glLineWidth(1.0F);
            GlStateManager.enableTexture2D();
        }
    }

    private static void strip(double[][] pts, float r, float g, float b, float a) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < pts.length; i++) {
            float fade = 1.0F - 0.5F * i / (float) (pts.length - 1); // к концу дуга тускнеет
            buf.pos(pts[i][0], pts[i][1], pts[i][2]).color(r, g, b, a * fade).endVertex();
        }
        tess.draw();
    }

    /** Квадрат с мягким пятном света лицом к камере в точке (x, y, z); {@code half} это половина стороны. */
    private static void billboard(RenderManager rm, double x, double y, double z, double half, float r, float g, float b, float a) {
        if (a <= 0.004F || half <= 0.0) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-rm.playerViewY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(rm.playerViewX, 1.0F, 0.0F, 0.0F);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        buf.pos(-half, -half, 0.0).tex(0.0, 1.0).color(r, g, b, a).endVertex();
        buf.pos(half, -half, 0.0).tex(1.0, 1.0).color(r, g, b, a).endVertex();
        buf.pos(half, half, 0.0).tex(1.0, 0.0).color(r, g, b, a).endVertex();
        buf.pos(-half, half, 0.0).tex(0.0, 0.0).color(r, g, b, a).endVertex();
        tess.draw();
        GlStateManager.popMatrix();
    }
}
