package ru.despitechernobyl.mc.client.radiation;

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
import ru.despitechernobyl.mc.init.ModBlocks;
import ru.despitechernobyl.mc.radiation.RadiationZoneRegistry;
import ru.despitechernobyl.mc.radiation.TileEntityRadiationZone;

/**
 * Рисует зоны радиации сеткой окружностей, чтобы строитель карты видел их размер: внешняя сфера цвета уровня (1 зелёный ... 5 красный)
 * и внутреннее ядро с полной силой. Видно только в творческом режиме или с маркером в руке.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class RadiationZoneRenderer {

    private static final int SEGMENTS = 72;
    private static final float[][] COLORS = {
            {0.20F, 0.90F, 0.30F}, {0.65F, 0.90F, 0.20F}, {0.95F, 0.80F, 0.15F}, {0.95F, 0.50F, 0.15F}, {0.95F, 0.20F, 0.20F}};

    /** Токсичные зоны (химия) рисуются бирюзово-фиолетовым, чтобы отличать от радиации. */
    private static final float[][] COLORS_CHEMICAL = {
            {0.30F, 0.85F, 0.75F}, {0.35F, 0.75F, 0.90F}, {0.45F, 0.60F, 0.95F}, {0.65F, 0.45F, 0.95F}, {0.85F, 0.30F, 0.95F}};

    /** Пси-зоны рисуются фиолетово-розовым. */
    private static final float[][] COLORS_PSI = {
            {0.75F, 0.60F, 0.95F}, {0.80F, 0.50F, 0.95F}, {0.88F, 0.40F, 0.92F}, {0.95F, 0.35F, 0.80F}, {0.98F, 0.30F, 0.60F}};

    /** Горячие зоны (жар) рисуются от жёлтого к красно-оранжевому с белым оттенком на слабых уровнях. */
    private static final float[][] COLORS_THERMAL = {
            {1.00F, 0.85F, 0.45F}, {1.00F, 0.70F, 0.30F}, {1.00F, 0.55F, 0.20F}, {1.00F, 0.38F, 0.12F}, {1.00F, 0.22F, 0.10F}};

    private RadiationZoneRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null) {
            return;
        }
        Item marker = Item.getItemFromBlock(ModBlocks.RADIATION_ZONE);
        boolean show = player.isCreative() || player.getHeldItemMainhand().getItem() == marker || player.getHeldItemOffhand().getItem() == marker;
        if (!show) {
            return;
        }
        java.util.List<TileEntityRadiationZone> zones = RadiationZoneRegistry.zonesIn(mc.world);
        if (zones.isEmpty()) {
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
        GL11.glLineWidth(3.5F);
        for (TileEntityRadiationZone z : zones) {
            double cx = z.getPos().getX() + 0.5;
            double cy = z.getPos().getY() + 0.5;
            double cz = z.getPos().getZ() + 0.5;
            double dist = Math.sqrt((cx - px) * (cx - px) + (cy - py) * (cy - py) + (cz - pz) * (cz - pz));
            if (dist > z.getRadius() + 256.0) {
                continue;
            }
            float[] c = (z.getHazard() == ru.despitechernobyl.core.radiation.HazardType.CHEMICAL ? COLORS_CHEMICAL
                    : z.getHazard() == ru.despitechernobyl.core.radiation.HazardType.PSIONIC ? COLORS_PSI
                    : z.getHazard() == ru.despitechernobyl.core.radiation.HazardType.THERMAL ? COLORS_THERMAL : COLORS)[Math.max(0, Math.min(4, z.getLevel() - 1))];
            sphere(cx, cy, cz, z.getRadius(), c[0], c[1], c[2], 1.0F);
            sphere(cx, cy, cz, z.getRadius() * 0.5, c[0], c[1], c[2], 0.5F);
            box(cx, cy, cz, 0.25, 1.0F, 1.0F, 1.0F, 0.9F);
        }
        GL11.glLineWidth(1.0F);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    /** Сфера из трёх больших окружностей и двух «параллелей». */
    private static void sphere(double cx, double cy, double cz, double r, float cr, float cg, float cb, float a) {
        circle(cx, cy, cz, r, 0, cr, cg, cb, a);
        circle(cx, cy, cz, r, 1, cr, cg, cb, a);
        circle(cx, cy, cz, r, 2, cr, cg, cb, a);
        double h = r * 0.6;
        double rr = Math.sqrt(r * r - h * h);
        circle(cx, cy + h, cz, rr, 1, cr, cg, cb, a * 0.6F);
        circle(cx, cy - h, cz, rr, 1, cr, cg, cb, a * 0.6F);
    }

    /** axis: 0 = окружность в плоскости YZ, 1 = горизонтальная (XZ), 2 = в плоскости XY. */
    private static void circle(double cx, double cy, double cz, double r, int axis, float cr, float cg, float cb, float a) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= SEGMENTS; i++) {
            double ang = 2.0 * Math.PI * i / SEGMENTS;
            double u = Math.cos(ang) * r;
            double v = Math.sin(ang) * r;
            double x = cx;
            double y = cy;
            double z = cz;
            if (axis == 0) {
                y += u;
                z += v;
            } else if (axis == 1) {
                x += u;
                z += v;
            } else {
                x += u;
                y += v;
            }
            buf.pos(x, y, z).color(cr, cg, cb, a).endVertex();
        }
        tess.draw();
    }

    private static void box(double cx, double cy, double cz, double h, float cr, float cg, float cb, float a) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        double[] s = {-h, h};
        for (double x : s) {
            for (double y : s) {
                line(buf, cx + x, cy + y, cz - h, cx + x, cy + y, cz + h, cr, cg, cb, a);
            }
        }
        for (double x : s) {
            for (double z : s) {
                line(buf, cx + x, cy - h, cz + z, cx + x, cy + h, cz + z, cr, cg, cb, a);
            }
        }
        for (double y : s) {
            for (double z : s) {
                line(buf, cx - h, cy + y, cz + z, cx + h, cy + y, cz + z, cr, cg, cb, a);
            }
        }
        tess.draw();
    }

    private static void line(BufferBuilder buf, double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float a) {
        buf.pos(x0, y0, z0).color(r, g, b, a).endVertex();
        buf.pos(x1, y1, z1).color(r, g, b, a).endVertex();
    }
}
