package ru.despitechernobyl.mc.client.anomaly;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.KisselCloud;
import ru.despitechernobyl.core.anomaly.SteamStream;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntitySteam;
import ru.despitechernobyl.mc.config.GameplayConfig;

/**
 * Вид аномалии «Пар»: столб горячего пара из десятков белых клубов-спрайтов ({@link SteamStream}). В покое у земли тянутся редкие тонкие язычки пара, при
 * срабатывании (сообщение {@code STEAM_CHARGE}) давление нарастает: у земли густеет дымка, потом выброс ({@code STEAM_ERUPT}): большие клубы-«удар»
 * разлетаются по земле, столб за 0.35 с вырастает до полной высоты, бьёт несколько секунд и ослабевает: новые клубы рождаются всё слабее, а верх столба ещё летит и
 * тает. Клубы берутся из атласа {@code textures/fx/kissel_cloud.png} (белые, с предумноженной прозрачностью, общий с облаками «Киселя»); яркость по освещению мира
 * (без свечения: ночью пар серый), от дальних клубов к ближним. Все положения гладко зависят от времени ({@link SteamStream}), поэтому на любой частоте кадров
 * нет «слайд-шоу».
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class SteamPlume {

    private static final double DRAW_DISTANCE = 90.0;
    private static final int MAX_QUADS = 260;
    private static final int WISPS = 12;
    private static final double IDLE_LEVEL = 0.07;
    private static final ResourceLocation TEX = new ResourceLocation(Reference.MOD_ID, "textures/fx/kissel_cloud.png");
    private static final double INSET = 0.5 / 512.0;

    private static final class State {
        long chargeStart = Long.MIN_VALUE;
        long eruptStart = Long.MIN_VALUE;
        double burst = 3.5;
        double fade = 2.5;
    }

    private static final class Quad {
        double x;
        double y;
        double z;
        double half;
        double alpha;
        int frame;
        boolean flip;
        float shade;
        double dist2;
    }

    private static final Map<BlockPos, State> STATES = new HashMap<>();
    private static final Quad[] QUADS = new Quad[MAX_QUADS];
    private static int count;
    private static final SteamStream.Puff PUFF = new SteamStream.Puff();

    static {
        for (int i = 0; i < QUADS.length; i++) {
            QUADS[i] = new Quad();
        }
    }

    private SteamPlume() {
    }

    /** Пар набирает давление (вызывается с клиентского потока). */
    static void charge(BlockPos pos) {
        State s = STATES.computeIfAbsent(pos.toImmutable(), k -> new State());
        s.chargeStart = AnomalyClock.nanoTime();
        s.eruptStart = Long.MIN_VALUE;
    }

    /** Пар выбросил струю: {@code burst} секунд в полную силу, {@code fade} секунд ослабевает. */
    static void erupt(BlockPos pos, double burst, double fade) {
        State s = STATES.computeIfAbsent(pos.toImmutable(), k -> new State());
        s.eruptStart = AnomalyClock.nanoTime();
        s.burst = burst;
        s.fade = fade;
    }

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        if (mc.world == null || view == null) {
            return;
        }
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        long now = AnomalyClock.nanoTime();
        double clock = (now / 1.0e9) % 10000.0;
        count = 0;
        boolean any = false;
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (!(a instanceof TileEntitySteam)) {
                continue;
            }
            any = true;
            double dist = Math.sqrt(a.getPos().distanceSq(px, py, pz));
            if (dist - a.getRadius() * 1.5 > DRAW_DISTANCE) {
                continue;
            }
            collect(mc, a, now, clock, px, pz, Math.max(0.0, Math.min(1.0, (DRAW_DISTANCE - dist) / 16.0)));
        }
        if (!any) {
            STATES.clear();
            return;
        }
        STATES.keySet().removeIf(p -> !(mc.world.getTileEntity(p) instanceof TileEntitySteam));
        if (count == 0) {
            return;
        }
        draw(view, px, py, pz, pt);
    }

    private static void collect(Minecraft mc, TileEntityAnomaly a, long now, double clock, double camX, double camZ, double fade) {
        BlockPos pos = a.getPos();
        State st = STATES.get(pos);
        int radius = a.getRadius();
        long seed = pos.getX() * 73856093L ^ pos.getZ() * 19349663L ^ pos.getY() * 83492791L;
        double charge = 0.0;
        double t = -1.0;
        boolean live = false;
        if (st != null && st.eruptStart != Long.MIN_VALUE) {
            t = (now - st.eruptStart) / 1.0e9;
            if (t > st.burst + st.fade + SteamStream.LIFE * 1.4) {
                st.eruptStart = Long.MIN_VALUE;
                st.chargeStart = Long.MIN_VALUE;
                t = -1.0;
            } else {
                live = true;
            }
        } else if (st != null && st.chargeStart != Long.MIN_VALUE) {
            double chargeTime = Math.max(0.1, GameplayConfig.anomaly.steamChargeSeconds);
            double c = (now - st.chargeStart) / 1.0e9 / chargeTime;
            if (c > 2.0) {
                st.chargeStart = Long.MIN_VALUE; // сообщение о выбросе потерялось
            } else {
                charge = Math.min(1.0, c);
                live = true;
            }
        }
        // свет мира в точке над маркером (пар не светится: ночью серый)
        int packed = mc.world.getCombinedLight(pos.up(), 0);
        int light = Math.max((packed >> 4) & 15, ((packed >> 20) & 15) - mc.world.calculateSkylightSubtracted(1.0F));
        float bright = (float) Math.max(0.30, KisselCloud.brightness(light)); // горячий пар заметен и ночью
        double height = 3.4 + 0.1 * radius;
        double halfW = 0.6 + 0.42 * radius;
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        double baseY = pos.getY() + 0.02;
        double burstReach = Math.max(1.5, radius * 0.85);
        // тихие язычки у земли всегда
        for (int i = SteamStream.PUFFS; i < SteamStream.PUFFS + WISPS && count < MAX_QUADS; i++) {
            if (SteamStream.puff(PUFF, seed, i, clock, IDLE_LEVEL, -1.0, 1.0, 1.0)) {
                add(cx + PUFF.x * halfW, baseY + PUFF.y * height, cz + PUFF.z * halfW, PUFF.halfWidth * halfW * 0.7, PUFF.alpha * 0.7 * fade, PUFF, bright, camX, camZ);
            }
        }
        if (!live) {
            return;
        }
        double level = SteamStream.level(charge, t);
        double burst = st.burst;
        double fadeT = st.fade;
        for (int i = 0; i < SteamStream.PUFFS && count < MAX_QUADS; i++) {
            if (SteamStream.puff(PUFF, seed, i, clock, level, t, burst, fadeT)) {
                add(cx + PUFF.x * halfW, baseY + PUFF.y * height, cz + PUFF.z * halfW, PUFF.halfWidth * halfW, PUFF.alpha * 1.0 * fade, PUFF, bright, camX, camZ);
            }
        }
        if (t >= 0.0 && t < SteamStream.BURST_SECONDS) {
            for (int k = 0; k < SteamStream.BURST && count < MAX_QUADS; k++) {
                if (SteamStream.burst(PUFF, seed, k, t)) {
                    add(cx + PUFF.x * burstReach, baseY + PUFF.y * height, cz + PUFF.z * burstReach, PUFF.halfWidth * burstReach * 0.40, PUFF.alpha * fade, PUFF, bright, camX, camZ);
                }
            }
        }
    }

    private static void add(double x, double y, double z, double half, double alpha, SteamStream.Puff p, float bright, double camX, double camZ) {
        if (alpha < 0.004) {
            return;
        }
        Quad q = QUADS[count++];
        q.x = x;
        q.y = y;
        q.z = z;
        q.half = half;
        q.alpha = alpha;
        q.frame = p.frame;
        q.flip = p.flip;
        q.shade = (float) (bright * p.shade);
        double dx = x - camX;
        double dz = z - camZ;
        q.dist2 = dx * dx + dz * dz;
    }

    private static void draw(Entity view, double px, double py, double pz, double pt) {
        // сортировка от дальних к ближним (вставками: клубы почти упорядочены)
        for (int i = 1; i < count; i++) {
            Quad key = QUADS[i];
            int j = i - 1;
            while (j >= 0 && QUADS[j].dist2 < key.dist2) {
                QUADS[j + 1] = QUADS[j];
                j--;
            }
            QUADS[j + 1] = key;
        }
        AnomalyGlow.setCamera(view, pt);
        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.depthMask(false);
        GlStateManager.enableTexture2D();
        Minecraft.getMinecraft().getTextureManager().bindTexture(TEX);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        double rx = AnomalyGlow.rightX;
        double rz = AnomalyGlow.rightZ;
        double ux = AnomalyGlow.upX;
        double uy = AnomalyGlow.upY;
        double uz = AnomalyGlow.upZ;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (int n = 0; n < count; n++) {
            Quad q = QUADS[n];
            double ua = (double) (q.frame % 2) / 2 + INSET;
            double ub = (double) (q.frame % 2 + 1) / 2 - INSET;
            double va = (double) (q.frame / 2) / 2 + INSET;
            double vb = (double) (q.frame / 2 + 1) / 2 - INSET;
            double uL = q.flip ? ub : ua;
            double uR = q.flip ? ua : ub;
            float w = (float) Math.min(1.0, q.alpha);
            float c = w * Math.min(1.0F, q.shade * 1.15F);
            double h = q.half;
            buf.pos(q.x - rx * h - ux * h, q.y - uy * h, q.z - rz * h - uz * h).tex(uL, vb).color(c, c, c, w).endVertex();
            buf.pos(q.x + rx * h - ux * h, q.y - uy * h, q.z + rz * h - uz * h).tex(uR, vb).color(c, c, c, w).endVertex();
            buf.pos(q.x + rx * h + ux * h, q.y + uy * h, q.z + rz * h + uz * h).tex(uR, va).color(c, c, c, w).endVertex();
            buf.pos(q.x - rx * h + ux * h, q.y + uy * h, q.z - rz * h + uz * h).tex(uL, va).color(c, c, c, w).endVertex();
        }
        tess.draw();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }
}
