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
        double ticks = entity.ticksExisted + partialTicks;
        double bob = data.isBob() ? 0.1 + Math.sin(ticks / 10.0 + entity.hoverStart) * 0.1 : 0.0;
        // у разных артефактов анимация идёт с разной фазой, чтобы стопка одинаковых не двигалась строем
        int frame = data.frameAt(ticks / 20.0 + (entity.getEntityId() % 17) * 0.37);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) (y + data.getLift() + bob), (float) z);
        GlStateManager.rotate((float) (data.getSpin() * ticks / 20.0 + Math.toDegrees(entity.hoverStart)), 0.0F, 1.0F, 0.0F);
        float s = (float) data.getScale();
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
            drawPart(model, i, parts.get(i), frame);
        }
        if (glow) {
            int b = entity.getBrightnessForRender();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, b % 65536, b / 65536);
            GlStateManager.enableLighting();
        }
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
    }

    private void drawPart(ArtifactModels.Loaded model, int index, ArtifactModelPart part, int frame) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(model.textures.get(part.getTexture()));
        if (part.isDoubleSided()) {
            GlStateManager.disableCull();
        } else {
            GlStateManager.enableCull();
        }
        if (part.isBlend()) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        } else {
            GlStateManager.disableBlend();
        }
        if (part.isSkinned() || part.deformsOverTime()) {
            drawDeforming(model, index, part, frame);
            return;
        }
        // форма не меняется: список рисования собирается один раз, во времени меняется только матрица узла
        GlStateManager.pushMatrix();
        applyMatrix(part, frame);
        if (model.lists[index] == 0) {
            model.lists[index] = GLAllocation.generateDisplayLists(1);
            GL11.glNewList(model.lists[index], GL11.GL_COMPILE);
            emit(part, part.basePositions(), part.baseNormals());
            GL11.glEndList();
        }
        GlStateManager.callList(model.lists[index]);
        GlStateManager.popMatrix();
    }

    private void drawDeforming(ArtifactModels.Loaded model, int index, ArtifactModelPart part, int frame) {
        if (model.positions[index] == null) {
            model.positions[index] = new float[part.vertexCount() * 3];
            model.normals[index] = new float[part.vertexCount() * 3];
        }
        float[] pos = model.positions[index];
        float[] nrm = model.normals[index];
        boolean includesNode = part.deform(frame, pos, nrm);
        GlStateManager.pushMatrix();
        if (!includesNode) {
            applyMatrix(part, frame);
        }
        emit(part, pos, nrm);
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
