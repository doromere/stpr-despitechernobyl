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
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.AnomalyNoise;
import ru.despitechernobyl.core.anomaly.FryLook;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Вид аномалии «Жарка» по видео-референсу автора (геймплей Stalker 2). Форму и ритм считает {@link FryLook} (без Minecraft, с тестами),
 * здесь рисование:
 * <ul>
 * <li><b>Столб пламени:</b> несколько «языков» (полос, повёрнутых лицом к игроку вокруг вертикальной оси). Язык похож на копьё: у земли узкий,
 * шире в верхней трети, рваный кончик; снаружи оранжевое тело, внутри бело-жёлтое ядро. Языки колышутся и мерцают гладко по времени.
 * Столб рывком вырастает за 0.15 с, вверху вспыхивает огненный шар, потом остаётся тонкая струя, она отрывается от земли и гаснет.</li>
 * <li><b>Разогрев</b> перед горением: земля краснеет, угольки разгораются, у земли встают маленькие язычки.</li>
 * <li><b>Угольки и тёплый свет:</b> после горения несколько секунд тлеют угольки, вокруг пламени тёплый оранжевый свет на земле и предметах
 * (шейдер {@link AnomalyLightShader}) и свечение (bloom).</li>
 * <li><b>Покой:</b> почти тихо: тлеющие угольки дышат, изредка вспыхивает маленький язычок (плавно растёт и опадает), воздух дрожит (марево
 * рисует {@link AnomalyDistortionRenderer} по {@link #heat}). Всё по времени, без рваного мерцания.</li>
 * </ul>
 * Дым и искры (обычные частицы Minecraft) добавляет {@link AnomalyEffects}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class FryFlames {

    private static final double DRAW_DISTANCE = 72.0;
    private static final int OUTER_TONGUES = 7;
    private static final int CORE_TONGUES = 3;
    private static final int SAMPLES = 14;
    private static final int EMBERS = 10;

    private static final class Eruption {
        final BlockPos pos;
        final long start;

        Eruption(BlockPos pos) {
            this.pos = pos;
            this.start = AnomalyClock.nanoTime();
        }
    }

    /** То, что рисуем для одной аномалии в этом кадре. */
    private static final class Fx {
        TileEntityAnomaly tile;
        int radius;
        double cx;
        double cy;
        double cz;
        double height;
        double width;
        double dist;
        double prox;
        double charge;
        double t = -1.0;
        long seed;
        double time;
        double light;
        double activity;
        double weight;
    }

    private static final List<Eruption> ERUPTIONS = new ArrayList<>();
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);
    private static double camX;
    private static double camY;
    private static double camZ;

    private FryFlames() {
    }

    // ---------- состояние для других классов

    /** Жарка в {@code pos} выбросила пламя: запускаем горение (вызывается с клиентского потока). */
    static void erupt(BlockPos pos) {
        for (int i = ERUPTIONS.size() - 1; i >= 0; i--) {
            if (ERUPTIONS.get(i).pos.equals(pos)) {
                ERUPTIONS.remove(i);
            }
        }
        ERUPTIONS.add(new Eruption(pos.toImmutable()));
    }

    /** Секунд с начала горения в {@code pos}, или -1, если горения нет. */
    public static double eruptSeconds(BlockPos pos) {
        for (Eruption e : ERUPTIONS) {
            if (e.pos.equals(pos)) {
                return (AnomalyClock.nanoTime() - e.start) / 1.0e9;
            }
        }
        return -1.0;
    }

    /** Сила марева у жарки в {@code pos} (в покое 0.35, при разогреве и горении больше): для шейдера искажения воздуха. */
    public static double heat(BlockPos pos) {
        return FryLook.heat(AnomalyEffects.fryCharge(pos), eruptSeconds(pos));
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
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
        for (int i = ERUPTIONS.size() - 1; i >= 0; i--) {
            if ((now - ERUPTIONS.get(i).start) / 1.0e9 > FryLook.ERUPT_SECONDS + FryLook.AFTERGLOW_SECONDS + 0.5) {
                ERUPTIONS.remove(i);
            }
        }
        List<TileEntityAnomaly> frys = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() == TileEntityAnomaly.Kind.FRY) {
                frys.add(a);
            }
        }
        if (frys.isEmpty()) {
            ERUPTIONS.clear();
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

        List<Fx> list = new ArrayList<>();
        Fx dominant = null;
        for (TileEntityAnomaly a : frys) {
            BlockPos pos = a.getPos();
            if (pos.distanceSq(px, py, pz) > DRAW_DISTANCE * DRAW_DISTANCE) {
                continue;
            }
            Fx f = computeFx(a, now, time);
            list.add(f);
            if (f.weight > 0.02 && (dominant == null || f.weight > dominant.weight)) {
                dominant = f;
            }
        }

        boolean post = ModConfig.ui.anomalyDistortion && dominant != null && AnomalyLightShader.ready();
        if (post) {
            AnomalyLightPost.capture(w, h, AnomalyLightPost.SCENE, true);
            AnomalyLightPost.Params p = lightParams(dominant, mv, pr, px, py, pz);
            p.mode = 0;
            p.light = dominant.light * dominant.prox;
            p.dark = 0.0;
            AnomalyLightPost.run(w, h, p);
            if (ModConfig.ui.electraBloom) {
                AnomalyLightPost.capture(w, h, AnomalyLightPost.BASE, false); // кадр без пламени: пригодится для свечения
            }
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
            drawFx(f);
        }
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();

        if (post && ModConfig.ui.electraBloom && dominant.activity > 0.02) {
            AnomalyLightPost.Params p = lightParams(dominant, mv, pr, px, py, pz);
            p.mode = 1;
            if (AnomalyLightPost.fillCenter(p, dominant.cx, dominant.cy + dominant.height * 0.4, dominant.cz, mv, pr, px, py, pz)) {
                double distEye = Math.max(0.5, -p.centerEye[2]);
                double reachPx = dominant.height * pr[5] * h / (2.0 * distEye);
                AnomalyLightPost.capture(w, h, AnomalyLightPost.SCENE, false);
                p.bloom = 2.2 * dominant.activity * dominant.prox;
                p.bloomPx = h * 0.018;
                p.regionPx = Math.min(h * 1.2, reachPx * 1.6 + h * 0.08);
                AnomalyLightPost.run(w, h, p);
            }
        }
    }

    /** Общие параметры прохода света: тёплые оранжевые цвета света и свечения. */
    private static AnomalyLightPost.Params lightParams(Fx f, float[] mv, float[] pr, double px, double py, double pz) {
        AnomalyLightPost.Params p = new AnomalyLightPost.Params();
        AnomalyLightPost.fillCenter(p, f.cx, f.cy + 1.2, f.cz, mv, pr, px, py, pz);
        p.proj[0] = pr[0];
        p.proj[1] = pr[5];
        p.proj[2] = pr[10];
        p.proj[3] = pr[14];
        p.lightRadius = f.height * 1.8;
        p.tint = new double[] {1.0, 0.55, 0.18};
        p.bloomTint = new double[] {1.0, 0.72, 0.38};
        return p;
    }

    private static Fx computeFx(TileEntityAnomaly a, long now, double time) {
        BlockPos pos = a.getPos();
        int radius = a.getRadius();
        Fx f = new Fx();
        f.tile = a;
        f.radius = radius;
        f.cx = pos.getX() + 0.5;
        f.cy = pos.getY();
        f.cz = pos.getZ() + 0.5;
        f.height = 3.0 + 0.35 * radius;
        f.width = 0.55 + 0.18 * radius;
        double ddx = f.cx - camX;
        double ddy = f.cy + 1.5 - camY;
        double ddz = f.cz - camZ;
        f.dist = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
        f.prox = proximity(f.dist, radius);
        f.charge = AnomalyEffects.fryCharge(pos);
        f.t = eruptSeconds(pos);
        f.seed = pos.toLong() * 0x9E3779B97F4A7C15L;
        f.time = time;
        double flick = FryLook.flicker(time, f.seed);
        if (f.t >= 0.0) {
            f.light = FryLook.light(f.t) * 1.2 * flick;
            f.activity = Math.max(FryLook.jet(f.t), FryLook.fireball(f.t));
        } else if (f.charge > 0.0) {
            f.light = (0.08 + 0.5 * smooth(f.charge)) * flick;
            f.activity = 0.0;
        } else {
            f.light = 0.0;
            f.activity = 0.0;
        }
        f.weight = f.prox * f.light;
        return f;
    }

    // ---------- рисуем одну аномалию

    private static void additive() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    private static void normal() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    private static void drawFx(Fx f) {
        double t = f.t;
        double time = f.time;
        long seed = f.seed;
        boolean erupting = t >= 0.0 && t < FryLook.ERUPT_SECONDS;
        double charge = f.charge;
        double flick = FryLook.flicker(time, seed);
        double zoneR = Math.max(1.5, f.radius);
        double groundY = f.cy + 0.03;

        // --- земля: тёплое пятно и угольки (светятся добавлением)
        additive();
        double chargeS = smooth(charge);
        double lightT = t >= 0.0 ? FryLook.light(t) : 0.0;
        double breath = 0.5 + 0.5 * Math.sin(time * 0.8 + AnomalyNoise.rand(seed, 0, 220) * 6.28);
        double groundAlpha = 0.035 + 0.03 * breath + 0.30 * chargeS + 0.40 * lightT;
        AnomalyGlow.ground(f.cx, groundY, f.cz, zoneR * 1.1 + 0.4, groundAlpha, 1.0F, 0.34F, 0.08F);
        double boost = (t >= 0.0 ? FryLook.embers(t) * 3.0 : 0.0) + chargeS * 2.5;
        if (f.dist < 56.0) {
            for (int i = 0; i < EMBERS; i++) {
                double ang = AnomalyNoise.rand(seed, i, 221) * Math.PI * 2.0;
                double dist = Math.sqrt(AnomalyNoise.rand(seed, i, 222)) * zoneR * 0.85;
                double a = FryLook.emberGlow(time, seed, i) * (0.6 + boost);
                double rad = 0.09 + 0.07 * AnomalyNoise.rand(seed, i, 223);
                AnomalyGlow.glow(f.cx + Math.cos(ang) * dist, groundY + 0.04, f.cz + Math.sin(ang) * dist, rad, Math.min(1.0, a), 1.0F, 0.42F, 0.12F);
            }
        }

        // --- язычки покоя (плавно вырастают и опадают); при разогреве и горении скрыты
        double idle = FryLook.idleFade(charge, t);
        if (idle > 0.01 && f.dist < 56.0) {
            for (int lane = 0; lane < FryLook.LANES; lane++) {
                long cycle = FryLook.lickCycle(seed, lane, time);
                if (!FryLook.lickActive(seed, lane, cycle)) {
                    continue;
                }
                double env = FryLook.lickEnvelope(FryLook.lickPhase(seed, lane, time)) * idle;
                if (env < 0.02) {
                    continue;
                }
                long ls = seed + lane * 7919L + cycle * 104729L;
                double ang = AnomalyNoise.rand(ls, 1, 231) * Math.PI * 2.0;
                double dist = Math.sqrt(AnomalyNoise.rand(ls, 2, 232)) * zoneR * 0.7;
                double top = (0.35 + 0.45 * AnomalyNoise.rand(ls, 3, 233)) * env;
                double hw = 0.09 + 0.07 * AnomalyNoise.rand(ls, 4, 234);
                tongue(f, f.cx + Math.cos(ang) * dist, f.cz + Math.sin(ang) * dist, 0.0, top, hw, 0.8 * env, 20 + lane, false);
            }
        }

        // --- разогрев: маленькие язычки у земли, растут до конца разогрева
        if (t < 0.0 && charge > 0.0) {
            double top = f.height * (0.03 + 0.09 * chargeS);
            for (int k = 0; k < 3; k++) {
                double ang = AnomalyNoise.rand(seed, k, 241) * Math.PI * 2.0;
                double off = 0.25 * zoneR * AnomalyNoise.rand(seed, k, 242);
                tongue(f, f.cx + Math.cos(ang) * off, f.cz + Math.sin(ang) * off, 0.0, top * (0.7 + 0.3 * AnomalyNoise.rand(seed, k, 243)),
                        0.10 + 0.10 * chargeS, (0.35 + 0.55 * chargeS) * flick, 30 + k, false);
            }
        }

        // --- горение: столб пламени, огненный шар, свет
        if (erupting) {
            double hgt = Math.max(FryLook.height(t), 0.12) * f.height;
            double lift = FryLook.lift(t);
            double jet = Math.max(FryLook.jet(t), 0.9 * (1.0 - smooth(t / 0.1)));
            double fb = FryLook.fireball(t);
            double widthF = FryLook.widthFactor(t);
            double bodyInten = Math.max(jet, fb) * flick;
            for (int k = 0; k < OUTER_TONGUES; k++) {
                double ang = AnomalyNoise.rand(seed, k, 251) * Math.PI * 2.0;
                double off = 0.14 * f.width * AnomalyNoise.rand(seed, k, 252);
                double hf = 0.80 + 0.20 * AnomalyNoise.rand(seed, k, 253);
                double wf = 0.75 + 0.35 * AnomalyNoise.rand(seed, k, 254);
                double top = hgt * hf;
                tongue(f, f.cx + Math.cos(ang) * off, f.cz + Math.sin(ang) * off, top * lift, top, 0.5 * f.width * wf * widthF, bodyInten, k, false);
            }
            for (int k = 0; k < CORE_TONGUES; k++) {
                double ang = AnomalyNoise.rand(seed, k, 261) * Math.PI * 2.0;
                double off = 0.06 * f.width * AnomalyNoise.rand(seed, k, 262);
                double hf = 0.68 + 0.17 * AnomalyNoise.rand(seed, k, 263);
                double wf = 0.45 + 0.15 * AnomalyNoise.rand(seed, k, 264);
                double top = hgt * hf;
                tongue(f, f.cx + Math.cos(ang) * off, f.cz + Math.sin(ang) * off, top * lift, top, 0.5 * f.width * wf * widthF, bodyInten, 10 + k, true);
            }
            if (fb > 0.01) {
                double cyBall = f.cy + hgt * 0.68;
                double r = 0.55 * f.width * widthF * 1.6;
                for (int j = 0; j < 4; j++) {
                    double ph = AnomalyNoise.rand(seed, j, 271) * Math.PI * 2.0;
                    double ox = 0.32 * f.width * Math.sin(time * 2.1 + ph);
                    double oy = 0.24 * f.width * Math.cos(time * 1.7 + 1.3 * ph);
                    double bx = f.cx + AnomalyGlow.rightX * ox + AnomalyGlow.upX * oy;
                    double by = cyBall + AnomalyGlow.upY * oy;
                    double bz = f.cz + AnomalyGlow.rightZ * ox + AnomalyGlow.upZ * oy;
                    normal();
                    AnomalyGlow.glow(bx, by, bz, r * (0.85 + 0.08 * j), 0.62 * fb, 1.0F, 0.50F, 0.13F);
                    AnomalyGlow.glow(bx, by, bz, r * 0.6, 0.62 * fb, 1.0F, 0.80F, 0.35F);
                }
                additive();
                AnomalyGlow.glow(f.cx, cyBall, f.cz, r * 0.42, Math.min(1.0, 0.95 * fb * flick), 1.0F, 0.97F, 0.82F);
            }
            additive();
            double lt = FryLook.light(t);
            AnomalyGlow.glow(f.cx, f.cy + hgt * 0.5, f.cz, f.height * 0.9, 0.10 * lt * flick, 1.0F, 0.5F, 0.15F);
        } else if (t >= FryLook.ERUPT_SECONDS) {
            additive();
            AnomalyGlow.glow(f.cx, f.cy + 0.5, f.cz, f.height * 0.6, 0.07 * FryLook.light(t), 1.0F, 0.45F, 0.12F);
        }
    }

    // ---------- язык пламени

    /** Цвет тела вдоль высоты: оранжевый, к кончику красный. */
    private static void bodyColor(double h, float[] out) {
        if (h < 0.45) {
            out[0] = 1.0F;
            out[1] = 0.62F;
            out[2] = 0.18F;
        } else if (h < 0.8) {
            double k = (h - 0.45) / 0.35;
            out[0] = 1.0F;
            out[1] = (float) (0.62 - 0.16 * k);
            out[2] = (float) (0.18 - 0.08 * k);
        } else {
            double k = (h - 0.8) / 0.2;
            out[0] = (float) (1.0 - 0.15 * k);
            out[1] = (float) (0.46 - 0.24 * k);
            out[2] = 0.10F;
        }
    }

    /** Цвет ядра вдоль высоты: бело-жёлтое, к кончику жёлтое. */
    private static void coreColor(double h, float[] out) {
        double k = clamp01((h - 0.3) / 0.6);
        out[0] = 1.0F;
        out[1] = (float) (0.94 - 0.16 * k);
        out[2] = (float) (0.60 - 0.30 * k);
    }

    /**
     * Один язык пламени: вертикальная полоса, повёрнутая лицом к игроку, профиль ширины «копьё» ({@link FryLook#tongueShape}), боковая раскачка
     * ({@link FryLook#sway}) и рваный край ({@link FryLook#edge}), поперёк мягкие края. Тело рисуется обычным смешиванием (остаётся оранжевым даже
     * на ярком небе), ядро добавлением (белеет).
     *
     * @param bottom  высота низа над землёй, блоков
     * @param top     высота верха над землёй, блоков
     * @param halfMax полуширина в самом широком месте, блоков
     * @param inten   яркость 0..1
     * @param k       номер языка (фаза движения)
     * @param core    истинно: внутреннее горячее ядро (узкое, светлое, добавлением)
     */
    private static void tongue(Fx f, double bx, double bz, double bottom, double top, double halfMax, double inten, int k, boolean core) {
        if (inten < 0.02 || top - bottom < 0.02 || halfMax < 0.005) {
            return;
        }
        if (core) {
            additive();
        } else {
            normal();
        }
        float[] c = new float[3];
        double[][] pos = new double[SAMPLES][3];
        double[] hw = new double[SAMPLES];
        double[] al = new double[SAMPLES];
        float[][] col = new float[SAMPLES][3];
        for (int i = 0; i < SAMPLES; i++) {
            double h = (double) i / (SAMPLES - 1);
            double y = f.cy + bottom + (top - bottom) * h;
            double sx = FryLook.sway(h, f.time, f.seed, k) * (core ? 0.6 : 1.0);
            double sz = FryLook.sway(h, f.time, f.seed, k + 50) * (core ? 0.6 : 1.0);
            pos[i][0] = bx + sx;
            pos[i][1] = y;
            pos[i][2] = bz + sz;
            hw[i] = halfMax * FryLook.tongueShape(h) * FryLook.edge(h, f.time, f.seed, k);
            double fade = smooth(h / 0.07) * (1.0 - smooth((h - 0.78) / 0.22));
            al[i] = inten * fade * (core ? 0.85 : 0.92);
            if (core) {
                coreColor(h, c);
            } else {
                bodyColor(h, c);
            }
            col[i][0] = c[0];
            col[i][1] = c[1];
            col[i][2] = c[2];
        }
        // профиль поперёк: края прозрачные, середина полная
        double[] across = {-1.0, -0.55, 0.55, 1.0};
        double[] acrossA = {0.0, 1.0, 1.0, 0.0};
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i + 1 < SAMPLES; i++) {
            double[] rt0 = right(pos[i]);
            double[] rt1 = right(pos[i + 1]);
            for (int s = 0; s < 3; s++) {
                put(buf, pos[i], rt0, hw[i] * across[s], col[i], al[i] * acrossA[s]);
                put(buf, pos[i + 1], rt1, hw[i + 1] * across[s], col[i + 1], al[i + 1] * acrossA[s]);
                put(buf, pos[i + 1], rt1, hw[i + 1] * across[s + 1], col[i + 1], al[i + 1] * acrossA[s + 1]);
                put(buf, pos[i], rt0, hw[i] * across[s + 1], col[i], al[i] * acrossA[s + 1]);
            }
        }
        tess.draw();
    }

    /** Вектор «вправо» для полосы, повёрнутой вокруг вертикальной оси лицом к камере. */
    private static double[] right(double[] p) {
        double tx = camX - p[0];
        double tz = camZ - p[2];
        double len = Math.sqrt(tx * tx + tz * tz);
        if (len < 1.0e-6) {
            return new double[] {1.0, 0.0};
        }
        return new double[] {-tz / len, tx / len};
    }

    private static void put(BufferBuilder buf, double[] p, double[] rt, double off, float[] c, double a) {
        buf.pos(p[0] + rt[0] * off, p[1], p[2] + rt[1] * off).color(c[0], c[1], c[2], (float) Math.max(0.0, Math.min(1.0, a))).endVertex();
    }
}
