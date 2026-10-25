package ru.despitechernobyl.mc.client.anomaly;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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
 * Молнии аномалии «Электра», по видео-референсу автора («Электра idle/blast»).
 * <ul>
 * <li><b>Покой:</b> по земле ползёт тонкая ветвистая сеть белых трещин (растёт от центра и плавно гаснет, две сети внахлёст, чтобы
 * всегда что-то было), в центре дёргается короткая дуга с мягким свечением, изредка вспыхивает местный разряд (шар света и больше трещин).</li>
 * <li><b>Зарядка:</b> то же самое, но чаще, ярче и гуще (плавно нарастает за секунду).</li>
 * <li><b>Разряд:</b> за доли секунды вырастает густое дерево ветвящихся молний (сверху вниз, в стороны и по земле), земля вспыхивает белым,
 * весь кадр заливает бледно-лавандовая засветка (сильнее, чем ближе игрок); за ~1.5 с всё плавно затухает до тонкой сетки у земли.
 * Структура молний обновляется ~14 раз в секунду (потрескивание), яркость и рост идут по плавным кривым.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class ElectraArcs {

    /** Длительность разряда, секунд (дальше только тонкая сетка и затухание засветки). */
    private static final double BURST_SECONDS = 1.6;
    private static final double DRAW_DISTANCE = 72.0;
    /** Период обновления формы молний, секунд (как покадровая анимация видео). */
    private static final double SLOT = 1.0 / 14.0;
    /** Жизнь одной сети трещин в покое, секунд. */
    private static final double WEB_LIFE = 1.2;
    /** Как часто в покое случается местный разряд, секунд. */
    private static final double LOCAL_PERIOD = 4.6;

    /** Одна ломаная молнии: точки, уровень ветвления (0 ствол, 1.. ветки), задержка начала роста (0..1) и лежит ли она на земле. */
    private static final class Poly {
        final double[][] pts;
        final int depth;
        final double delay;
        final boolean flat;

        Poly(double[][] pts, int depth, double delay, boolean flat) {
            this.pts = pts;
            this.depth = depth;
            this.delay = delay;
            this.flat = flat;
        }
    }

    private static final class Burst {
        final BlockPos pos;
        final int radius;
        final long start;
        final long seed;
        long slot = -1;
        List<Poly> tree = new ArrayList<>();

        Burst(BlockPos pos, int radius) {
            this.pos = pos;
            this.radius = radius;
            this.start = System.nanoTime();
            this.seed = this.start ^ (pos.toLong() * 31L);
        }
    }

    private static final class Web {
        long index = Long.MIN_VALUE;
        List<Poly> polys = new ArrayList<>();
    }

    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final Map<Long, Web> WEBS = new HashMap<>();
    private static final Map<Long, List<Poly>> BOLTS = new HashMap<>();
    private static final Map<Long, Long> BOLT_SLOTS = new HashMap<>();
    private static double camX;
    private static double camY;
    private static double camZ;
    private static double rightX;
    private static double rightZ;
    private static double upX;
    private static double upY;
    private static double upZ;

    private ElectraArcs() {
    }

    /** Электра в {@code pos} ударила: запускаем разряд (вызывается с клиентского потока). */
    static void discharge(BlockPos pos, int radius) {
        BURSTS.add(new Burst(pos.toImmutable(), radius));
    }

    // ---------- плавные кривые

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    /** Плавный «случайный» сигнал 0..1 (сумма синусов). */
    private static double noise(double x) {
        return 0.5 + 0.28 * Math.sin(x * 2.1) + 0.22 * Math.sin(x * 3.7 + 1.3);
    }

    /** Яркость разряда по времени: быстрый подъём, короткая полка, плавное затухание. */
    private static double blastEnvelope(double t) {
        if (t < 0.0) {
            return 0.0;
        }
        double attack = smooth(t / 0.05);
        double decay = t < 0.12 ? 1.0 : Math.exp(-(t - 0.12) / 0.34);
        return attack * decay;
    }

    // ---------- построение молний

    private static void norm(double[] v) {
        double len = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (len < 1.0e-9) {
            v[0] = 0.0;
            v[1] = 1.0;
            v[2] = 0.0;
        } else {
            v[0] /= len;
            v[1] /= len;
            v[2] /= len;
        }
    }

    private static double[] randomUnit(Random rng, boolean flat) {
        double[] v = {rng.nextGaussian(), flat ? 0.0 : rng.nextGaussian(), rng.nextGaussian()};
        norm(v);
        return v;
    }

    /**
     * Растит ветвистую молнию. Форма ствола строится «смещением середины»: отрезок делится пополам, середина сдвигается вбок на случайную
     * величину, и так несколько раз с уменьшением сдвига вдвое: получаются и крупные изгибы, и мелкая зубчатость, как у настоящей молнии.
     * Ветки отходят от случайных точек ствола под углом (с уклоном вниз), короче и тоньше родителя, и начинают расти чуть позже ({@code delay}).
     *
     * @param seg грубый шаг в блоках: настоящий шаг в 2.5 раза мельче (чем длиннее молния, тем больше точек, но не больше 65)
     */
    private static void grow(List<Poly> out, Random rng, double[] start, double[] dir, double length, int depth, int maxDepth, double delay,
                             double seg, boolean flat, double childChance) {
        double[] d = dir.clone();
        if (flat) {
            d[1] = 0.0;
        }
        norm(d);
        double[] end = {start[0] + d[0] * length, start[1] + d[1] * length, start[2] + d[2] * length};
        int levels = (int) Math.max(3, Math.min(6, Math.ceil(Math.log(length / (seg * 0.4)) / Math.log(2.0))));
        double[][] pts = jag(rng, start, end, levels, 0.24, flat);
        out.add(new Poly(pts, depth, delay, flat));
        if (depth >= maxDepth) {
            return;
        }
        double chance = childChance * (depth == 0 ? 1.0 : depth == 1 ? 0.8 : 0.55) * 0.55; // шанс на каждую 2-ю точку из-за мелкого шага
        for (int i = 3; i < pts.length - 2; i++) {
            if (rng.nextDouble() >= chance * (depth == 0 ? 0.55 : 1.0) * Math.min(1.0, 22.0 / pts.length) * 1.4) {
                continue;
            }
            double[] t = {pts[i + 1][0] - pts[i - 1][0], pts[i + 1][1] - pts[i - 1][1], pts[i + 1][2] - pts[i - 1][2]};
            norm(t);
            double[] r = randomUnit(rng, flat);
            double[] cd = {t[0] * 0.5 + r[0] * 0.9, t[1] * 0.5 + r[1] * 0.9 - (flat ? 0.0 : 0.12), t[2] * 0.5 + r[2] * 0.9};
            if (flat) {
                cd[1] = 0.0;
            }
            norm(cd);
            double cl = length * (0.16 + 0.26 * rng.nextDouble()) * (depth == 0 ? 1.0 : 0.85);
            grow(out, rng, pts[i], cd, cl, depth + 1, maxDepth, Math.min(1.0, delay + (double) i / pts.length * 0.35 + 0.05), seg, flat, childChance);
        }
    }

    /** Ломаная от {@code a} к {@code b} смещением середины: {@code levels} делений, сдвиг середины {@code amp} от длины отрезка, уменьшается ×0.55. */
    private static double[][] jag(Random rng, double[] a, double[] b, int levels, double amp, boolean flat) {
        List<double[]> pts = new ArrayList<>();
        pts.add(a.clone());
        pts.add(b.clone());
        double scale = amp;
        for (int lv = 0; lv < levels; lv++) {
            List<double[]> next = new ArrayList<>(pts.size() * 2);
            for (int i = 0; i < pts.size() - 1; i++) {
                double[] p0 = pts.get(i);
                double[] p1 = pts.get(i + 1);
                double dx = p1[0] - p0[0];
                double dy = p1[1] - p0[1];
                double dz = p1[2] - p0[2];
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double[] r = randomUnit(rng, flat);
                // сдвиг только поперёк отрезка
                double dot = (r[0] * dx + r[1] * dy + r[2] * dz) / (len < 1.0e-9 ? 1.0 : len * len);
                double ox = r[0] - dx * dot;
                double oy = r[1] - dy * dot;
                double oz = r[2] - dz * dot;
                double ol = Math.sqrt(ox * ox + oy * oy + oz * oz);
                double k = ol < 1.0e-9 ? 0.0 : len * scale * (0.4 + 0.6 * rng.nextDouble()) / ol;
                next.add(p0);
                next.add(new double[] {(p0[0] + p1[0]) * 0.5 + ox * k, (p0[1] + p1[1]) * 0.5 + (flat ? 0.0 : oy * k), (p0[2] + p1[2]) * 0.5 + oz * k});
            }
            next.add(pts.get(pts.size() - 1));
            pts = next;
            scale *= 0.55;
        }
        return pts.toArray(new double[0][]);
    }

    /** Дерево молний разряда: сверху вниз по зоне, веером в стороны над землёй и плоские трещины по земле. */
    private static List<Poly> blastTree(long seed, double cx, double cy, double cz, int radius) {
        Random rng = new Random(seed);
        List<Poly> out = new ArrayList<>();
        // вид разряда крупнее самой зоны (как на видео-референсе, где молнии заполняют весь кадр)
        double reach = radius * 1.6 + 2.0;
        int arcs = ElectraRules.arcCount(radius) + 4;
        double height = 3.6 + 0.35 * reach;
        double seg = 0.30 + 0.03 * reach;
        for (int i = 0; i < arcs; i++) {
            // сверху вниз: из точки над центром в случайную точку зоны
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(0.15 + 0.85 * rng.nextDouble()) * reach;
            double[] start = {cx + (rng.nextDouble() - 0.5) * 0.8, cy + height, cz + (rng.nextDouble() - 0.5) * 0.8};
            double[] dir = {cx + Math.cos(ang) * dist - start[0], cy + 0.05 - start[1], cz + Math.sin(ang) * dist - start[2]};
            norm(dir);
            double len = Math.sqrt(Math.pow(cx + Math.cos(ang) * dist - start[0], 2) + height * height + Math.pow(cz + Math.sin(ang) * dist - start[2], 2));
            grow(out, rng, start, dir, len, 0, 4, 0.0, seg, false, 0.30);
        }
        for (int i = 0; i < arcs; i++) {
            // веером в стороны на высоте груди и выше
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double[] start = {cx, cy + 0.8 + rng.nextDouble() * 1.4, cz};
            double[] dir = {Math.cos(ang), 0.15 + rng.nextDouble() * 0.5, Math.sin(ang)};
            norm(dir);
            grow(out, rng, start, dir, reach * (0.8 + 0.5 * rng.nextDouble()), 0, 4, 0.05, seg, false, 0.28);
        }
        for (int i = 0; i < arcs; i++) {
            // по земле от центра
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double[] start = {cx, cy + 0.04, cz};
            double[] dir = {Math.cos(ang), 0.0, Math.sin(ang)};
            grow(out, rng, start, dir, reach * (0.9 + 0.5 * rng.nextDouble()), 0, 4, 0.0, seg * 0.8, true, 0.32);
        }
        return out;
    }

    /** Плоская сеть трещин на земле: {@code trunks} стволов от случайных точек у центра, наружу. */
    private static List<Poly> groundWeb(long seed, double cx, double cy, double cz, int radius, int trunks) {
        Random rng = new Random(seed);
        List<Poly> out = new ArrayList<>();
        double seg = 0.22 + 0.02 * radius;
        for (int i = 0; i < trunks; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double near = rng.nextDouble() * radius * 0.35;
            double[] start = {cx + Math.cos(ang) * near, cy + 0.04, cz + Math.sin(ang) * near};
            double out2 = ang + (rng.nextDouble() - 0.5) * 1.4;
            double[] dir = {Math.cos(out2), 0.0, Math.sin(out2)};
            grow(out, rng, start, dir, radius * (0.45 + 0.55 * rng.nextDouble()), 0, 3, 0.0, seg, true, 0.26);
        }
        return out;
    }

    /** Короткая вертикальная дуга у центра (мерцает в покое). */
    private static List<Poly> centerBolt(long seed, double cx, double cy, double cz, double height) {
        Random rng = new Random(seed);
        List<Poly> out = new ArrayList<>();
        int count = 1 + rng.nextInt(2);
        for (int i = 0; i < count; i++) {
            double[] start = {cx + (rng.nextDouble() - 0.5) * 0.4, cy + 0.05, cz + (rng.nextDouble() - 0.5) * 0.4};
            double[] dir = {(rng.nextDouble() - 0.5) * 0.8, 1.0, (rng.nextDouble() - 0.5) * 0.8};
            norm(dir);
            grow(out, rng, start, dir, height * (0.6 + 0.6 * rng.nextDouble()), 0, 2, 0.0, 0.16, false, 0.2);
        }
        return out;
    }

    // ---------- отрисовка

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
        long now = System.nanoTime();
        double time = now / 1.0e9;
        double flash = 0.0; // общая засветка кадра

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
            flash = Math.max(flash, drawIdle(a, time, px, py, pz));
        }

        for (Iterator<Burst> it = BURSTS.iterator(); it.hasNext(); ) {
            Burst b = it.next();
            double t = (now - b.start) / 1.0e9;
            if (t > BURST_SECONDS) {
                it.remove();
                continue;
            }
            flash = Math.max(flash, drawBurst(b, t, px, py, pz));
        }

        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();

        if (flash > 0.004) {
            drawFlash(mc, (float) Math.min(0.8, flash));
        }
    }

    /** Покой и зарядка: сеть трещин, дуга в центре, свечение, местные вспышки. Возвращает силу засветки кадра. */
    private static double drawIdle(TileEntityAnomaly a, double time, double px, double py, double pz) {
        BlockPos pos = a.getPos();
        int radius = a.getRadius();
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        double charge = AnomalyEffects.electraCharge(pos);
        double phase = pos.getX() * 0.37 + pos.getZ() * 0.61;
        double dist = Math.sqrt((cx - px) * (cx - px) + (cy - py) * (cy - py) + (cz - pz) * (cz - pz));

        // две сети трещин внахлёст: каждая растёт от центра, держится и плавно гаснет
        for (int k = 0; k < 2; k++) {
            double x = (time + phase) / WEB_LIFE + k * 0.5;
            long index = (long) Math.floor(x);
            double u = x - index;
            long key = pos.toLong() * 3L + k;
            Web web = WEBS.get(key);
            if (web == null) {
                web = new Web();
                WEBS.put(key, web);
            }
            if (web.index != index) {
                web.index = index;
                web.polys = groundWeb(index * 7919L + key, cx, cy, cz, radius, 3 + (int) Math.round(charge * 4.0) + (radius >= 5 ? 1 : 0));
            }
            double alpha = smooth(u / 0.15) * smooth((1.0 - u) / 0.4) * (0.55 + 0.45 * charge);
            double grow = smooth(u / 0.5) * 1.5;
            drawPolys(web.polys, grow, 1.0, 0.028, 0.9F, 0.94F, 1.0F, alpha, dist, true);
        }

        // дуга в центре: мерцает по плавному сигналу, чаще и выше при зарядке
        double n = noise(time * 6.0 + phase);
        double thr = 0.60 - 0.25 * charge;
        double boltAlpha = clamp01((n - thr) / 0.25);
        double glow = 0.10 + 0.5 * charge;
        if (boltAlpha > 0.0) {
            long slot = (long) Math.floor(time / SLOT);
            long key = pos.toLong();
            Long last = BOLT_SLOTS.get(key);
            if (last == null || last != slot) {
                BOLT_SLOTS.put(key, slot);
                BOLTS.put(key, centerBolt(slot * 104729L + key, cx, cy, cz, 0.9 + 0.7 * charge + 0.12 * radius));
            }
            drawPolys(BOLTS.get(key), 3.0, 1.0, 0.032, 0.88F, 0.95F, 1.0F, boltAlpha * (0.6 + 0.4 * charge), dist, false);
            glow += 0.35 * boltAlpha;
        }
        drawGlow(cx, cy + 0.7, cz, 0.45 + 0.55 * charge + 0.04 * radius, (float) (glow * 0.45), 0.62F, 0.7F, 1.0F);

        // местный разряд: шар света и больше трещин, плавная вспышка
        double lx = (time + phase * 1.7) / LOCAL_PERIOD;
        long lIndex = (long) Math.floor(lx);
        double lu = (lx - lIndex) * LOCAL_PERIOD / 0.55;
        double flashNear = 0.0;
        if (lu < 1.0) {
            double e = Math.sin(Math.PI * lu);
            e *= e;
            long key = pos.toLong() * 3L + 2L;
            Web web = WEBS.get(key);
            if (web == null) {
                web = new Web();
                WEBS.put(key, web);
            }
            if (web.index != lIndex) {
                web.index = lIndex;
                web.polys = groundWeb(lIndex * 15485863L + key, cx, cy, cz, radius, 5);
            }
            drawPolys(web.polys, smooth(lu / 0.6) * 1.5, 1.0, 0.03, 0.92F, 0.95F, 1.0F, e, dist, true);
            drawGlow(cx, cy + 0.9, cz, 0.8 + 0.07 * radius, (float) (0.55 * e), 0.7F, 0.76F, 1.0F);
            flashNear = 0.07 * e * proximity(dist, radius);
        }
        return flashNear + 0.04 * charge * proximity(dist, radius);
    }

    /** Разряд: дерево молний, белая земля, свечение; возвращает силу засветки кадра. */
    private static double drawBurst(Burst b, double t, double px, double py, double pz) {
        double cx = b.pos.getX() + 0.5;
        double cy = b.pos.getY();
        double cz = b.pos.getZ() + 0.5;
        double env = blastEnvelope(t);
        double dist = Math.sqrt((cx - px) * (cx - px) + (cy - py) * (cy - py) + (cz - pz) * (cz - pz));
        long slot = (long) Math.floor(t / SLOT);
        if (b.slot != slot) {
            b.slot = slot;
            b.tree = blastTree(b.seed + slot * 7919L, cx, cy, cz, b.radius);
        }
        // рост: в первые доли секунды молнии вырастают от ствола к веткам, потом дерево целиком и редеет до тонкой сетки
        double grow = t < 0.22 ? t / 0.06 : 3.0;
        double keep = 1.0 - 0.7 * clamp01((t - 0.3) / 1.0);
        // земля вспыхивает белым и тут же тускнеет
        drawGround(cx, cy + 0.06, cz, b.radius * 1.6 + 2.0, (float) (0.35 * env));
        drawGlow(cx, cy + 1.8, cz, b.radius * 1.4 + 2.0, (float) (0.35 * env), 0.66F, 0.66F, 1.0F);
        drawPolys(b.tree, grow, keep, 0.04, 0.92F, 0.94F, 1.0F, env, dist, false);
        return 0.4 * env * proximity(dist, b.radius);
    }

    /** Чем ближе игрок к аномалии, тем сильнее засветка кадра (внутри зоны полная, дальше убывает). */
    private static double proximity(double dist, int radius) {
        return clamp01(1.0 - Math.max(0.0, dist - radius) / (radius * 5.0 + 12.0));
    }

    /**
     * Рисует молнии лентами в два прохода (мягкое свечение и яркая сердцевина).
     *
     * @param grow   прогресс роста: ствол показывается сразу, ветки позже ({@code delay}), 0 ничего, 1.5+ всё
     * @param keep   доля показываемых веток 0..1 (редеет при затухании); стволы остаются
     * @param half   полуширина ствола в блоках (ветки тоньше), у далёких молний растёт, чтобы линия не пропадала
     * @param alpha  общая яркость
     * @param flatOn если истинно, плоские ломаные лежат на земле лентой вверх, иначе все лентой к камере
     */
    private static void drawPolys(List<Poly> polys, double grow, double keep, double half, float r, float g, float b, double alpha, double dist,
                                  boolean flatOn) {
        if (alpha <= 0.002 || polys == null) {
            return;
        }
        double distScale = Math.max(1.0, dist / 16.0);
        int idx = 0;
        for (Poly p : polys) {
            idx++;
            if (p.depth > 0 && keep < 1.0 && ((idx * 2654435761L >>> 7) & 1023L) / 1023.0 > keep) {
                continue;
            }
            double reveal = clamp01((grow - p.delay * 1.0) / 0.4);
            if (reveal <= 0.0) {
                continue;
            }
            double w = half * Math.pow(0.68, p.depth) * distScale;
            double[][] pts = p.pts;
            int n = Math.max(2, (int) Math.ceil((pts.length - 1) * reveal) + 1);
            n = Math.min(n, pts.length);
            // внешнее свечение ограничено по ширине, иначе у ближних молний оно превращается в широкие бледные плашки
            ribbon(pts, n, Math.min(w * 6.0, 0.10 * distScale), r * 0.5F, g * 0.6F, b, (float) (alpha * 0.2), p.flat);
            ribbon(pts, n, Math.min(w * 2.4, 0.05 * distScale), r * 0.8F, g * 0.88F, b, (float) (alpha * 0.55), p.flat);
            ribbon(pts, n, w * 1.1, 1.0F, 1.0F, 1.0F, (float) Math.min(1.0, alpha * 1.15), p.flat);
        }
    }

    /**
     * Лента вдоль ломаной ({@code n} первых точек): на земле лежит плашмя, иначе повёрнута лицом к камере. Ширина плавно сужается к концу,
     * яркость тоже; поперёк ленты яркость идёт градиентом (яркая середина, прозрачные края), поэтому линия выглядит мягкой, без резких квадратных краёв.
     */
    private static void ribbon(double[][] pts, int n, double half, float r, float g, float b, float a, boolean flat) {
        double[][] side = new double[n][3];
        for (int i = 0; i < n; i++) {
            double[] p0 = pts[Math.max(0, i - 2)];
            double[] p1 = pts[Math.min(n - 1, i + 2)];
            double dx = p1[0] - p0[0];
            double dy = p1[1] - p0[1];
            double dz = p1[2] - p0[2];
            double sx;
            double sy;
            double sz;
            if (flat) {
                sx = -dz;
                sy = 0.0;
                sz = dx;
            } else {
                double vx = camX - pts[i][0];
                double vy = camY - pts[i][1];
                double vz = camZ - pts[i][2];
                sx = dy * vz - dz * vy;
                sy = dz * vx - dx * vz;
                sz = dx * vy - dy * vx;
            }
            double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (len < 1.0e-9) {
                sx = 1.0;
                sy = 0.0;
                sz = 0.0;
                len = 1.0;
            }
            double taper = 1.0 - 0.6 * i / (double) Math.max(1, n - 1);
            side[i][0] = sx / len * half * taper;
            side[i][1] = sy / len * half * taper;
            side[i][2] = sz / len * half * taper;
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < n - 1; i++) {
            float a0 = a * (1.0F - 0.7F * i / (float) (n - 1));
            float a1 = a * (1.0F - 0.7F * (i + 1) / (float) (n - 1));
            double[] c0 = pts[i];
            double[] c1 = pts[i + 1];
            double[] s0 = side[i];
            double[] s1 = side[i + 1];
            // левая половина ленты: край прозрачный, середина яркая
            buf.pos(c0[0] - s0[0], c0[1] - s0[1], c0[2] - s0[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c0[0], c0[1], c0[2]).color(r, g, b, a0).endVertex();
            buf.pos(c1[0], c1[1], c1[2]).color(r, g, b, a1).endVertex();
            buf.pos(c1[0] - s1[0], c1[1] - s1[1], c1[2] - s1[2]).color(r, g, b, 0.0F).endVertex();
            // правая половина
            buf.pos(c0[0], c0[1], c0[2]).color(r, g, b, a0).endVertex();
            buf.pos(c0[0] + s0[0], c0[1] + s0[1], c0[2] + s0[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c1[0] + s1[0], c1[1] + s1[1], c1[2] + s1[2]).color(r, g, b, 0.0F).endVertex();
            buf.pos(c1[0], c1[1], c1[2]).color(r, g, b, a1).endVertex();
        }
        tess.draw();
    }

    /** Мягкое круглое свечение (веер треугольников: в центре {@code alpha}, к краю 0), обращено лицом к камере. */
    private static void drawGlow(double x, double y, double z, double radius, float alpha, float r, float g, float b) {
        if (alpha <= 0.003F) {
            return;
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(x, y, z).color(r, g, b, alpha).endVertex();
        int steps = 24;
        for (int i = 0; i <= steps; i++) {
            double ang = Math.PI * 2.0 * i / steps;
            double c = Math.cos(ang) * radius;
            double s = Math.sin(ang) * radius;
            buf.pos(x + rightX * c + upX * s, y + upY * s, z + rightZ * c + upZ * s).color(r, g, b, 0.0F).endVertex();
        }
        tess.draw();
    }

    /** Белая вспышка на земле: диск, плашмя, яркий у центра и прозрачный по краю. */
    private static void drawGround(double x, double y, double z, double radius, float alpha) {
        if (alpha <= 0.003F) {
            return;
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(x, y, z).color(0.85F, 0.88F, 1.0F, alpha).endVertex();
        int steps = 32;
        for (int i = 0; i <= steps; i++) {
            double ang = Math.PI * 2.0 * i / steps;
            buf.pos(x + Math.cos(ang) * radius, y, z + Math.sin(ang) * radius).color(0.7F, 0.76F, 1.0F, 0.0F).endVertex();
        }
        tess.draw();
    }

    /** Заливка всего кадра бледно-лавандовым светом (аддитивно). */
    private static void drawFlash(Minecraft mc, float alpha) {
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        GlStateManager.disableDepth();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.matrixMode(5889);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, w, 0.0, h, -1.0, 1.0);
        GlStateManager.matrixMode(5888);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(0.0, 0.0, 0.0).color(0.55F, 0.5F, 0.95F, alpha).endVertex();
        buf.pos(w, 0.0, 0.0).color(0.55F, 0.5F, 0.95F, alpha).endVertex();
        buf.pos(w, h, 0.0).color(0.66F, 0.6F, 1.0F, alpha).endVertex();
        buf.pos(0.0, h, 0.0).color(0.66F, 0.6F, 1.0F, alpha).endVertex();
        tess.draw();
        GlStateManager.matrixMode(5889);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(5888);
        GlStateManager.popMatrix();
        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
