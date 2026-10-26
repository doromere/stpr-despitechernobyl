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
import ru.despitechernobyl.core.anomaly.AnomalyNoise;
import ru.despitechernobyl.core.anomaly.FryLook;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Вид аномалии «Жарка» по видео-референсу автора (геймплей Stalker 2). Форму и ритм считает {@link FryLook} (без Minecraft, с тестами),
 * здесь рисование:
 * <ul>
 * <li><b>Столб пламени</b> из нескольких языков: полосы, повёрнутые лицом к игроку вокруг вертикальной оси, с текстурой пламени
 * ({@code textures/fx/fry_flame.png}: 8 кадров в ряд, рисует {@code tools/gen_fry_textures.py}; язык похож на копьё: у земли точка, шире в
 * верхней трети, рваный край, бело-жёлтое ядро, оранжевое тело, красноватый кончик). Кадры плавно перетекают друг в друга, языки гладко колышутся.
 * Столб рывком вырастает за 0.15 с, вверху вспыхивает огненный шар ({@code fry_blob.png}), потом остаётся тонкая струя, она отрывается от земли
 * и гаснет. Искры летят мягкими точками.</li>
 * <li><b>Разогрев</b> перед горением: земля краснеет, угольки разгораются, у земли встают маленькие язычки.</li>
 * <li><b>Угольки и тёплый свет:</b> после горения несколько секунд тлеют угольки, вокруг пламени тёплый оранжевый свет на земле и предметах
 * (шейдер {@link AnomalyLightShader}) и свечение (bloom).</li>
 * <li><b>Покой:</b> почти тихо: тлеющие угольки дышат, изредка вспыхивает маленький язычок (плавно растёт и опадает), воздух дрожит (марево
 * рисует {@link AnomalyDistortionRenderer} по {@link #heat}). Всё по времени, без рваного мерцания.</li>
 * </ul>
 * Своё пламя можно нарисовать поверх файлов текстур (те же имена, кадры в ряд): игра подхватит.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class FryFlames {

    private static final double DRAW_DISTANCE = 72.0;
    private static final int OUTER_TONGUES = 5;
    private static final int HOT_TONGUES = 2;
    private static final int SAMPLES = 8;
    private static final int EMBERS = 10;
    private static final int SPARKS = 26;
    private static final int FRAMES = 8;
    private static final double FLAME_FPS = 10.0;
    private static final ResourceLocation TEX_FLAME = new ResourceLocation(Reference.MOD_ID, "textures/fx/fry_flame.png");
    private static final ResourceLocation TEX_BLOB = new ResourceLocation(Reference.MOD_ID, "textures/fx/fry_blob.png");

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
        double sky;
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
        double sky = clamp01((mc.world.getSunBrightness((float) pt) - 0.2) / 0.8); // 1 днём, 0 ночью

        List<Fx> list = new ArrayList<>();
        Fx dominant = null;
        for (TileEntityAnomaly a : frys) {
            BlockPos pos = a.getPos();
            if (pos.distanceSq(px, py, pz) > DRAW_DISTANCE * DRAW_DISTANCE) {
                continue;
            }
            Fx f = computeFx(a, now, time);
            f.sky = sky;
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
            p.light = dominant.light * dominant.prox * (0.4 + 0.6 * (1.0 - sky)); // днём свет от огня слабее: земля не заливается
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
            f.light = FryLook.light(f.t) * flick;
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

    /** Включает текстуру пламени или шара с плавной фильтрацией (для текстур вне атласа блоков Minecraft берёт «ближайший пиксель»). */
    private static void useTexture(ResourceLocation rl) {
        GlStateManager.enableTexture2D();
        Minecraft.getMinecraft().getTextureManager().bindTexture(rl);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    private static void drawFx(Fx f) {
        double t = f.t;
        double time = f.time;
        long seed = f.seed;
        boolean erupting = t >= 0.0 && t < FryLook.ERUPT_SECONDS;
        double charge = f.charge;
        double chargeS = smooth(charge);
        double flick = FryLook.flicker(time, seed);
        double zoneR = Math.max(1.5, f.radius);
        double groundY = f.cy + 0.03;
        double lightT = t >= 0.0 ? FryLook.light(t) : 0.0;
        double idle = FryLook.idleFade(charge, t);
        double hgt = erupting ? Math.max(FryLook.height(t), 0.12) * f.height : 0.0;

        // --- земля: тёплое пятно, угольки, искры (светятся добавлением, текстуры не нужны)
        GlStateManager.disableTexture2D();
        additive();
        double breath = 0.5 + 0.5 * Math.sin(time * 0.8 + AnomalyNoise.rand(seed, 0, 220) * 6.28);
        AnomalyGlow.ground(f.cx, groundY, f.cz, zoneR * 1.1 + 0.4, 0.035 + 0.03 * breath + 0.22 * chargeS + 0.22 * lightT, 1.0F, 0.34F, 0.08F);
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
        if (erupting) {
            drawSparks(f, hgt);
        }

        // --- пламя (текстуры): язычки покоя, разогрев, столб, огненный шар
        useTexture(TEX_FLAME);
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
                tongue(f, f.cx + Math.cos(ang) * dist, f.cz + Math.sin(ang) * dist, 0.0, top, hw, 0.85 * env, 20 + lane, false);
            }
        }
        if (t < 0.0 && charge > 0.0) {
            double top = f.height * (0.03 + 0.09 * chargeS);
            for (int k = 0; k < 3; k++) {
                double ang = AnomalyNoise.rand(seed, k, 241) * Math.PI * 2.0;
                double off = 0.25 * zoneR * AnomalyNoise.rand(seed, k, 242);
                tongue(f, f.cx + Math.cos(ang) * off, f.cz + Math.sin(ang) * off, 0.0, top * (0.7 + 0.3 * AnomalyNoise.rand(seed, k, 243)),
                        0.10 + 0.10 * chargeS, (0.4 + 0.6 * chargeS) * flick, 30 + k, false);
            }
        }
        if (erupting) {
            double lift = FryLook.lift(t);
            double jet = Math.max(FryLook.jet(t), 0.9 * (1.0 - smooth(t / 0.1)));
            double fb = FryLook.fireball(t);
            double widthF = FryLook.widthFactor(t);
            double bodyInten = Math.min(1.0, Math.max(jet, fb) * (0.9 + 0.1 * flick));
            for (int k = 0; k < OUTER_TONGUES; k++) {
                double ang = AnomalyNoise.rand(seed, k, 251) * Math.PI * 2.0;
                double off = 0.30 * f.width * AnomalyNoise.rand(seed, k, 252);
                double hf = 0.74 + 0.26 * AnomalyNoise.rand(seed, k, 253);
                double wf = 0.70 + 0.40 * AnomalyNoise.rand(seed, k, 254);
                double top = hgt * hf;
                tongue(f, f.cx + Math.cos(ang) * off, f.cz + Math.sin(ang) * off, top * lift, top, 0.5 * f.width * wf * widthF, bodyInten, k, false);
            }
            // горячее ядро поверх: те же кадры, уже и добавлением (белеет посередине)
            for (int k = 0; k < HOT_TONGUES; k++) {
                double ang = AnomalyNoise.rand(seed, k, 261) * Math.PI * 2.0;
                double off = 0.08 * f.width * AnomalyNoise.rand(seed, k, 262);
                double top = hgt * (0.62 + 0.16 * AnomalyNoise.rand(seed, k, 263));
                tongue(f, f.cx + Math.cos(ang) * off, f.cz + Math.sin(ang) * off, top * lift, top, 0.5 * f.width * 0.5 * widthF, 0.55 * bodyInten, 10 + k, true);
            }
            if (fb > 0.01) {
                useTexture(TEX_BLOB);
                double cyBall = f.cy + hgt * 0.66;
                double r = 0.55 * f.width * widthF * 1.7;
                for (int j = 0; j < 3; j++) {
                    double ph = AnomalyNoise.rand(seed, j, 271) * Math.PI * 2.0;
                    double ox = 0.30 * f.width * Math.sin(time * 2.1 + ph);
                    double oy = 0.22 * f.width * Math.cos(time * 1.7 + 1.3 * ph);
                    normal();
                    blob(f, ox, cyBall + oy, r * (0.85 + 0.12 * j), 0.95 * fb, j * 3 + 1, time * 0.6 + ph);
                }
                additive();
                blob(f, 0.0, cyBall, r * 0.55, 0.55 * fb * flick, 5, time * 0.9);
            }
        }

        // --- общее свечение вокруг пламени
        GlStateManager.disableTexture2D();
        additive();
        if (erupting) {
            AnomalyGlow.glow(f.cx, f.cy + hgt * 0.5, f.cz, f.height * 0.9, 0.10 * lightT * flick, 1.0F, 0.5F, 0.15F);
        } else if (t >= FryLook.ERUPT_SECONDS) {
            AnomalyGlow.glow(f.cx, f.cy + 0.5, f.cz, f.height * 0.6, 0.07 * lightT, 1.0F, 0.45F, 0.12F);
        }
    }

    // ---------- искры

    /** Искры из столба: мягкие точки летят вверх и в стороны по дуге и остывают от жёлтого к красному. Траектории считаются от зерна и времени. */
    private static void drawSparks(Fx f, double hgt) {
        double t = f.t;
        for (int i = 0; i < SPARKS; i++) {
            double birth = AnomalyNoise.rand(f.seed, i, 281) * 1.0;
            double life = 0.5 + 0.8 * AnomalyNoise.rand(f.seed, i, 282);
            double age = t - birth;
            if (age <= 0.0 || age >= life) {
                continue;
            }
            double u = age / life;
            double ang = AnomalyNoise.rand(f.seed, i, 283) * Math.PI * 2.0;
            double sp = 0.4 + 1.0 * AnomalyNoise.rand(f.seed, i, 284);
            double vy = 2.5 + 3.5 * AnomalyNoise.rand(f.seed, i, 285);
            double y0 = 0.1 + 0.5 * AnomalyNoise.rand(f.seed, i, 286) * hgt / f.height;
            double x = f.cx + Math.cos(ang) * (0.15 + sp * age);
            double z = f.cz + Math.sin(ang) * (0.15 + sp * age);
            double y = f.cy + y0 + vy * age - 1.5 * 3.0 * age * age;
            if (y < f.cy) {
                continue;
            }
            double a = Math.pow(1.0 - u, 1.3);
            double rad = 0.05 + 0.04 * AnomalyNoise.rand(f.seed, i, 287);
            AnomalyGlow.glow(x, y, z, rad, a, 1.0F, (float) (0.85 - 0.6 * u), (float) (0.40 - 0.32 * u));
        }
    }

    // ---------- текстурные примитивы

    /** Кадр {@code frame} (0..7) из ряда в атласе: границы по U с отступом полпикселя, чтобы плавная фильтрация не цепляла соседний кадр. */
    private static double u0(int frame) {
        return (double) frame / FRAMES + 0.5 / (64.0 * FRAMES);
    }

    private static double u1(int frame) {
        return (double) (frame + 1) / FRAMES - 0.5 / (64.0 * FRAMES);
    }

    /**
     * Один язык пламени: вертикальная полоса из {@value #SAMPLES} звеньев, повёрнутая лицом к игроку вокруг вертикальной оси, с кадром
     * из атласа пламени. Нужный кадр плавно переходит в следующий: сначала рисуется текущий, поверх следующий с растущей прозрачностью.
     * Форма «копья» уже нарисована в текстуре, поэтому здесь только размеры и лёгкая раскачка ({@link FryLook#sway}).
     *
     * @param bottom   высота низа над землёй, блоков
     * @param top      высота верха над землёй, блоков
     * @param halfMax  полуширина в самом широком месте, блоков
     * @param inten    яркость 0..1
     * @param k        номер языка (сдвиг кадров и фаза раскачки)
     * @param additive истинно: рисовать добавлением (горячее ядро), иначе обычным смешиванием (оранжевое тело)
     */
    private static void tongue(Fx f, double bx, double bz, double bottom, double top, double halfMax, double inten, int k, boolean additive) {
        if (inten < 0.02 || top - bottom < 0.02 || halfMax < 0.005) {
            return;
        }
        if (additive) {
            additive();
        } else {
            normal();
        }
        double pos = f.time * FLAME_FPS + k * 2.3;
        int frame = ((int) Math.floor(pos) % FRAMES + FRAMES) % FRAMES;
        double mix = pos - Math.floor(pos);
        double quadHalf = halfMax * 1.19; // самое широкое место в текстуре занимает 84% ширины кадра
        double[][] p = new double[SAMPLES][3];
        double[] rt = new double[SAMPLES * 2];
        for (int i = 0; i < SAMPLES; i++) {
            double h = (double) i / (SAMPLES - 1);
            double sx = FryLook.sway(h, f.time, f.seed, k) * 0.55;
            double sz = FryLook.sway(h, f.time, f.seed, k + 50) * 0.55;
            p[i][0] = bx + sx;
            p[i][1] = f.cy + bottom + (top - bottom) * h;
            p[i][2] = bz + sz;
            double[] r = right(p[i]);
            rt[i * 2] = r[0];
            rt[i * 2 + 1] = r[1];
        }
        quads(p, rt, quadHalf, frame, inten);
        if (mix > 0.02) {
            quads(p, rt, quadHalf, (frame + 1) % FRAMES, inten * mix);
        }
    }

    private static void quads(double[][] p, double[] rt, double half, int frame, double alpha) {
        float a = (float) Math.max(0.0, Math.min(1.0, alpha));
        double ua = u0(frame);
        double ub = u1(frame);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (int i = 0; i + 1 < p.length; i++) {
            double h0 = (double) i / (p.length - 1);
            double h1 = (double) (i + 1) / (p.length - 1);
            // у текстуры верх картинки (v=0) это кончик пламени
            double v0 = 1.0 - h0;
            double v1 = 1.0 - h1;
            buf.pos(p[i][0] - rt[i * 2] * half, p[i][1], p[i][2] - rt[i * 2 + 1] * half).tex(ua, v0).color(1.0F, 1.0F, 1.0F, a).endVertex();
            buf.pos(p[i][0] + rt[i * 2] * half, p[i][1], p[i][2] + rt[i * 2 + 1] * half).tex(ub, v0).color(1.0F, 1.0F, 1.0F, a).endVertex();
            buf.pos(p[i + 1][0] + rt[i * 2 + 2] * half, p[i + 1][1], p[i + 1][2] + rt[i * 2 + 3] * half).tex(ub, v1).color(1.0F, 1.0F, 1.0F, a).endVertex();
            buf.pos(p[i + 1][0] - rt[i * 2 + 2] * half, p[i + 1][1], p[i + 1][2] - rt[i * 2 + 3] * half).tex(ua, v1).color(1.0F, 1.0F, 1.0F, a).endVertex();
        }
        tess.draw();
    }

    /**
     * Облако огненного шара: квадрат с кадром из атласа шаров, лицом к камере, повёрнутый на {@code angle}. Как у языков, кадр плавно
     * переходит в следующий.
     *
     * @param ox     смещение по горизонтали «вправо» от экрана, блоков
     * @param cy     высота центра над миром, блоков
     * @param radius полуразмер квадрата, блоков
     */
    private static void blob(Fx f, double ox, double cy, double radius, double alpha, int frameOffset, double angle) {
        double pos = f.time * FLAME_FPS * 0.8 + frameOffset;
        int frame = ((int) Math.floor(pos) % FRAMES + FRAMES) % FRAMES;
        double mix = pos - Math.floor(pos);
        drawBlob(f, ox, cy, radius, alpha, frame, angle);
        if (mix > 0.02) {
            drawBlob(f, ox, cy, radius, alpha * mix, (frame + 1) % FRAMES, angle);
        }
    }

    private static void drawBlob(Fx f, double ox, double cy, double radius, double alpha, int frame, double angle) {
        float a = (float) Math.max(0.0, Math.min(1.0, alpha));
        double ua = u0(frame);
        double ub = u1(frame);
        double cx = f.cx + AnomalyGlow.rightX * ox;
        double cz = f.cz + AnomalyGlow.rightZ * ox;
        double ca = Math.cos(angle);
        double sa = Math.sin(angle);
        double[][] corner = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (double[] c : corner) {
            double rx = (c[0] * ca - c[1] * sa) * radius;
            double ry = (c[0] * sa + c[1] * ca) * radius;
            double u = c[2] == 0 ? ua : ub;
            buf.pos(cx + AnomalyGlow.rightX * rx + AnomalyGlow.upX * ry, cy + AnomalyGlow.upY * ry, cz + AnomalyGlow.rightZ * rx + AnomalyGlow.upZ * ry)
                    .tex(u, c[3]).color(1.0F, 1.0F, 1.0F, a).endVertex();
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
}
