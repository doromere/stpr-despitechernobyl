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
import ru.despitechernobyl.mc.anomaly.TileEntityPsiWall;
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
        Item held = player.getHeldItemMainhand().getItem();
        Item heldOff = player.getHeldItemOffhand().getItem();
        boolean show = player.isCreative() || held == marker || heldOff == marker || held == vortexMarker || heldOff == vortexMarker
                || held == electraMarker || heldOff == electraMarker || held == fryMarker || heldOff == fryMarker
                || held == whirlMarker || heldOff == whirlMarker || held == kisselMarker || heldOff == kisselMarker
                || held == kisselCyanMarker || heldOff == kisselCyanMarker || held == fuzzMarker || heldOff == fuzzMarker
                || held == plasmaMarker || heldOff == plasmaMarker || held == psiWallMarker || heldOff == psiWallMarker;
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
            if (a instanceof TileEntityPsiWall) { // пси-стена: прямоугольник по контуру стены (не цилиндр)
                double[] f = ru.despitechernobyl.core.anomaly.PsiWallRules.footprint(((TileEntityPsiWall) a).getAxis(), cx, cz, a.getRadius());
                wallBox(f, a.getPos().getY(), a.getPos().getY() + ru.despitechernobyl.core.anomaly.PsiWallRules.HEIGHT, 0.75F, 0.5F, 1.0F);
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
