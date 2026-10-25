package ru.despitechernobyl.mc.client.anomaly;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.ElectraRules;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;

/**
 * Молнии аномалии «Электра». Рисуются ломаными линиями со свечением (два прохода: широкая бледно-синяя и тонкая почти белая сердцевина):
 * в покое изредка коротко дёргается маленькая дуга у земли, при зарядке короткие дуги чаще и длиннее, при разряде из точки над центром
 * бьют несколько молний в землю по всей зоне и гаснут за долю секунды. Форма молнии меняется каждые пару кадров (мерцание).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class ElectraArcs {

    /** Сколько секунд видны молнии разряда. */
    private static final double BURST_SECONDS = 0.45;
    private static final double DRAW_DISTANCE = 64.0;
    private static final double IDLE_PERIOD = 2.4;
    private static final double IDLE_FLASH = 0.14;

    private static final class Burst {
        final BlockPos pos;
        final int radius;
        final long start;
        final long seed;

        Burst(BlockPos pos, int radius) {
            this.pos = pos;
            this.radius = radius;
            this.start = System.nanoTime();
            this.seed = this.start ^ pos.toLong();
        }
    }

    private static final List<Burst> BURSTS = new ArrayList<>();
    /** Положение камеры в этом кадре: ленты молний поворачиваются к ней лицом. */
    private static double camX;
    private static double camY;
    private static double camZ;

    private ElectraArcs() {
    }

    /** Электра в {@code pos} ударила: запускаем молнии (вызывается с клиентского потока). */
    static void discharge(BlockPos pos, int radius) {
        BURSTS.add(new Burst(pos.toImmutable(), radius));
    }

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        if (mc.world == null || view == null) {
            return;
        }
        List<TileEntityAnomaly> electras = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() == TileEntityAnomaly.Kind.ELECTRA) {
                electras.add(a);
            }
        }
        if (electras.isEmpty() && BURSTS.isEmpty()) {
            return;
        }
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        camX = px;
        camY = py + view.getEyeHeight();
        camZ = pz;
        long now = System.nanoTime();
        double time = now / 1.0e9;

        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.depthMask(false);

        for (TileEntityAnomaly a : electras) {
            BlockPos pos = a.getPos();
            if (pos.distanceSq(px, py, pz) > DRAW_DISTANCE * DRAW_DISTANCE) {
                continue;
            }
            double charge = AnomalyEffects.electraCharge(pos);
            double cx = pos.getX() + 0.5;
            double cy = pos.getY() + 0.05;
            double cz = pos.getZ() + 0.5;
            if (charge > 0.0) {
                // зарядка: короткие дуги между точками на земле, чем дольше, тем их больше
                long frame = (long) (time * 24.0);
                int count = 1 + (int) (charge * 4.0);
                for (int i = 0; i < count; i++) {
                    Random rng = new Random(frame * 7919L + i * 104729L + pos.toLong());
                    double[] from = groundPoint(rng, cx, cz, a.getRadius());
                    double ang = rng.nextDouble() * Math.PI * 2.0;
                    double len = 0.8 + rng.nextDouble() * (0.8 + charge * 1.6);
                    double[] to = {from[0] + Math.cos(ang) * len, from[1] + Math.sin(ang) * len};
                    bolt(rng, from[0], cy, from[1], to[0], cy + 0.05, to[1], 6, 0.18, (float) (0.35 + 0.5 * charge));
                }
            } else {
                // покой: изредка короткая слабая дуга у земли
                double u = ((time + (pos.getX() * 0.37 + pos.getZ() * 0.61)) % IDLE_PERIOD + IDLE_PERIOD) % IDLE_PERIOD;
                if (u < IDLE_FLASH) {
                    long cycle = (long) ((time + (pos.getX() * 0.37 + pos.getZ() * 0.61)) / IDLE_PERIOD);
                    Random rng = new Random(cycle * 31L + pos.toLong());
                    double[] from = groundPoint(rng, cx, cz, a.getRadius());
                    double ang = rng.nextDouble() * Math.PI * 2.0;
                    double len = 0.6 + rng.nextDouble() * 0.9;
                    Random jitter = new Random((long) (time * 40.0) * 13L + pos.toLong());
                    bolt(jitter, from[0], cy, from[1], from[0] + Math.cos(ang) * len, cy + 0.05, from[1] + Math.sin(ang) * len, 5, 0.12,
                            (float) (0.55 * (1.0 - u / IDLE_FLASH)));
                }
            }
        }

        for (Iterator<Burst> it = BURSTS.iterator(); it.hasNext(); ) {
            Burst b = it.next();
            double t = (now - b.start) / 1.0e9;
            if (t > BURST_SECONDS) {
                it.remove();
                continue;
            }
            float fade = (float) (1.0 - t / BURST_SECONDS);
            long frame = (long) (t * 30.0);
            double cx = b.pos.getX() + 0.5;
            double cy = b.pos.getY() + 0.05;
            double cz = b.pos.getZ() + 0.5;
            int arcs = ElectraRules.arcCount(b.radius);
            for (int i = 0; i < arcs; i++) {
                Random rng = new Random(b.seed + i * 7919L + frame * 104729L);
                // точка попадания: первые несколько молний ровно по кольцу, остальные в случайных местах зоны
                double ang = (i + rng.nextDouble() * 0.6) * (Math.PI * 2.0 / arcs);
                double dist = Math.sqrt(0.1 + 0.9 * rng.nextDouble()) * b.radius;
                double tx = cx + Math.cos(ang) * dist;
                double tz = cz + Math.sin(ang) * dist;
                bolt(rng, cx + (rng.nextDouble() - 0.5) * 0.4, cy + ElectraRules.ZONE_HEIGHT + 1.0, cz + (rng.nextDouble() - 0.5) * 0.4,
                        tx, cy, tz, 10, 0.35, fade);
            }
        }

        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** Случайная точка в круге зоны (x, z). */
    private static double[] groundPoint(Random rng, double cx, double cz, int radius) {
        double ang = rng.nextDouble() * Math.PI * 2.0;
        double dist = Math.sqrt(rng.nextDouble()) * radius;
        return new double[] {cx + Math.cos(ang) * dist, cz + Math.sin(ang) * dist};
    }

    /** Ломаная молния от точки к точке: {@code segments} звеньев, каждая вершина смещена вбок (меньше у концов); два прохода, свечение и сердцевина. */
    private static void bolt(Random rng, double x0, double y0, double z0, double x1, double y1, double z1, int segments, double spread, float alpha) {
        double[][] pts = new double[segments + 1][3];
        for (int i = 0; i <= segments; i++) {
            double f = (double) i / segments;
            double edge = Math.sin(f * Math.PI); // 0 на концах, 1 в середине
            pts[i][0] = x0 + (x1 - x0) * f + (rng.nextDouble() - 0.5) * 2.0 * spread * edge;
            pts[i][1] = y0 + (y1 - y0) * f + (rng.nextDouble() - 0.5) * spread * edge;
            pts[i][2] = z0 + (z1 - z0) * f + (rng.nextDouble() - 0.5) * 2.0 * spread * edge;
        }
        strip(pts, 0.10, 0.35F, 0.6F, 1.0F, alpha * 0.28F);
        strip(pts, 0.03, 0.88F, 0.95F, 1.0F, alpha);
    }

    /**
     * Лента вдоль ломаной шириной {@code half × 2} блоков, повёрнутая лицом к камере (линии OpenGL на части драйверов всегда в один пиксель,
     * поэтому молнии рисуем четырёхугольниками). На стыках звеньев смещения усредняются.
     */
    private static void strip(double[][] pts, double half, float r, float g, float b, float a) {
        int n = pts.length;
        double[][] side = new double[n][3];
        for (int i = 0; i < n; i++) {
            double[] p0 = pts[Math.max(0, i - 1)];
            double[] p1 = pts[Math.min(n - 1, i + 1)];
            double dx = p1[0] - p0[0];
            double dy = p1[1] - p0[1];
            double dz = p1[2] - p0[2];
            double vx = camX - pts[i][0];
            double vy = camY - pts[i][1];
            double vz = camZ - pts[i][2];
            // боковой вектор: направление звена × направление на камеру
            double sx = dy * vz - dz * vy;
            double sy = dz * vx - dx * vz;
            double sz = dx * vy - dy * vx;
            double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (len < 1.0e-9) {
                sx = 1.0;
                sy = 0.0;
                sz = 0.0;
                len = 1.0;
            }
            side[i][0] = sx / len * half;
            side[i][1] = sy / len * half;
            side[i][2] = sz / len * half;
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < n - 1; i++) {
            buf.pos(pts[i][0] - side[i][0], pts[i][1] - side[i][1], pts[i][2] - side[i][2]).color(r, g, b, a).endVertex();
            buf.pos(pts[i][0] + side[i][0], pts[i][1] + side[i][1], pts[i][2] + side[i][2]).color(r, g, b, a).endVertex();
            buf.pos(pts[i + 1][0] + side[i + 1][0], pts[i + 1][1] + side[i + 1][1], pts[i + 1][2] + side[i + 1][2]).color(r, g, b, a).endVertex();
            buf.pos(pts[i + 1][0] - side[i + 1][0], pts[i + 1][1] - side[i + 1][1], pts[i + 1][2] - side[i + 1][2]).color(r, g, b, a).endVertex();
        }
        tess.draw();
    }
}
