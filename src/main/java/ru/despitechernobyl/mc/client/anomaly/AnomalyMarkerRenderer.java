package ru.despitechernobyl.mc.client.anomaly;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.SpringboardRules;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.init.ModBlocks;

/**
 * Помощь строителю: в творческом режиме (или с маркером в руке) вокруг аномалии рисуется оранжевый цилиндр её зоны срабатывания
 * (кольцо на земле и кольцо сверху), чтобы видеть, где она сработает. Игрокам в обычном режиме эта разметка не видна.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class AnomalyMarkerRenderer {

    private static final int SEGMENTS = 48;

    private AnomalyMarkerRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null) {
            return;
        }
        Item marker = Item.getItemFromBlock(ModBlocks.ANOMALY_SPRINGBOARD);
        boolean show = player.isCreative() || player.getHeldItemMainhand().getItem() == marker || player.getHeldItemOffhand().getItem() == marker;
        if (!show) {
            return;
        }
        java.util.List<TileEntityAnomaly> list = AnomalyRegistry.anomaliesIn(mc.world);
        if (list.isEmpty()) {
            return;
        }
        double pt = event.getPartialTicks();
        double px = player.lastTickPosX + (player.posX - player.lastTickPosX) * pt;
        double py = player.lastTickPosY + (player.posY - player.lastTickPosY) * pt;
        double pz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * pt;
        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GL11.glLineWidth(3.0F);
        for (TileEntityAnomaly a : list) {
            double cx = a.getPos().getX() + 0.5;
            double cz = a.getPos().getZ() + 0.5;
            double y0 = a.getPos().getY() - SpringboardRules.ZONE_DEPTH;
            double y1 = a.getPos().getY() + SpringboardRules.ZONE_HEIGHT;
            ring(cx, y0, cz, a.getRadius());
            ring(cx, y1, cz, a.getRadius());
        }
        GL11.glLineWidth(1.0F);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    private static void ring(double cx, double y, double cz, double r) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= SEGMENTS; i++) {
            double ang = 2.0 * Math.PI * i / SEGMENTS;
            buf.pos(cx + Math.cos(ang) * r, y, cz + Math.sin(ang) * r).color(1.0F, 0.65F, 0.15F, 0.9F).endVertex();
        }
        tess.draw();
    }
}
