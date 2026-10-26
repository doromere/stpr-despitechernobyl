package ru.despitechernobyl.mc.client.anomaly;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.ElectraBolts;
import ru.despitechernobyl.core.anomaly.ElectraIdle;
import ru.despitechernobyl.core.anomaly.ElectraLook;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Вид аномалии «Электра» по видео-референсу автора (ночная сцена): всё освещено только самой аномалией.
 * <ul>
 * <li><b>Клубок молний</b> при разряде: из ядра на высоте около метра во все стороны расходятся десятки тонких ветвистых нитей (форму строит
 * {@link ElectraBolts}), рисунок и яркость меняются рывком 30 раз в секунду, как кадры видео ({@link ElectraLook}). Нити целятся в живых
 * существ рядом. За клубком остаются одна-три длинные молнии, они упираются в первый же блок.</li>
 * <li><b>Ядро:</b> ослепительная точка с мягким голубым сиянием (при зарядке разгорается).</li>
 * <li><b>Свет и затемнение</b> ({@link ElectraShader}, режим 0): мир темнеет, а поверхности вокруг ядра освещаются голубым светом с рваным мерцанием.
 * <b>Свечение</b> (режим 1): тонкие молнии получают сияние. Всё отключается вместе с шейдерами аномалий ({@code ui.anomalyDistortion}).</li>
 * <li><b>Покой:</b> по земле плавно ползут и гаснут тонкие дуги ({@link ElectraIdle}), тихий голубой свет ночью. Всё считается от времени и
 * без рваного мерцания: в покое никакого «слайд-шоу».</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class ElectraArcs {

    private static final double DRAW_DISTANCE = 72.0;
    /** Высота ядра над землёй (у больших зон чуть выше). */
    private static final double CORE_HEIGHT = 1.0;

    /** Толщина нити в пикселях (полуширина) при высоте экрана 1080; на другом экране масштабируется. */
    private static final double HALF_PX = 1.6;

    // профиль мягкого свечения: радиус (в долях) и яркость на нём
    private static final int RINGS = 14;
    private static final double[] RING_R = new double[RINGS + 1];
    private static final double[] RING_A = new double[RINGS + 1];

    static {
        for (int i = 0; i <= RINGS; i++) {
            double r = (double) i / RINGS;
            RING_R[i] = r;
            double k = 1.0 - r * r * (3.0 - 2.0 * r); // 1 в центре, 0 на краю, без изломов
            RING_A[i] = k * k;
        }
    }

    private static final class Burst {
        final BlockPos pos;
        final long start;
        final long seed;

        Burst(BlockPos pos) {
            this.pos = pos;
            this.start = System.nanoTime();
            this.seed = start ^ (pos.toLong() * 31L);
        }
    }

    /** То, что рисуем для одной аномалии в этом кадре. */
    private static final class Fx {
        TileEntityAnomaly tile;
        double cx;
        double cy;
        double cz;
        double coreY;
        double reach;
        double dist;
        double prox;
        double charge;
        double blastT = -1.0;
        long seed;
        long idleSeed;
        double time;
        double idleFade;
        long slot;
        double flick;
        double light;
        double dark;
        double coreAmt;
        double activity;
        double weight;
    }

    /** Нити, посчитанные для кадра анимации {@code slot} (пересчитываются, когда кадр сменился). */
    private static final class Cache {
        long ballSlot = Long.MIN_VALUE;
        List<ElectraBolts.Bolt> ball = Collections.emptyList();
        long longSlot = Long.MIN_VALUE;
        List<ElectraBolts.Bolt> longs = Collections.emptyList();
        /** Ползущие дуги покоя: по одной на дорожку, номер дуги и её форма (форма не меняется, движение считается по времени). */
        final long[] crawlCycle = {Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE};
        final ElectraBolts.Bolt[] crawl = new ElectraBolts.Bolt[ElectraIdle.LANES];
        long targetSlot = Long.MIN_VALUE;
        double[][] targets = new double[0][];
    }

    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final Map<Long, Cache> CACHES = new HashMap<>();
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);

    // камера этого кадра
    private static double camX;
    private static double camY;
    private static double camZ;
    private static double rightX;
    private static double rightZ;
    private static double upX;
    private static double upY;
    private static double upZ;
    /** Размер пикселя в блоках на единицу расстояния: 2 / (pr[5] × высота экрана). */
    private static double pixelScale;
    private static double halfPx;

    private ElectraArcs() {
    }

    /** Электра в {@code pos} ударила: запускаем клубок (вызывается с клиентского потока). */
    static void discharge(BlockPos pos, int radius) {
        for (int i = BURSTS.size() - 1; i >= 0; i--) {
            if (BURSTS.get(i).pos.equals(pos)) {
                BURSTS.remove(i);
            }
        }
        BURSTS.add(new Burst(pos.toImmutable()));
    }

    private static Burst burstAt(BlockPos pos) {
        for (Burst b : BURSTS) {
            if (b.pos.equals(pos)) {
                return b;
            }
        }
        return null;
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    /** Чем ближе игрок к аномалии, тем сильнее затемнение и свет (внутри зоны полное, дальше убывает). */
    private static double proximity(double dist, int radius) {
        return clamp01(1.0 - Math.max(0.0, dist - radius) / (radius * 5.0 + 12.0));
    }

    // ---------- кадр

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        if (mc.world == null || view == null) {
            return;
        }
        long now = System.nanoTime();
        for (int i = BURSTS.size() - 1; i >= 0; i--) {
            if ((now - BURSTS.get(i).start) / 1.0e9 > ElectraLook.TOTAL_SECONDS + 1.0) {
                BURSTS.remove(i);
            }
        }
        List<TileEntityAnomaly> electras = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() == TileEntityAnomaly.Kind.ELECTRA) {
                electras.add(a);
            }
        }
        if (electras.isEmpty()) {
            BURSTS.clear();
            CACHES.clear();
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
        pixelScale = 2.0 / (Math.max(0.1, pr[5]) * h);
        halfPx = HALF_PX * h / 1080.0;

        // оси камеры для лент и свечений, обращённых лицом к игроку
        double yaw = Math.toRadians(view.prevRotationYaw + (view.rotationYaw - view.prevRotationYaw) * pt);
        double pitch = Math.toRadians(view.prevRotationPitch + (view.rotationPitch - view.prevRotationPitch) * pt);
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double rl = Math.sqrt(fz * fz + fx * fx);
        rightX = rl < 1.0e-6 ? 1.0 : -fz / rl;
        rightZ = rl < 1.0e-6 ? 0.0 : fx / rl;
        upX = -rightZ * fy;
        upY = fx * rightZ - fz * rightX;
        upZ = rightX * fy;
        double ul = Math.sqrt(upX * upX + upY * upY + upZ * upZ);
        upX /= ul;
        upY /= ul;
        upZ /= ul;

        // днём затемнять нужно сильнее, ночью мир и так тёмный
        double sun = (mc.world.getSunBrightness((float) pt) - 0.2) / 0.8;
        double sky = clamp01(sun);
        double time = now / 1.0e9;

        List<Fx> list = new ArrayList<>();
        Set<Long> present = new HashSet<>();
        Fx dominant = null;
        for (TileEntityAnomaly a : electras) {
            BlockPos pos = a.getPos();
            present.add(pos.toLong());
            if (pos.distanceSq(px, py, pz) > DRAW_DISTANCE * DRAW_DISTANCE) {
                continue;
            }
            Fx f = computeFx(a, now, time, sky, px, py, pz);
            list.add(f);
            if (f.weight > 0.02 && (dominant == null || f.weight > dominant.weight)) {
                dominant = f;
            }
        }
        CACHES.keySet().retainAll(present);

        boolean post = ModConfig.ui.anomalyDistortion && dominant != null && ElectraShader.ready();
        if (post) {
            ElectraPost.capture(w, h, ElectraPost.SCENE, true);
            ElectraPost.Params p = new ElectraPost.Params();
            p.mode = 0;
            fillCenter(p, dominant, mv, pr, px, py, pz);
            p.proj[0] = pr[0];
            p.proj[1] = pr[5];
            p.proj[2] = pr[10];
            p.proj[3] = pr[14];
            p.lightRadius = dominant.reach * 1.7;
            p.light = dominant.light * dominant.prox;
            p.dark = clamp01(dominant.dark * ModConfig.ui.electraDarkening * (0.25 + 0.75 * sky) * dominant.prox);
            ElectraPost.run(w, h, p);
            if (ModConfig.ui.electraBloom) {
                ElectraPost.capture(w, h, ElectraPost.BASE, false); // кадр без молний: пригодится для свечения
            }
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableAlpha(); // иначе мягкие края (прозрачность меньше 0.1) обрезались бы резко
        GlStateManager.disableFog();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        for (Fx f : list) {
            drawFx(mc, f);
        }
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();

        if (post && ModConfig.ui.electraBloom && dominant.activity > 0.02) {
            ElectraPost.Params p = new ElectraPost.Params();
            p.mode = 1;
            if (fillCenter(p, dominant, mv, pr, px, py, pz)) {
                double distEye = Math.max(0.5, -p.centerEye[2]);
                double reachPx = dominant.reach * pr[5] * h / (2.0 * distEye);
                ElectraPost.capture(w, h, ElectraPost.SCENE, false);
                p.bloom = 3.5 * dominant.activity * dominant.prox;
                p.bloomPx = h * 0.02;
                p.regionPx = Math.min(h * 1.2, reachPx * 1.9 + h * 0.08);
                ElectraPost.run(w, h, p);
            }
        }
    }

    /** Положение ядра в координатах камеры и на экране (0..1). Ложь, если ядро за спиной камеры. */
    private static boolean fillCenter(ElectraPost.Params p, Fx f, float[] mv, float[] pr, double px, double py, double pz) {
        // вершины мира рисуются относительно ног игрока; в видовой матрице уже есть смещение на высоту глаз
        double dx = f.cx - px;
        double dy = f.coreY - py;
        double dz = f.cz - pz;
        double ex = mv[0] * dx + mv[4] * dy + mv[8] * dz + mv[12];
        double ey = mv[1] * dx + mv[5] * dy + mv[9] * dz + mv[13];
        double ez = mv[2] * dx + mv[6] * dy + mv[10] * dz + mv[14];
        p.centerEye[0] = ex;
        p.centerEye[1] = ey;
        p.centerEye[2] = ez;
        double cw = pr[3] * ex + pr[7] * ey + pr[11] * ez + pr[15];
        if (cw < 0.05) {
            p.centerU = 0.5;
            p.centerV = 0.5;
            return false;
        }
        p.centerU = ((pr[0] * ex + pr[4] * ey + pr[8] * ez + pr[12]) / cw) * 0.5 + 0.5;
        p.centerV = ((pr[1] * ex + pr[5] * ey + pr[9] * ez + pr[13]) / cw) * 0.5 + 0.5;
        return true;
    }

    private static Fx computeFx(TileEntityAnomaly a, long now, double time, double sky, double px, double py, double pz) {
        BlockPos pos = a.getPos();
        int radius = a.getRadius();
        Fx f = new Fx();
        f.tile = a;
        f.cx = pos.getX() + 0.5;
        f.cy = pos.getY();
        f.cz = pos.getZ() + 0.5;
        f.coreY = f.cy + CORE_HEIGHT + 0.08 * radius;
        f.reach = Math.max(1.8, radius * 0.95);
        double ddx = f.cx - camX;
        double ddy = f.coreY - camY;
        double ddz = f.cz - camZ;
        f.dist = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
        f.prox = proximity(f.dist, radius);
        f.charge = AnomalyEffects.electraCharge(pos);
        Burst b = burstAt(pos);
        f.blastT = b == null ? -1.0 : (now - b.start) / 1.0e9;
        f.seed = pos.toLong() * 31L + (b == null ? 0L : b.seed);
        f.slot = ElectraLook.slot(time);
        f.flick = ElectraLook.flicker(f.seed, f.slot);
        // покой считается от стабильного зерна (не меняется после разряда) и от времени, а не от номера кадра: движение плавное
        f.idleSeed = pos.toLong() * 0x9E3779B97F4A7C15L;
        f.time = time;
        f.idleFade = ElectraIdle.fade(f.charge, f.blastT);
        double idleLight = ElectraIdle.glow(time, f.idleSeed) * (1.0 - sky) * f.idleFade; // днём тихое свечение не видно
        double lightBase;
        if (f.blastT >= 0.0) {
            lightBase = Math.max(ElectraLook.lightEnvelope(f.blastT), idleLight);
            f.coreAmt = clamp01(Math.max(ElectraLook.ballEnvelope(f.blastT), ElectraLook.lightEnvelope(f.blastT) * 0.5) * (0.7 + 0.3 * f.flick));
            f.activity = Math.max(ElectraLook.ballEnvelope(f.blastT), ElectraLook.boltEnvelope(f.blastT) * 0.7);
        } else if (f.charge > 0.0) {
            lightBase = Math.max(ElectraLook.chargeLight(f.charge), idleLight);
            f.coreAmt = clamp01(ElectraLook.coreGlow(f.charge) * (0.6 + 0.4 * f.flick));
            f.activity = 0.25 + 0.5 * f.charge;
        } else {
            lightBase = idleLight;
            f.coreAmt = 0.0;
            f.activity = 0.0; // в покое сияния нет: хватает мягкого края самих дуг
        }
        // рваное мерцание только у сильного света (зарядка, разряд); тихий свет покоя гладкий, и на границе нет скачка
        f.light = lightBase * (1.0 + (f.flick - 1.0) * ElectraLook.flickerMix(lightBase));
        f.dark = ElectraLook.darkness(f.charge, f.blastT);
        f.weight = f.prox * Math.max(f.light, f.dark * ModConfig.ui.electraDarkening);
        return f;
    }

    // ---------- рисуем одну аномалию

    private static void drawFx(Minecraft mc, Fx f) {
        Cache cache = CACHES.get(f.tile.getPos().toLong());
        if (cache == null) {
            cache = new Cache();
            CACHES.put(f.tile.getPos().toLong(), cache);
        }
        World world = mc.world;
        int radius = f.tile.getRadius();
        long slotSeed = f.seed * 0x9E3779B97F4A7C15L + f.slot * 0xBF58476D1CE4E5B9L;

        if (f.blastT >= 0.0) {
            double ballEnv = ElectraLook.ballEnvelope(f.blastT);
            if (ballEnv > 0.01) {
                refreshTargets(world, f, cache, true);
                if (cache.ballSlot != f.slot) {
                    cache.ballSlot = f.slot;
                    cache.ball = ElectraBolts.ball(slotSeed, f.cx, f.coreY, f.cz, f.reach * ElectraLook.ballScale(f.blastT),
                            ElectraLook.primaries(f.blastT, radius), cache.targets, f.cy);
                }
                drawBolts(cache.ball, ballEnv * Math.min(1.0, 0.6 + 0.5 * f.flick));
            }
            double boltEnv = ElectraLook.boltEnvelope(f.blastT);
            if (boltEnv > 0.01) {
                long longSlot = f.slot / 2; // длинные молнии держатся по два кадра
                if (cache.longSlot != longSlot) {
                    cache.longSlot = longSlot;
                    int count = ElectraLook.longBolts(f.blastT, f.seed, longSlot);
                    cache.longs = truncate(world, ElectraBolts.longBolts(slotSeed + 17L, f.cx, f.coreY, f.cz, f.reach, count, f.cy));
                }
                drawBolts(cache.longs, boltEnv * Math.min(1.0, 0.7 + 0.4 * f.flick));
            }
        } else if (f.charge > 0.0) {
            refreshTargets(world, f, cache, true);
            if (cache.ballSlot != f.slot) {
                cache.ballSlot = f.slot;
                double c = f.charge;
                cache.ball = ElectraBolts.ball(slotSeed, f.cx, f.coreY, f.cz, f.reach * (0.3 + 0.5 * c), 2 + (int) (10.0 * c * c), cache.targets, f.cy);
            }
            drawBolts(cache.ball, (0.3 + 0.55 * f.charge) * Math.min(1.0, 0.55 + 0.6 * f.flick));
        }
        drawIdle(f, cache);

        if (f.coreAmt > 0.01) {
            double a = f.coreAmt;
            double r = 0.5 + 0.12 * radius;
            drawGlow(f.cx, f.coreY, f.cz, r * 2.2, 0.16 * a, 0.28F, 0.46F, 1.0F);
            drawGlow(f.cx, f.coreY, f.cz, r * 0.85, 0.50 * a, 0.5F, 0.68F, 1.0F);
            drawGlow(f.cx, f.coreY, f.cz, 0.10 + 0.12 * a, Math.min(1.0, 1.3 * a), 0.97F, 0.99F, 1.0F);
        }
    }

    /**
     * Покой: три дорожки по очереди пускают тонкие дуги, что плавно ползут по земле (растут, держатся, гаснут). Всё считается от времени
     * ({@link ElectraIdle}), форма дуги не меняется, меняются только видимая часть, яркость и лёгкая дрожь: никакого мерцания по кадрам.
     * Во время зарядки и разряда покой плавно скрывается, после хвоста плавно возвращается ({@link ElectraIdle#fade}).
     */
    private static void drawIdle(Fx f, Cache cache) {
        if (f.idleFade < 0.01) {
            return;
        }
        int radius = f.tile.getRadius();
        for (int lane = 0; lane < ElectraIdle.LANES; lane++) {
            double u = ElectraIdle.phase(f.idleSeed, lane, f.time);
            double alpha = ElectraIdle.alpha(u) * f.idleFade;
            if (alpha < 0.01) {
                continue;
            }
            long cycle = ElectraIdle.cycle(f.idleSeed, lane, f.time);
            if (cache.crawlCycle[lane] != cycle || cache.crawl[lane] == null) {
                cache.crawlCycle[lane] = cycle;
                cache.crawl[lane] = ElectraBolts.crawler(f.idleSeed + lane * 7919L + cycle * 104729L, f.cx, f.cy, f.cz, Math.max(1.5, radius));
            }
            double[][] pts = ElectraIdle.pose(cache.crawl[lane].pts, u, f.time, lane);
            if (pts.length < 2) {
                continue;
            }
            double shimmer = 0.85 + 0.15 * Math.sin(f.time * 5.0 + lane * 2.0);
            drawBolts(Collections.singletonList(new ElectraBolts.Bolt(pts, 0, 1.0)), alpha * shimmer * 0.7);
        }
    }

    /** Живые существа рядом с ядром: в них целятся первые нити клубка (молния бьёт в того, кто в зоне). Раз в кадр анимации. */
    private static void refreshTargets(World world, Fx f, Cache cache, boolean enabled) {
        if (cache.targetSlot == f.slot) {
            return;
        }
        cache.targetSlot = f.slot;
        if (!enabled) {
            cache.targets = new double[0][];
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        double r = f.tile.getRadius() + 1.5;
        AxisAlignedBB box = new AxisAlignedBB(f.cx - r, f.cy - 0.5, f.cz - r, f.cx + r, f.cy + 3.0, f.cz + r);
        List<double[]> found = new ArrayList<>();
        for (EntityLivingBase e : world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (e.isDead || (e == mc.player && mc.gameSettings.thirdPersonView == 0)) {
                continue; // себя в первом лице не рисуем: нить пошла бы прямо в камеру
            }
            double dx = e.posX - f.cx;
            double dz = e.posZ - f.cz;
            if (dx * dx + dz * dz > r * r) {
                continue;
            }
            found.add(new double[] {e.posX, e.posY + e.height * 0.6, e.posZ, dx * dx + dz * dz});
        }
        Collections.sort(found, (p, q) -> Double.compare(p[3], q[3]));
        int n = Math.min(3, found.size());
        double[][] out = new double[n][];
        for (int i = 0; i < n; i++) {
            out[i] = found.get(i);
        }
        cache.targets = out;
    }

    /** Обрезает каждую нить по первому твёрдому блоку на пути (молния упирается в стену или землю). */
    private static List<ElectraBolts.Bolt> truncate(World world, List<ElectraBolts.Bolt> bolts) {
        List<ElectraBolts.Bolt> out = new ArrayList<>(bolts.size());
        for (ElectraBolts.Bolt b : bolts) {
            double[][] pts = b.pts;
            int keep = pts.length;
            double[] hit = null;
            for (int i = 0; i + 1 < pts.length; i++) {
                RayTraceResult r = world.rayTraceBlocks(new Vec3d(pts[i][0], pts[i][1], pts[i][2]),
                        new Vec3d(pts[i + 1][0], pts[i + 1][1], pts[i + 1][2]), false, true, false);
                if (r != null && r.typeOfHit == RayTraceResult.Type.BLOCK) {
                    keep = i + 1;
                    hit = new double[] {r.hitVec.x, r.hitVec.y, r.hitVec.z};
                    break;
                }
            }
            if (hit == null) {
                out.add(b);
            } else if (keep >= 1) {
                double[][] cut = new double[keep + 1][];
                System.arraycopy(pts, 0, cut, 0, keep);
                cut[keep] = hit;
                out.add(new ElectraBolts.Bolt(cut, b.depth, b.power));
            }
        }
        return out;
    }

    // ---------- примитивы

    /** Рисует нити тремя проходами: широкое слабое сияние, среднее, тонкая яркая сердцевина. Толщина постоянна на экране (около 2.5 пикселей). */
    private static void drawBolts(List<ElectraBolts.Bolt> bolts, double alpha) {
        if (alpha < 0.01) {
            return;
        }
        for (ElectraBolts.Bolt b : bolts) {
            double a = alpha * b.power;
            if (a < 0.02) {
                continue;
            }
            double taper = b.depth == 0 ? 1.0 : b.depth == 1 ? 0.78 : 0.6;
            if (b.depth < 2) {
                ribbon(b.pts, halfPx * taper * 7.0, 0.25F, 0.42F, 1.0F, (float) (a * 0.10));
            }
            ribbon(b.pts, halfPx * taper * 3.0, 0.45F, 0.62F, 1.0F, (float) (a * 0.36));
            ribbon(b.pts, halfPx * taper, 0.95F, 0.97F, 1.0F, (float) Math.min(1.0, a * 1.1));
        }
    }

    /**
     * Лента вдоль ломаной: повёрнута лицом к камере, полуширина в каждой точке {@code halfPixels} пикселей экрана (дальше шире в блоках, ближе уже,
     * но не тоньше 4 мм). Поперёк ленты яркость идёт градиентом (яркая середина, прозрачные края), к концу нить сужается и тускнеет.
     */
    private static void ribbon(double[][] pts, double halfPixels, float r, float g, float b, float a) {
        int n = pts.length;
        if (n < 2) {
            return;
        }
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
            double sx = dy * vz - dz * vy;
            double sy = dz * vx - dx * vz;
            double sz = dx * vy - dy * vx;
            double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (len < 1.0e-12) {
                sx = 1.0;
                sy = 0.0;
                sz = 0.0;
                len = 1.0;
            }
            double dist = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double half = Math.max(halfPixels * pixelScale * dist, 0.004) * (1.0 - 0.55 * i / (double) (n - 1));
            side[i][0] = sx / len * half;
            side[i][1] = sy / len * half;
            side[i][2] = sz / len * half;
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < n - 1; i++) {
            float a0 = a * (1.0F - 0.65F * i / (float) (n - 1));
            float a1 = a * (1.0F - 0.65F * (i + 1) / (float) (n - 1));
            double[] c0 = pts[i];
            double[] c1 = pts[i + 1];
            double[] s0 = side[i];
            double[] s1 = side[i + 1];
            buf.pos(c0[0] - s0[0], c0[1] - s0[1], c0[2] - s0[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c0[0], c0[1], c0[2]).color(r, g, b, a0).endVertex();
            buf.pos(c1[0], c1[1], c1[2]).color(r, g, b, a1).endVertex();
            buf.pos(c1[0] - s1[0], c1[1] - s1[1], c1[2] - s1[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c0[0], c0[1], c0[2]).color(r, g, b, a0).endVertex();
            buf.pos(c0[0] + s0[0], c0[1] + s0[1], c0[2] + s0[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c1[0] + s1[0], c1[1] + s1[1], c1[2] + s1[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c1[0], c1[1], c1[2]).color(r, g, b, a1).endVertex();
        }
        tess.draw();
    }

    /** Мягкое круглое свечение лицом к камере: яркость падает от центра к краю по плавному профилю. */
    private static void drawGlow(double x, double y, double z, double radius, double alpha, float r, float g, float b) {
        if (alpha <= 0.004) {
            return;
        }
        int steps = 20;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int k = 0; k + 1 < RING_R.length; k++) {
            double r0 = RING_R[k] * radius;
            double r1 = RING_R[k + 1] * radius;
            float a0 = (float) (RING_A[k] * alpha);
            float a1 = (float) (RING_A[k + 1] * alpha);
            for (int j = 0; j < steps; j++) {
                double ang0 = Math.PI * 2.0 * j / steps;
                double ang1 = Math.PI * 2.0 * (j + 1) / steps;
                vertex(buf, x, y, z, r0, ang0, r, g, b, a0);
                vertex(buf, x, y, z, r1, ang0, r, g, b, a1);
                vertex(buf, x, y, z, r1, ang1, r, g, b, a1);
                vertex(buf, x, y, z, r0, ang1, r, g, b, a0);
            }
        }
        tess.draw();
    }

    private static void vertex(BufferBuilder buf, double x, double y, double z, double rad, double ang, float r, float g, float b, float a) {
        double c = Math.cos(ang) * rad;
        double s = Math.sin(ang) * rad;
        buf.pos(x + rightX * c + upX * s, y + upY * s, z + rightZ * c + upZ * s).color(r, g, b, a).endVertex();
    }
}
