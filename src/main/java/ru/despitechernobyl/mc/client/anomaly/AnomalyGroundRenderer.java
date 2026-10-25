package ru.despitechernobyl.mc.client.anomaly;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Тёмное пятно на земле в центре «Воронки» (по описанию в энциклопедии: «характерное тёмное пятно на земле в центре»): мягкое пятно с неровным
 * краем, темнеющее при зарядке. Само «сердце» воронки (тёмное ядро, светящееся кольцо, рукава света) рисует шейдер в AnomalyDistortionRenderer.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class AnomalyGroundRenderer {

    private static final int SEGMENTS = 40;
    private static final double DRAW_DISTANCE = 96.0;

    private AnomalyGroundRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null || !ModConfig.ui.anomalyDistortion) {
            return;
        }
        java.util.List<TileEntityAnomaly> list = AnomalyRegistry.anomaliesIn(mc.world);
        boolean any = false;
        for (TileEntityAnomaly a : list) {
            if (a.getKind() == TileEntityAnomaly.Kind.VORTEX) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }
        double pt = event.getPartialTicks();
        double px = player.lastTickPosX + (player.posX - player.lastTickPosX) * pt;
        double py = player.lastTickPosY + (player.posY - player.lastTickPosY) * pt;
        double pz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * pt;
        double time = (System.nanoTime() / 1.0e9) % 100000.0;
        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.enablePolygonOffset();
        GlStateManager.doPolygonOffset(-2.0F, -2.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        for (TileEntityAnomaly a : list) {
            if (a.getKind() != TileEntityAnomaly.Kind.VORTEX || a.getPos().distanceSq(player.getPosition()) > DRAW_DISTANCE * DRAW_DISTANCE) {
                continue;
            }
            double charge = AnomalyEffects.chargeLevel(a.getPos());
            double cx = a.getPos().getX() + 0.5;
            double cz = a.getPos().getZ() + 0.5;
            double y = a.getPos().getY() + 0.02;
            double r = 0.9 + 0.3 * a.getRadius();
            spot(cx, y, cz, r, time, charge);
        }
        GlStateManager.disableBlend();
        GlStateManager.doPolygonOffset(0.0F, 0.0F);
        GlStateManager.disablePolygonOffset();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    /** Мягкое тёмное пятно: в центре плотное, к краю прозрачное, край слегка волнистый. */
    private static void spot(double cx, double y, double cz, double r, double time, double charge) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        float core = (float) (0.60 + 0.25 * charge);
        buf.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(cx, y, cz).color(0.04F, 0.02F, 0.06F, core).endVertex();
        for (int i = 0; i <= SEGMENTS; i++) {
            double ang = 2.0 * Math.PI * i / SEGMENTS;
            double wobble = 1.0 + 0.10 * Math.sin(ang * 5.0 + time * 0.8) + 0.06 * Math.sin(ang * 3.0 - time * 0.5);
            buf.pos(cx + Math.cos(ang) * r * wobble, y, cz + Math.sin(ang) * r * wobble).color(0.04F, 0.02F, 0.06F, 0.0F).endVertex();
        }
        tess.draw();
    }
}
