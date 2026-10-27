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
import ru.despitechernobyl.core.anomaly.FryRules;
import ru.despitechernobyl.core.anomaly.KisselRules;
import ru.despitechernobyl.core.anomaly.WhirlRules;
import ru.despitechernobyl.core.anomaly.SpringboardRules;
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityFuzz;
import ru.despitechernobyl.mc.anomaly.TileEntityBubbleExit;
import ru.despitechernobyl.mc.anomaly.TileEntityPendulum;
import ru.despitechernobyl.mc.anomaly.TileEntityPsiWall;
import ru.despitechernobyl.mc.anomaly.TileEntitySpaceBubble;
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
        Item vortexMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_VORTEX);
        Item electraMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_ELECTRA);
        Item fryMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_FRY);
        Item whirlMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_WHIRL);
        Item kisselMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_KISSEL);
        Item kisselCyanMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_KISSEL_CYAN);
        Item fuzzMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_FUZZ);
        Item plasmaMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_PLASMA);
        Item psiWallMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_PSI_WALL);
        Item bubbleMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_BUBBLE);
        Item pendulumMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_PENDULUM);
        Item steamMarker = Item.getItemFromBlock(ModBlocks.ANOMALY_STEAM);
        Item bubbleExitMarker = Item.getItemFromBlock(ModBlocks.BUBBLE_EXIT);
        Item held = player.getHeldItemMainhand().getItem();
        Item heldOff = player.getHeldItemOffhand().getItem();
        boolean show = player.isCreative() || held == marker || heldOff == marker || held == vortexMarker || heldOff == vortexMarker
                || held == electraMarker || heldOff == electraMarker || held == fryMarker || heldOff == fryMarker
                || held == whirlMarker || heldOff == whirlMarker || held == kisselMarker || heldOff == kisselMarker
                || held == kisselCyanMarker || heldOff == kisselCyanMarker || held == fuzzMarker || heldOff == fuzzMarker
                || held == plasmaMarker || heldOff == plasmaMarker || held == psiWallMarker || heldOff == psiWallMarker
                || held == pendulumMarker || heldOff == pendulumMarker || held == steamMarker || heldOff == steamMarker || held == bubbleMarker || heldOff == bubbleMarker || held == bubbleExitMarker || heldOff == bubbleExitMarker
                || held == ru.despitechernobyl.mc.init.ModItems.BUBBLE_LINKER || heldOff == ru.despitechernobyl.mc.init.ModItems.BUBBLE_LINKER;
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
            if (a instanceof TileEntityPendulum) { // маятник: прямоугольник полосы и стрелка вдоль неё
                TileEntityPendulum pend = (TileEntityPendulum) a;
                double[] f = ru.despitechernobyl.core.anomaly.PendulumRules.footprint(pend.getAxis(), cx, cz, a.getRadius(), pend.getWidth());
                wallBox(f, a.getPos().getY() - ru.despitechernobyl.core.anomaly.PendulumRules.ZONE_DEPTH, a.getPos().getY() + ru.despitechernobyl.core.anomaly.PendulumRules.ZONE_HEIGHT, 1.0F, 0.75F, 0.3F);
                double dx = pend.getAxis() == 0 ? 1.0 : 0.0;
                double dz = pend.getAxis() == 0 ? 0.0 : 1.0;
                arrow(cx - dx * 0.5, a.getPos().getY() + 0.3, cz - dz * 0.5, dx, dz, 1.0F, 0.75F, 0.3F);
                continue;
            }
            if (a instanceof TileEntityBubbleExit) { // выход пузыря: небольшое кольцо и стрелка, куда будет смотреть вышедший
                float yaw = ((TileEntityBubbleExit) a).getYaw();
                double ax = -Math.sin(Math.toRadians(yaw));
                double az = Math.cos(Math.toRadians(yaw));
                double ey = a.getPos().getY() + 0.05;
                ring(cx, ey, cz, 0.5, 0.6F, 0.95F, 1.0F);
                ring(cx, ey + 1.8, cz, 0.5, 0.6F, 0.95F, 1.0F);
                arrow(cx, ey + 0.9, cz, ax, az, 0.6F, 0.95F, 1.0F);
                continue;
            }
            if (a instanceof TileEntitySpaceBubble) { // пузырь: контур шара и линия до выхода (голубая, красная если выхода нет на месте)
                TileEntitySpaceBubble bubble = (TileEntitySpaceBubble) a;
                double br = ru.despitechernobyl.core.anomaly.SpaceBubbleRules.ballRadius(bubble.getRadius());
                double by = a.getPos().getY() + ru.despitechernobyl.core.anomaly.SpaceBubbleRules.centerHeight(bubble.getRadius());
                ring(cx, by, cz, br, 0.7F, 0.9F, 1.0F);
                vring(cx, by, cz, br, 0.0, 0.7F, 0.9F, 1.0F);
                vring(cx, by, cz, br, Math.PI * 0.5, 0.7F, 0.9F, 1.0F);
                net.minecraft.util.math.BlockPos t = bubble.getTarget();
                if (t != null) {
                    boolean ok = mc.world.getTileEntity(t) instanceof TileEntityBubbleExit;
                    line(cx, by, cz, t.getX() + 0.5, t.getY() + 0.9, t.getZ() + 0.5, ok ? 0.4F : 1.0F, ok ? 0.95F : 0.2F, ok ? 1.0F : 0.2F);
                }
                continue;
            }
            if (a instanceof TileEntityPsiWall) { // пси-стена: прямоугольник по контуру стены (не цилиндр)
                double[] f = ru.despitechernobyl.core.anomaly.PsiWallRules.footprint(((TileEntityPsiWall) a).getAxis(), cx, cz, a.getRadius());
                wallBox(f, a.getPos().getY(), a.getPos().getY() + ((TileEntityPsiWall) a).getHeight(), 0.9F, 0.9F, 1.0F);
                continue;
            }
            double y0 = a.getPos().getY() - SpringboardRules.ZONE_DEPTH;
            double y1 = a.getPos().getY() + zoneHeight(a.getKind()); // у жарки и карусели зона выше
            if (a.getKind() == TileEntityAnomaly.Kind.PLASMA) { // шар парит над землёй: зона выше
                y1 = a.getPos().getY() + ru.despitechernobyl.core.anomaly.PlasmaRules.zoneHeight(a.getRadius());
            }
            if (a instanceof TileEntityFuzz) { // пух свисает с потолка вниз: зона от нижнего конца до верхней грани маркера
                y0 = ((TileEntityFuzz) a).bottom();
                y1 = ((TileEntityFuzz) a).top();
                columnLines(cx, y0, y1, cz, a.getRadius(), 1.0F, 0.65F, 0.15F);
            }
            ring(cx, y0, cz, a.getRadius(), 1.0F, 0.65F, 0.15F);
            ring(cx, y1, cz, a.getRadius(), 1.0F, 0.65F, 0.15F);
            if (a.getKind() == TileEntityAnomaly.Kind.VORTEX) {
                // синее кольцо: докуда воронка втягивает; красное: смертельное ядро
                double pull = VortexRules.pullRadius(a.getRadius(), GameplayConfig.anomaly.vortexPullRadiusScale);
                double core = VortexRules.coreRadius(a.getRadius(), GameplayConfig.anomaly.vortexCoreRadius);
                ring(cx, a.getPos().getY() + 0.05, cz, pull, 0.35F, 0.6F, 1.0F);
                ring(cx, a.getPos().getY() + 0.05, cz, core, 1.0F, 0.2F, 0.2F);
            }
        }
        GL11.glLineWidth(1.0F);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    private static double zoneHeight(TileEntityAnomaly.Kind kind) {
        switch (kind) {
            case FRY:
                return FryRules.ZONE_HEIGHT;
            case WHIRL:
                return WhirlRules.ZONE_HEIGHT;
            case KISSEL:
                return KisselRules.ZONE_HEIGHT;
            case STEAM:
                return ru.despitechernobyl.core.anomaly.SteamRules.ZONE_HEIGHT;
            default:
                return SpringboardRules.ZONE_HEIGHT;
        }
    }

    /** Четыре вертикальные линии по краю столба (чтобы строитель видел, докуда свисает пух). */
    private static void columnLines(double cx, double y0, double y1, double cz, double r, float red, float green, float blue) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 4; i++) {
            double ang = Math.PI * 0.5 * i;
            double x = cx + Math.cos(ang) * r;
            double z = cz + Math.sin(ang) * r;
            buf.pos(x, y0, z).color(red, green, blue, 0.9F).endVertex();
            buf.pos(x, y1, z).color(red, green, blue, 0.9F).endVertex();
        }
        tess.draw();
    }

    /** Контур стены: прямоугольник внизу и вверху и четыре вертикальные линии по углам. */
    private static void wallBox(double[] f, double y0, double y1, float red, float green, float blue) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        for (double y : new double[] {y0, y1}) {
            buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
            buf.pos(f[0], y, f[1]).color(red, green, blue, 0.9F).endVertex();
            buf.pos(f[2], y, f[1]).color(red, green, blue, 0.9F).endVertex();
            buf.pos(f[2], y, f[3]).color(red, green, blue, 0.9F).endVertex();
            buf.pos(f[0], y, f[3]).color(red, green, blue, 0.9F).endVertex();
            buf.pos(f[0], y, f[1]).color(red, green, blue, 0.9F).endVertex();
            tess.draw();
        }
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        double[][] corners = {{f[0], f[1]}, {f[2], f[1]}, {f[2], f[3]}, {f[0], f[3]}};
        for (double[] c : corners) {
            buf.pos(c[0], y0, c[1]).color(red, green, blue, 0.9F).endVertex();
            buf.pos(c[0], y1, c[1]).color(red, green, blue, 0.9F).endVertex();
        }
        tess.draw();
    }

    /** Вертикальное кольцо (шар сбоку): {@code turn} поворот вокруг вертикали. */
    private static void vring(double cx, double cy, double cz, double r, double turn, float red, float green, float blue) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= SEGMENTS; i++) {
            double ang = 2.0 * Math.PI * i / SEGMENTS;
            double h = Math.cos(ang) * r;
            buf.pos(cx + Math.sin(ang) * r * Math.cos(turn), cy + h, cz + Math.sin(ang) * r * Math.sin(turn)).color(red, green, blue, 0.9F).endVertex();
        }
        tess.draw();
    }

    private static void line(double x0, double y0, double z0, double x1, double y1, double z1, float red, float green, float blue) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(x0, y0, z0).color(red, green, blue, 0.9F).endVertex();
        buf.pos(x1, y1, z1).color(red, green, blue, 0.9F).endVertex();
        tess.draw();
    }

    /** Стрелка из точки в горизонтальном направлении {@code (dx, dz)} длиной 1 блок с «наконечником». */
    private static void arrow(double x, double y, double z, double dx, double dz, float red, float green, float blue) {
        double ex = x + dx;
        double ez = z + dz;
        line(x, y, z, ex, y, ez, red, green, blue);
        line(ex, y, ez, ex - dx * 0.3 - dz * 0.18, y, ez - dz * 0.3 + dx * 0.18, red, green, blue);
        line(ex, y, ez, ex - dx * 0.3 + dz * 0.18, y, ez - dz * 0.3 - dx * 0.18, red, green, blue);
    }

    private static void ring(double cx, double y, double cz, double r, float red, float green, float blue) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= SEGMENTS; i++) {
            double ang = 2.0 * Math.PI * i / SEGMENTS;
            buf.pos(cx + Math.cos(ang) * r, y, cz + Math.sin(ang) * r).color(red, green, blue, 0.9F).endVertex();
        }
        tess.draw();
    }
}
