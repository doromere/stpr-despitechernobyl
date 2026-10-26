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
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.WhirlLook;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Вид аномалии «Карусель» по видео-референсу автора (Stalker: Shadow of Chernobyl). Ритм и формулы считает {@link WhirlLook} (без Minecraft,
 * с тестами), здесь рисование:
 * <ul>
 * <li><b>Купол:</b> полупрозрачная сплюснутая полусфера над землёй. У каждой точки яркость и цвет зависят от угла, под которым её видно
 * (как у мыльного пузыря): в середине лёгкая бирюзовая дымка, к краю она переходит в тонкий жёлто-оранжевый светящийся ободок. У земли яркая
 * линия, в центре маленькая яркая точка. Картинку внутри купола закручивает и размазывает шейдер искажения ({@link AnomalyDistortionRenderer}
 * по {@link #swirl}).</li>
 * <li><b>Кручение:</b> купол ярче, ободок пульсирует, закрутка сильнее (пыль и листья добавляет {@link AnomalyEffects}).</li>
 * <li><b>Бросок:</b> вспыхивает серо-белый шар со светло-серым краем ({@code textures/fx/whirl_flash.png}, рисует {@code tools/gen_whirl_textures.py}),
 * разлетаются тёмные обломки, земля и предметы вокруг на мгновение освещены (шейдер {@link AnomalyLightShader}); купол почти исчезает и за
 * несколько секунд возвращается.</li>
 * </ul>
 * Всё по времени, без случайных перебросов по кадрам. Шейдерное (закрутка, свет вспышки) отключается вместе с {@code ui.anomalyDistortion}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class WhirlDome {

    private static final double DRAW_DISTANCE = 72.0;
    private static final int RINGS = 8;
    private static final int SEGMENTS = 28;
    /** Если сообщение о броске потерялось, кручение «заканчивается» само через столько секунд после ожидаемого конца. */
    private static final double SPIN_GRACE_SECONDS = 3.0;
    private static final ResourceLocation TEX_FLASH = new ResourceLocation(Reference.MOD_ID, "textures/fx/whirl_flash.png");
    private static final ResourceLocation TEX_GLOW = new ResourceLocation(Reference.MOD_ID, "textures/fx/whirl_glow.png");

    private static final class Spin {
        final BlockPos pos;
        final long start;
        final double seconds;

        Spin(BlockPos pos, double seconds) {
            this.pos = pos;
            this.start = AnomalyClock.nanoTime();
            this.seconds = seconds;
        }
    }

    private static final class Throw {
        final BlockPos pos;
        final long start;

        Throw(BlockPos pos) {
            this.pos = pos;
            this.start = AnomalyClock.nanoTime();
        }
    }

    /** Что рисуем для одной карусели в этом кадре. */
    private static final class Fx {
        TileEntityAnomaly tile;
        BlockPos pos;
        int radius;
        double cx;
        double cy;
        double cz;
        double domeRadius;
        double domeHeight;
        double dist;
        double prox;
        double s = -1.0;
        double t = -1.0;
        double time;
        double dome;
        double rim;
        long seed;
    }

    private static final List<Spin> SPINS = new ArrayList<>();
    private static final List<Throw> THROWS = new ArrayList<>();
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);
    private static final WhirlLook.Speck SPECK = new WhirlLook.Speck();
    private static double camX;
    private static double camY;
    private static double camZ;

    private WhirlDome() {
    }

    // ---------- состояние для других классов

    /** Карусель в {@code pos} начала крутить на {@code seconds} секунд (вызывается с клиентского потока). */
    static void spin(BlockPos pos, double seconds) {
        clear(pos);
        SPINS.add(new Spin(pos.toImmutable(), seconds));
    }

    /** Карусель в {@code pos} швырнула всех: вспышка и обломки. */
    static void thrown(BlockPos pos) {
        clear(pos);
        THROWS.add(new Throw(pos.toImmutable()));
    }

    private static void clear(BlockPos pos) {
        for (int i = SPINS.size() - 1; i >= 0; i--) {
            if (SPINS.get(i).pos.equals(pos)) {
                SPINS.remove(i);
            }
        }
        for (int i = THROWS.size() - 1; i >= 0; i--) {
            if (THROWS.get(i).pos.equals(pos)) {
                THROWS.remove(i);
            }
        }
    }

    private static Spin findSpin(BlockPos pos) {
        for (Spin e : SPINS) {
            if (e.pos.equals(pos)) {
                return e;
            }
        }
        return null;
    }

    private static Throw findThrow(BlockPos pos) {
        for (Throw e : THROWS) {
            if (e.pos.equals(pos)) {
                return e;
            }
        }
        return null;
    }

    /** Секунд с начала кручения в {@code pos}, или -1, если не крутит. */
    public static double spinSeconds(BlockPos pos) {
        Spin e = findSpin(pos);
        return e == null ? -1.0 : (AnomalyClock.nanoTime() - e.start) / 1.0e9;
    }

    /** Секунд с броска в {@code pos}, или -1, если броска не было недавно. */
    public static double throwSeconds(BlockPos pos) {
        Throw e = findThrow(pos);
        return e == null ? -1.0 : (AnomalyClock.nanoTime() - e.start) / 1.0e9;
    }

    /** Доля кручения 0..1 (для частиц): 0, если не крутит. */
    public static double spinProgress(BlockPos pos) {
        Spin e = findSpin(pos);
        if (e == null) {
            return 0.0;
        }
        return Math.min(1.0, (AnomalyClock.nanoTime() - e.start) / 1.0e9 / e.seconds);
    }

    /** Сила закрутки картинки внутри купола для шейдера искажения. */
    public static double swirl(BlockPos pos) {
        return WhirlLook.swirl(spinSeconds(pos), throwSeconds(pos), AnomalyClock.nanoTime() / 1.0e9);
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double proximity(double dist, int radius) {
        return clamp01(1.0 - Math.max(0.0, dist - radius) / (radius * 6.0 + 24.0));
    }

    // ---------- кадр

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        if (mc.world == null || view == null) {
            return;
        }
        long now = AnomalyClock.nanoTime();
        for (int i = SPINS.size() - 1; i >= 0; i--) {
            Spin e = SPINS.get(i);
            if ((now - e.start) / 1.0e9 > e.seconds + SPIN_GRACE_SECONDS) {
                SPINS.remove(i);
            }
        }
        for (int i = THROWS.size() - 1; i >= 0; i--) {
            if ((now - THROWS.get(i).start) / 1.0e9 > WhirlLook.RECOVER_SECONDS + 1.0) {
                THROWS.remove(i);
            }
        }
        List<TileEntityAnomaly> whirls = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() == TileEntityAnomaly.Kind.WHIRL) {
                whirls.add(a);
            }
        }
        if (whirls.isEmpty()) {
            SPINS.clear();
            THROWS.clear();
            return;
        }
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        if (w <= 0 || h <= 0) {
            return;
        }
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        camX = px;
        camY = py + view.getEyeHeight();
        camZ = pz;
        MODELVIEW.clear();
        PROJECTION.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        float[] mv = new float[16];
        float[] pr = new float[16];
        MODELVIEW.get(mv);
        PROJECTION.get(pr);
        AnomalyGlow.setCamera(view, pt);
        double time = now / 1.0e9;
        double sky = clamp01((mc.world.getSunBrightness((float) pt) - 0.2) / 0.8); // 1 днём, 0 ночью

        List<Fx> list = new ArrayList<>();
        Fx lit = null;
        double litWeight = 0.0;
        for (TileEntityAnomaly a : whirls) {
            BlockPos pos = a.getPos();
            if (pos.distanceSq(px, py, pz) > DRAW_DISTANCE * DRAW_DISTANCE) {
                continue;
            }
            Fx f = computeFx(a, time);
            list.add(f);
            double weight = f.prox * WhirlLook.flashLight(f.t);
            if (weight > 0.02 && weight > litWeight) {
                lit = f;
                litWeight = weight;
            }
        }

        // свет вспышки на земле и предметах (до рисования самих вспышек, чтобы не засветить их)
        if (ModConfig.ui.anomalyDistortion && lit != null && AnomalyLightShader.ready()) {
            AnomalyLightPost.capture(w, h, AnomalyLightPost.SCENE, true);
            AnomalyLightPost.Params p = new AnomalyLightPost.Params();
            AnomalyLightPost.fillCenter(p, lit.cx, lit.cy + 0.8, lit.cz, mv, pr, px, py, pz);
            p.proj[0] = pr[0];
            p.proj[1] = pr[5];
            p.proj[2] = pr[10];
            p.proj[3] = pr[14];
            p.lightRadius = lit.domeRadius * 3.0 + 3.0;
            p.tint = new double[] {0.9, 0.92, 0.96};
            p.bloomTint = new double[] {0.9, 0.92, 0.96};
            p.mode = 0;
            p.light = WhirlLook.flashLight(lit.t) * lit.prox * (0.5 + 0.5 * (1.0 - sky));
            p.dark = 0.0;
            AnomalyLightPost.run(w, h, p);
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.enableBlend();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        for (Fx f : list) {
            drawFx(f, sky);
        }
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static Fx computeFx(TileEntityAnomaly a, double time) {
        BlockPos pos = a.getPos();
        Fx f = new Fx();
        f.tile = a;
        f.pos = pos;
        f.radius = a.getRadius();
        f.cx = pos.getX() + 0.5;
        f.cy = pos.getY();
        f.cz = pos.getZ() + 0.5;
        f.domeRadius = f.radius + 0.4;
        f.domeHeight = 0.7 * f.domeRadius;
        double ddx = f.cx - camX;
        double ddy = f.cy + 1.0 - camY;
        double ddz = f.cz - camZ;
        f.dist = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
        f.prox = proximity(f.dist, f.radius);
        f.s = spinSeconds(pos);
        f.t = throwSeconds(pos);
        f.time = time;
        f.dome = WhirlLook.dome(f.s, f.t, time);
        f.rim = WhirlLook.rim(f.s, f.t, time);
        f.seed = pos.toLong() * 0x9E3779B97F4A7C15L;
        return f;
    }

    // ---------- рисуем одну карусель

    private static void normalBlend() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    private static void additiveBlend() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    private static void premultipliedBlend() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    private static void useTexture(ResourceLocation rl) {
        GlStateManager.enableTexture2D();
        Minecraft.getMinecraft().getTextureManager().bindTexture(rl);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    private static void drawFx(Fx f, double sky) {
        double dayDim = 0.55 + 0.45 * (1.0 - sky); // днём бирюзовая дымка на ярком небе была бы почти не видна, ободок слегка приглушаем
        if (f.dome > 0.01 && f.dist > 0.6) {
            GlStateManager.disableTexture2D();
            drawDome(f, dayDim);
            drawGroundRim(f);
        }
        // яркая точка в центре и вспышка: спрайты
        if (f.dome > 0.02) {
            useTexture(TEX_GLOW);
            additiveBlend();
            double blink = 0.8 + 0.2 * Math.sin(f.time * 3.1 + f.seed % 7);
            sprite(f.cx, f.cy + 0.35, f.cz, 0.22 * (0.7 + 0.5 * f.dome), 0.9 * f.dome * blink, 0.95F, 0.96F, 1.0F);
        }
        double fa = WhirlLook.flashAlpha(f.t);
        if (fa > 0.01) {
            double half = WhirlLook.flashRadius(f.t) * (f.domeRadius * 0.7 + 0.2);
            useTexture(TEX_GLOW);
            additiveBlend();
            sprite(f.cx, f.cy + 0.3, f.cz, half * 2.2, 0.45 * fa, 0.9F, 0.92F, 0.95F); // широкое мягкое серое сияние вокруг шара
            useTexture(TEX_FLASH);
            premultipliedBlend();
            float a = (float) fa;
            quad(f.cx, f.cy + 0.25, f.cz, half, a, a, a, a);
        }
        if (f.t >= 0.0 && f.t < WhirlLook.SPECK_SECONDS) {
            GlStateManager.disableTexture2D();
            normalBlend();
            drawSpecks(f);
        }
    }

    /** Купол: сплюснутая полусфера; цвет и непрозрачность каждой точки по углу обзора (бирюзовая дымка в середине, оранжевый ободок по краю). */
    private static void drawDome(Fx f, double dayDim) {
        double rd = f.domeRadius;
        double hd = f.domeHeight;
        Tessellator tess = Tessellator.getInstance();
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 0) {
                normalBlend();
            } else {
                additiveBlend();
            }
            BufferBuilder buf = tess.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            for (int i = 0; i < RINGS; i++) {
                double th0 = Math.PI / 2.0 * i / RINGS;
                double th1 = Math.PI / 2.0 * (i + 1) / RINGS;
                for (int j = 0; j < SEGMENTS; j++) {
                    double ph0 = Math.PI * 2.0 * j / SEGMENTS;
                    double ph1 = Math.PI * 2.0 * (j + 1) / SEGMENTS;
                    domeVertex(buf, f, th0, ph0, rd, hd, dayDim, pass);
                    domeVertex(buf, f, th0, ph1, rd, hd, dayDim, pass);
                    domeVertex(buf, f, th1, ph1, rd, hd, dayDim, pass);
                    domeVertex(buf, f, th1, ph0, rd, hd, dayDim, pass);
                }
            }
            tess.draw();
        }
    }

    private static void domeVertex(BufferBuilder buf, Fx f, double th, double ph, double rd, double hd, double dayDim, int pass) {
        double wob = 1.0 + 0.025 * Math.sin(ph * 5.0 + f.time * 1.1 + th * 3.0); // края купола слегка дышат
        double sinT = Math.sin(th);
        double x = rd * wob * sinT * Math.cos(ph);
        double y = hd * Math.cos(th);
        double z = rd * wob * sinT * Math.sin(ph);
        // нормаль эллипсоида и взгляд на точку: чем «боком» мы её видим, тем ближе к краю купола
        double nx = x / (rd * rd);
        double ny = y / (hd * hd);
        double nz = z / (rd * rd);
        double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
        double vx = camX - (f.cx + x);
        double vy = camY - (f.cy + y);
        double vz = camZ - (f.cz + z);
        double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double facing = nl < 1.0e-9 || vl < 1.0e-9 ? 1.0 : Math.abs(nx * vx + ny * vy + nz * vz) / (nl * vl);
        double edge = 1.0 - facing;
        double rimA = f.dome * f.rim * 0.55 * Math.pow(edge, 5.0) * dayDim;
        double tealA = f.dome * (0.06 + 0.08 * facing) * dayDim;
        float cr;
        float cg;
        float cb;
        float ca;
        if (pass == 0) {
            double w = rimA / (rimA + tealA + 1.0e-6);
            cr = (float) (0.66 + (0.92 - 0.66) * w);
            cg = (float) (0.68 + (0.93 - 0.68) * w);
            cb = (float) (0.70 + (0.95 - 0.70) * w);
            ca = (float) Math.min(0.9, tealA + rimA * 0.6);
        } else {
            cr = 0.92F;
            cg = 0.93F;
            cb = 0.95F;
            ca = (float) Math.min(0.7, rimA * 0.55);
        }
        buf.pos(f.cx + x, f.cy + y, f.cz + z).color(cr, cg, cb, ca).endVertex();
    }

    /** Яркая тонкая линия у земли по краю купола (в кадре референса это оранжево-жёлтый ободок под бирюзовой дымкой). */
    private static void drawGroundRim(Fx f) {
        additiveBlend();
        double rd = f.domeRadius;
        double inner = rd - 0.07;
        double outer = rd + 0.05;
        float a = (float) Math.min(0.6, f.dome * f.rim * 0.4);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        int steps = 48;
        for (int j = 0; j < steps; j++) {
            double a0 = Math.PI * 2.0 * j / steps;
            double a1 = Math.PI * 2.0 * (j + 1) / steps;
            double w0 = 1.0 + 0.025 * Math.sin(a0 * 5.0 + f.time * 1.1);
            double w1 = 1.0 + 0.025 * Math.sin(a1 * 5.0 + f.time * 1.1);
            // две полосы: от внутреннего края (прозрачно) к середине (ярко) и от середины к внешнему краю
            ringBand(buf, f, a0, a1, inner * w0, inner * w1, rd * w0, rd * w1, 0.0F, a);
            ringBand(buf, f, a0, a1, rd * w0, rd * w1, outer * w0, outer * w1, a, 0.0F);
        }
        tess.draw();
    }

    private static void ringBand(BufferBuilder buf, Fx f, double a0, double a1, double r00, double r01, double r10, double r11, float alphaIn, float alphaOut) {
        double y = f.cy + 0.04;
        buf.pos(f.cx + Math.cos(a0) * r00, y, f.cz + Math.sin(a0) * r00).color(0.92F, 0.93F, 0.95F, alphaIn).endVertex();
        buf.pos(f.cx + Math.cos(a1) * r01, y, f.cz + Math.sin(a1) * r01).color(0.92F, 0.93F, 0.95F, alphaIn).endVertex();
        buf.pos(f.cx + Math.cos(a1) * r11, y, f.cz + Math.sin(a1) * r11).color(0.92F, 0.93F, 0.95F, alphaOut).endVertex();
        buf.pos(f.cx + Math.cos(a0) * r10, y, f.cz + Math.sin(a0) * r10).color(0.92F, 0.93F, 0.95F, alphaOut).endVertex();
    }

    /** Тёмные обломки при броске: маленькие квадраты лицом к камере (траектории считает {@link WhirlLook#speck}). */
    private static void drawSpecks(Fx f) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < WhirlLook.SPECKS; i++) {
            if (!WhirlLook.speck(SPECK, f.seed, i, f.t)) {
                continue;
            }
            double x = f.cx + SPECK.x;
            double y = f.cy + SPECK.y;
            double z = f.cz + SPECK.z;
            double sz = SPECK.size;
            float a = (float) (0.9 * SPECK.alpha);
            float c = 0.06F;
            buf.pos(x - AnomalyGlow.rightX * sz - AnomalyGlow.upX * sz, y - AnomalyGlow.upY * sz, z - AnomalyGlow.rightZ * sz - AnomalyGlow.upZ * sz).color(c, c * 0.9F, c * 0.8F, a).endVertex();
            buf.pos(x + AnomalyGlow.rightX * sz - AnomalyGlow.upX * sz, y - AnomalyGlow.upY * sz, z + AnomalyGlow.rightZ * sz - AnomalyGlow.upZ * sz).color(c, c * 0.9F, c * 0.8F, a).endVertex();
            buf.pos(x + AnomalyGlow.rightX * sz + AnomalyGlow.upX * sz, y + AnomalyGlow.upY * sz, z + AnomalyGlow.rightZ * sz + AnomalyGlow.upZ * sz).color(c, c * 0.9F, c * 0.8F, a).endVertex();
            buf.pos(x - AnomalyGlow.rightX * sz + AnomalyGlow.upX * sz, y + AnomalyGlow.upY * sz, z - AnomalyGlow.rightZ * sz + AnomalyGlow.upZ * sz).color(c, c * 0.9F, c * 0.8F, a).endVertex();
        }
        tess.draw();
    }

    /** Спрайт с текстурой лицом к камере, цвет умножается на яркость {@code alpha} (для добавления света). */
    private static void sprite(double x, double y, double z, double half, double alpha, float r, float g, float b) {
        if (alpha <= 0.004) {
            return;
        }
        float a = (float) Math.min(1.0, alpha);
        quad(x, y, z, half, r * a, g * a, b * a, a);
    }

    private static void quad(double x, double y, double z, double half, float cr, float cg, float cb, float ca) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        double[][] corner = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        for (double[] c : corner) {
            double rx = c[0] * half;
            double ry = c[1] * half;
            buf.pos(x + AnomalyGlow.rightX * rx + AnomalyGlow.upX * ry, y + AnomalyGlow.upY * ry, z + AnomalyGlow.rightZ * rx + AnomalyGlow.upZ * ry)
                    .tex(c[2], c[3]).color(cr, cg, cb, ca).endVertex();
        }
        tess.draw();
    }
}
