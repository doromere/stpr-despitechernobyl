package ru.despitechernobyl.mc.client.anomaly;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.PsiWallRules;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityPsiWall;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Вид аномалии «Пси-искажение»: вертикальная длинная стена дрожащего воздуха. Три тонких слоя-плоскости (по обе стороны от центральной, чтобы
 * получалась глубина и лёгкое двоение) рисуются в мире с обычной глубиной; шейдер {@link PsiWallShader} берёт копию кадра, смещает пиксели
 * волнами, бегущими вверх, и добавляет бледно-лиловые полосы. Использует ту же копию кадра, что и искажение воздуха у гравитационных аномалий
 * ({@link AnomalyDistortionRenderer#captureFrame}), и отключается вместе с ним ({@code ui.anomalyDistortion}).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class PsiWallRenderer {

    private static final double DRAW_DISTANCE = 96.0;
    /** Сдвиг слоёв поперёк стены, блоков, и непрозрачность каждого слоя. */
    private static final double[] LAYER_OFFSET = {-0.35, 0.0, 0.35};
    private static final double[] LAYER_GAIN = {0.55, 0.75, 0.55};
    private static final double[] LAYER_PHASE = {0.0, 5.3, 11.7};
    private static final double AMP_BLOCKS = 0.32;

    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);

    private PsiWallRenderer() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!ModConfig.ui.anomalyDistortion || mc.world == null || mc.player == null) {
            return;
        }
        List<TileEntityPsiWall> walls = new ArrayList<>();
        Entity view = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a instanceof TileEntityPsiWall && a.getPos().distanceSq(px, py, pz) < (DRAW_DISTANCE + PsiWallRules.length(a.getRadius())) * (DRAW_DISTANCE + PsiWallRules.length(a.getRadius()))) {
                walls.add((TileEntityPsiWall) a);
            }
        }
        if (walls.isEmpty() || !PsiWallShader.ready()) {
            return;
        }
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        if (w <= 0 || h <= 0) {
            return;
        }
        PROJECTION.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        float pr0 = PROJECTION.get(0);
        float pr5 = PROJECTION.get(5);

        AnomalyDistortionRenderer.captureFrame(w, h);
        double time = (AnomalyClock.nanoTime() / 1.0e9) % 10000.0;

        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(AnomalyDistortionRenderer.sceneTexture());
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE2);
        GlStateManager.bindTexture(AnomalyDistortionRenderer.depthTexture());
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(PsiWallShader.program());
        GL20.glUniform1i(PsiWallShader.uScene, 0);
        GL20.glUniform1i(PsiWallShader.uDepth, 2);
        GL20.glUniform2f(PsiWallShader.uScreen, w, h);
        GL20.glUniform2f(PsiWallShader.uProj, pr0, pr5);
        GL20.glUniform1f(PsiWallShader.uTime, (float) time);
        GL20.glUniform1f(PsiWallShader.uHeight, (float) PsiWallRules.HEIGHT);
        GL20.glUniform1f(PsiWallShader.uAmpBlocks, (float) AMP_BLOCKS);
        for (TileEntityPsiWall wall : walls) {
            drawWall(wall, px, pz);
        }
        GL20.glUseProgram(0);

        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static void drawWall(TileEntityPsiWall wall, double px, double pz) {
        int axis = wall.getAxis();
        double length = PsiWallRules.length(wall.getRadius());
        double cx = wall.getPos().getX() + 0.5;
        double cz = wall.getPos().getZ() + 0.5;
        double y0 = wall.getPos().getY();
        double y1 = y0 + PsiWallRules.HEIGHT;
        long seed = wall.getPos().getX() * 73856093L ^ wall.getPos().getZ() * 19349663L;
        double seedPhase = (seed & 255L) / 25.0;
        GL20.glUniform1f(PsiWallShader.uLength, (float) length);
        Tessellator tess = Tessellator.getInstance();
        for (int layer = 0; layer < LAYER_OFFSET.length; layer++) {
            GL20.glUniform1f(PsiWallShader.uPhase, (float) (LAYER_PHASE[layer] + seedPhase));
            // у стены слои чуть ослабляются рядом с самой стеной, чтобы вплотную не слепило
            GL20.glUniform1f(PsiWallShader.uGain, (float) LAYER_GAIN[layer]);
            double off = LAYER_OFFSET[layer];
            double ax;
            double az;
            double bx;
            double bz;
            if (axis == 0) {
                ax = cx - length * 0.5;
                bx = cx + length * 0.5;
                az = cz + off;
                bz = cz + off;
            } else {
                ax = cx + off;
                bx = cx + off;
                az = cz - length * 0.5;
                bz = cz + length * 0.5;
            }
            BufferBuilder buf = tess.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            buf.pos(ax, y0, az).tex(0.0, 0.0).endVertex();
            buf.pos(bx, y0, bz).tex(length, 0.0).endVertex();
            buf.pos(bx, y1, bz).tex(length, PsiWallRules.HEIGHT).endVertex();
            buf.pos(ax, y1, az).tex(0.0, PsiWallRules.HEIGHT).endVertex();
            tess.draw();
        }
    }
}
