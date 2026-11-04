package ru.despitechernobyl.mc.client.artifact;

import java.nio.FloatBuffer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderEntityItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.item.EntityItem;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.core.artifact.model.ArtifactFx;
import ru.despitechernobyl.core.artifact.model.ArtifactFxMath;
import ru.despitechernobyl.core.artifact.model.ArtifactModelData;
import ru.despitechernobyl.core.artifact.model.ArtifactModelPart;

/**
 * Рисует предмет на земле (сущность EntityItem). Для артефактов, у которых есть 3D-модель ({@link ArtifactModels}), вместо плоского значка
 * рисуется модель: покачивается над землёй, вращается (по настройкам модели), играет свою анимацию (движение узлов, скелет, формы-ключи).
 * Все остальные предметы рисуются как обычно (вызывается стандартный {@link RenderEntityItem}).
 * <p>
 * Как рисуется: часть, у которой форма не меняется, собирается один раз в список OpenGL и рисуется с матрицей кадра; часть со скелетом или формами-ключами
 * пересчитывается на процессоре каждый кадр (вершин немного, артефактов рядом единицы). Расчёт позы в {@code core/artifact/model}.
 */
@SideOnly(Side.CLIENT)
public final class RenderArtifactItem extends RenderEntityItem {

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

    public RenderArtifactItem(RenderManager manager, RenderItem itemRenderer) {
        super(manager, itemRenderer);
    }

    @Override
    public void doRender(EntityItem entity, double x, double y, double z, float entityYaw, float partialTicks) {
        ArtifactModels.Loaded model = ArtifactModels.forStack(entity.getItem());
        if (model == null) {
            super.doRender(entity, x, y, z, entityYaw, partialTicks);
            return;
        }
        ArtifactModelData data = model.data;
        ArtifactFx fx = data.getFx();
        double ticks = entity.ticksExisted + partialTicks;
        double bob = data.isBob() ? 0.1 + Math.sin(ticks / 10.0 + entity.hoverStart) * 0.1 : 0.0;
        // у разных артефактов анимация и эффекты идут с разной фазой, чтобы стопка одинаковых не двигалась строем
        double seconds = ticks / 20.0 + (entity.getEntityId() % 17) * 0.37;
        long seed = entity.getEntityId() * 7919L + 13L;
        int frame = data.frameAt(seconds);
        float s = (float) data.getScale();
        double distance2 = x * x + y * y + z * z;
        boolean near = distance2 < ArtifactFxRenderer.DETAIL_DISTANCE * ArtifactFxRenderer.DETAIL_DISTANCE;
        boolean seen = distance2 < ArtifactFxRenderer.FAR_DISTANCE * ArtifactFxRenderer.FAR_DISTANCE;
        int brightness = entity.getBrightnessForRender();

        if (seen && fx.hasGround()) {
            GlStateManager.pushMatrix();
            GlStateManager.translate((float) x, (float) (y + 0.02), (float) z);
            GlStateManager.scale(s, s, s);
            ArtifactFxRenderer.begin();
            ArtifactFxRenderer.ground(fx, seconds, seed);
            ArtifactFxRenderer.end(brightness);
            GlStateManager.popMatrix();
        }

        // прозрачность и пульсация яркости модели
        float alpha = (float) (fx.getOpacity() * (fx.getOpacityPulse() > 0.0 ? ArtifactFxMath.breathe(fx.getOpacityPulse(), fx.getOpacitySpeed(), seconds, seed + 1) : 1.0));
        float emissive = fx.hasEmissive() ? (float) (fx.getEmissiveGain() * ArtifactFxMath.breathe(fx.getEmissivePulse(), fx.getEmissiveSpeed(), seconds, seed + 2)) : 0.0F;

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) (y + data.getLift() + bob), (float) z);
        GlStateManager.rotate((float) (data.getSpin() * ticks / 20.0 + Math.toDegrees(entity.hoverStart)), 0.0F, 1.0F, 0.0F);
        GlStateManager.scale(s, s, s);
        GlStateManager.enableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        boolean glow = data.isGlow();
        if (glow) {
            GlStateManager.disableLighting();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        }
        List<ArtifactModelPart> parts = data.getParts();
        for (int i = 0; i < parts.size(); i++) {
            drawPart(model, i, parts.get(i), frame, alpha, fx, emissive);
        }
        GlStateManager.depthMask(true);
        if (glow) {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, brightness % 65536, brightness / 65536);
            GlStateManager.enableLighting();
        }
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.disableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();

        boolean haloOn = seen && fx.hasHalo();
        boolean detailOn = near && (fx.hasSparks() || fx.hasArcs());
        if (haloOn || detailOn) {
            // эффекты рисуются без вращения модели: они стоят в мире, а к камере поворачиваются сами
            GlStateManager.pushMatrix();
            GlStateManager.translate((float) x, (float) (y + data.getLift() + bob), (float) z);
            GlStateManager.scale(s, s, s);
            ArtifactFxRenderer.begin();
            double height = data.getHeight();
            if (haloOn) {
                ArtifactFxRenderer.halo(fx, renderManager, height * 0.5, seconds, seed);
            }
            if (detailOn && fx.hasSparks()) {
                ArtifactFxRenderer.sparks(fx, renderManager, height, seconds, seed);
            }
            if (detailOn && fx.hasArcs()) {
                ArtifactFxRenderer.arcs(fx, renderManager, height * 0.5, seconds, seed);
            }
            ArtifactFxRenderer.end(brightness);
            GlStateManager.popMatrix();
        }
    }

    private void drawPart(ArtifactModels.Loaded model, int index, ArtifactModelPart part, int frame, float alpha, ArtifactFx fx, float emissive) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(model.textures.get(part.getTexture()));
        if (part.isDoubleSided()) {
            GlStateManager.disableCull();
        } else {
            GlStateManager.enableCull();
        }
        boolean deforming = part.isSkinned() || part.deformsOverTime();
        boolean includesNode = false;
        float[] pos = null;
        float[] nrm = null;
        if (deforming) {
            if (model.positions[index] == null) {
                model.positions[index] = new float[part.vertexCount() * 3];
                model.normals[index] = new float[part.vertexCount() * 3];
            }
            pos = model.positions[index];
            nrm = model.normals[index];
            includesNode = part.deform(frame, pos, nrm); // форма считается один раз и идёт в оба прохода
        }

        // проход 1: сама модель (обычная, полупрозрачная или «световая»)
        if (fx.isAdditive()) {
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            GlStateManager.depthMask(false);
        } else if (alpha < 0.999F || part.isBlend()) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            GlStateManager.depthMask(alpha >= 0.999F);
        } else {
            GlStateManager.disableBlend();
            GlStateManager.depthMask(true);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
        drawGeometry(model, index, part, frame, deforming, includesNode, pos, nrm);

        // проход 2: свечение самой модели (к цвету текстуры добавляется цвет эффектов, тёмные места подсвечиваются, прозрачные остаются прозрачными)
        if (emissive > 0.004F) {
            float[] c = fx.getColor();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            GlStateManager.depthMask(false);
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.004F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_ADD);
            GlStateManager.color(c[0], c[1], c[2], Math.min(1.0F, emissive) * alpha);
            drawGeometry(model, index, part, frame, deforming, includesNode, pos, nrm);
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
            GlStateManager.depthMask(true);
            GlStateManager.enableLighting();
            // яркость карты света для следующих частей вернёт вызывающий (у части без свечения она не менялась)
        }
    }

    private void drawGeometry(ArtifactModels.Loaded model, int index, ArtifactModelPart part, int frame, boolean deforming, boolean includesNode,
                              float[] pos, float[] nrm) {
        GlStateManager.pushMatrix();
        if (!includesNode) {
            applyMatrix(part, frame);
        }
        if (deforming) {
            emit(part, pos, nrm);
        } else {
            if (model.lists[index] == 0) {
                model.lists[index] = GLAllocation.generateDisplayLists(1);
                GL11.glNewList(model.lists[index], GL11.GL_COMPILE);
                emit(part, part.basePositions(), part.baseNormals());
                GL11.glEndList();
            }
            GlStateManager.callList(model.lists[index]);
        }
        GlStateManager.popMatrix();
    }

    private static void applyMatrix(ArtifactModelPart part, int frame) {
        int off = part.matrixOffset(frame);
        if (off < 0) {
            return;
        }
        MATRIX.clear();
        MATRIX.put(part.matrices(), off, 16);
        MATRIX.flip();
        GlStateManager.multMatrix(MATRIX);
    }

    private static void emit(ArtifactModelPart part, float[] pos, float[] nrm) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_TEX_NORMAL);
        int[] idx = part.indices();
        float[] uv = part.uvs();
        for (int k = 0; k < idx.length; k++) {
            int v = idx[k];
            buf.pos(pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2]).tex(uv[v * 2], uv[v * 2 + 1]).normal(nrm[v * 3], nrm[v * 3 + 1], nrm[v * 3 + 2]).endVertex();
        }
        tess.draw();
    }
}
