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
import ru.despitechernobyl.core.anomaly.FryStream;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Вид аномалии «Жарка». Ритм и огибающие считает {@link FryLook}, поток пламени {@link FryStream} (без Minecraft, с тестами), здесь рисование:
 * <ul>
 * <li><b>Столб пламени</b> это поток из десятков клубов: клуб это картинка из атласа {@code textures/fx/fry_flame.png} (16 кадров жизни
 * пламени, сетка 4x4, рисует {@code tools/gen_fry_textures.py}: объёмный рендер с шумом, цветом чёрного тела и мягкой прозрачностью), кадр выбирается
 * по возрасту клуба, соседние кадры плавно перетекают. Клубы повёрнуты лицом к игроку вокруг вертикальной оси, нарисованы от дальних к ближним и
 * смешиваются «с предумноженной прозрачностью» (светятся добавлением, но закрывают фон, поэтому днём пламя не бледнеет). При выбросе вылетает
 * несколько больших клубов (огненный шар), потом столб горит ровно несколько секунд, потом угасает: внизу гаснет первым, верх ещё летит и тает.</li>
 * <li><b>Разогрев</b> перед горением: земля краснеет, угольки разгораются, у земли встаёт низкое пламя.</li>
 * <li><b>Искры</b> ({@code fry_spark.png}, мягкая точка): летят вверх, остывают от жёлтого к красному. Угольки на земле светятся тем же спрайтом.</li>
 * <li><b>Тёплый свет и свечение:</b> земля и предметы вокруг пламени освещаются оранжевым светом (шейдер {@link AnomalyLightShader}) и у
 * ярких частей мягкое сияние (bloom).</li>
 * <li><b>Покой:</b> почти тихо: тлеющие угольки дышат, изредка вспыхивает маленький язычок (плавно растёт и опадает), воздух дрожит (марево
 * рисует {@link AnomalyDistortionRenderer} по {@link #heat}). Всё по времени, без рваного мерцания.</li>
 * </ul>
 * Своё пламя можно нарисовать поверх файлов текстур (те же имена, раскладка кадров 4x4): игра подхватит после перезапуска.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class FryFlames {

    private static final double DRAW_DISTANCE = 72.0;
    private static final int EMBERS = 10;
    private static final int COLS = 4;
    private static final int ROWS = 4;
    /** Отступ от границы кадра в атласе (полпикселя при 512x768), чтобы плавная фильтрация не цепляла соседний кадр. */
    private static final double INSET_U = 0.5 / 512.0;
    private static final double INSET_V = 0.5 / 768.0;
    /** Какую долю ширины кадра занимает тело клуба: по ней размер клуба превращается в размер картинки. */
    private static final double BODY_FRACTION = 0.62;
    private static final ResourceLocation TEX_FLAME = new ResourceLocation(Reference.MOD_ID, "textures/fx/fry_flame.png");
    private static final ResourceLocation TEX_SPARK = new ResourceLocation(Reference.MOD_ID, "textures/fx/fry_spark.png");

    private static final class Eruption {
        final BlockPos pos;
        final long start;
        final double flame;
        final double fade;

        Eruption(BlockPos pos, double flame, double fade) {
            this.pos = pos;
            this.start = AnomalyClock.nanoTime();
            this.flame = flame;
            this.fade = fade;
        }

        double lastSeconds() {
            return FryLook.endSeconds(flame, fade) + FryLook.AFTERGLOW_SECONDS + 0.5;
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
        double flame = FryLook.DEFAULT_FLAME_SECONDS;
        double fade = FryLook.DEFAULT_FADE_SECONDS;
        long seed;
        double time;
        double level;
        double body;
        double light;
        double weight;
        double sky;
    }

    /** Клуб, готовый к рисованию: мировые положения и размеры в блоках. */
    private static final class Quad {
        double x;
        double y;
        double z;
        double halfWidth;
        double halfHeight;
        double lean;
        double frame;
        double alpha;
        double heat;
        boolean flip;
        double dist2;
    }

    private static final List<Eruption> ERUPTIONS = new ArrayList<>();
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);
    private static final int MAX_QUADS = FryStream.PUFFS + FryStream.BURST + 2 * FryLook.LANES + 4;
    private static final Quad[] QUADS = new Quad[MAX_QUADS];
    private static final FryStream.Puff PUFF = new FryStream.Puff();
    private static final FryStream.Spark SPARK = new FryStream.Spark();
    private static double camX;
    private static double camY;
    private static double camZ;

    static {
        for (int i = 0; i < QUADS.length; i++) {
            QUADS[i] = new Quad();
        }
    }

    private FryFlames() {
    }

    // ---------- состояние для других классов

    /** Жарка в {@code pos} выбросила пламя: запускаем горение (вызывается с клиентского потока). */
    static void erupt(BlockPos pos, double flameSeconds, double fadeSeconds) {
        for (int i = ERUPTIONS.size() - 1; i >= 0; i--) {
            if (ERUPTIONS.get(i).pos.equals(pos)) {
                ERUPTIONS.remove(i);
            }
        }
        ERUPTIONS.add(new Eruption(pos.toImmutable(), flameSeconds, fadeSeconds));
    }

    private static Eruption find(BlockPos pos) {
        for (Eruption e : ERUPTIONS) {
            if (e.pos.equals(pos)) {
                return e;
            }
        }
        return null;
    }

    /** Секунд с начала горения в {@code pos}, или -1, если горения нет. */
    public static double eruptSeconds(BlockPos pos) {
        Eruption e = find(pos);
        return e == null ? -1.0 : (AnomalyClock.nanoTime() - e.start) / 1.0e9;
    }

    /** Сила марева у жарки в {@code pos} (в покое 0.35, при разогреве и горении больше): для шейдера искажения воздуха. */
    public static double heat(BlockPos pos) {
        Eruption e = find(pos);
        double flame = e == null ? FryLook.DEFAULT_FLAME_SECONDS : e.flame;
        double fade = e == null ? FryLook.DEFAULT_FADE_SECONDS : e.fade;
        return FryLook.heat(AnomalyEffects.fryCharge(pos), eruptSeconds(pos), flame, fade);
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
            Eruption e = ERUPTIONS.get(i);
            if ((now - e.start) / 1.0e9 > e.lastSeconds()) {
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
            Fx f = computeFx(a, time);
            f.sky = sky;
            list.add(f);
            if (f.weight > 0.02 && (dominant == null || f.weight > dominant.weight)) {
                dominant = f;
            }
        }

        boolean post = ModConfig.ui.anomalyDistortion && dominant != null && AnomalyLightShader.ready();
        // свечение (bloom) понадобится только при настоящем пламени: решаем заранее, чтобы не копировать кадр зря
        AnomalyLightPost.Params bloomP = null;
        int[] bloomCapture = null;
        if (post && ModConfig.ui.electraBloom && dominant.body > 0.02) {
            AnomalyLightPost.Params pb = lightParams(dominant, mv, pr, px, py, pz);
            pb.mode = 1;
            if (AnomalyLightPost.fillCenter(pb, dominant.cx, dominant.cy + dominant.height * 0.4, dominant.cz, mv, pr, px, py, pz)) {
                double distEye = Math.max(0.5, -pb.centerEye[2]);
                double reachPx = dominant.height * pr[5] * h / (2.0 * distEye);
                pb.bloom = 2.2 * dominant.body * dominant.prox * (0.35 + 0.65 * (1.0 - sky));
                pb.bloomPx = h * 0.018;
                pb.regionPx = Math.min(h * 1.2, reachPx * 1.6 + h * 0.08);
                // свечение есть только внутри круга regionPx вокруг ядра: считаем и копируем только этот квадрат (плюс запас на размытие)
                pb.rect = AnomalyLightPost.squareAround(pb, pb.regionPx, w, h, 2.0);
                bloomCapture = AnomalyLightPost.expand(pb.rect, (int) Math.ceil(pb.bloomPx) + 3, w, h);
                bloomP = pb;
            }
        }
        if (post) {
            AnomalyLightPost.Params p = lightParams(dominant, mv, pr, px, py, pz);
            p.mode = 0;
            p.light = dominant.light * dominant.prox * (0.4 + 0.6 * (1.0 - sky)); // днём свет от огня слабее: земля не заливается
            p.dark = 0.0;
            // свет падает только на точки внутри шара lightRadius вокруг ядра: в остальном кадре проход ничего бы не менял
            p.rect = AnomalyLightPost.sphereRect(p, p.lightRadius, pr, w, h, 3.0);
            if (p.light > 0.001) {
                AnomalyLightPost.capture(w, h, AnomalyLightPost.SCENE, true, p.rect);
                AnomalyLightPost.run(w, h, p);
            }
            if (bloomP != null) {
                AnomalyLightPost.capture(w, h, AnomalyLightPost.BASE, false, bloomCapture); // кадр без пламени: пригодится для свечения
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

        if (bloomP != null) {
            AnomalyLightPost.capture(w, h, AnomalyLightPost.SCENE, false, bloomCapture);
            AnomalyLightPost.run(w, h, bloomP);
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

    private static Fx computeFx(TileEntityAnomaly a, double time) {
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
        Eruption e = find(pos);
        if (e != null) {
            f.t = (AnomalyClock.nanoTime() - e.start) / 1.0e9;
            f.flame = e.flame;
            f.fade = e.fade;
        }
        f.seed = pos.toLong() * 0x9E3779B97F4A7C15L;
        f.time = time;
        f.level = FryLook.level(f.charge, f.t);
        f.body = f.t >= 0.0 ? FryLook.body(f.t, f.flame, f.fade) : 0.0;
        double flick = FryLook.flicker(time, f.seed);
        if (f.t >= 0.0) {
            f.light = FryLook.light(f.t, f.flame, f.fade) * flick;
        } else if (f.charge > 0.0) {
            f.light = (0.08 + 0.5 * smooth(f.charge)) * flick;
        } else {
            f.light = 0.0;
        }
        f.weight = f.prox * f.light;
        return f;
    }

    // ---------- рисуем одну аномалию

    /** Свечение добавлением: для пятна на земле и общего сияния (рисует {@link AnomalyGlow}). */
    private static void additive() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    /** Картинки с предумноженной прозрачностью: цвет уже умножен на непрозрачность, яркие места светятся, но закрывают фон. */
    private static void premultiplied() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    /** Включает текстуру пламени или искры с плавной фильтрацией (для текстур вне атласа блоков Minecraft берёт «ближайший пиксель»). */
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
        double charge = f.charge;
        double chargeS = smooth(charge);
        double flick = FryLook.flicker(time, seed);
        double zoneR = Math.max(1.5, f.radius);
        double groundY = f.cy + 0.03;
        double emberT = t >= 0.0 ? FryLook.embers(t, f.flame, f.fade) : 0.0;
        double lightT = t >= 0.0 ? FryLook.light(t, f.flame, f.fade) : 0.0;
        double idle = FryLook.idleFade(charge, t, f.flame, f.fade);

        // --- земля: тёплое пятно света (светится добавлением, текстуры не нужны)
        GlStateManager.disableTexture2D();
        additive();
        double breath = 0.5 + 0.5 * Math.sin(time * 0.8 + AnomalyNoise.rand(seed, 0, 220) * 6.28);
        AnomalyGlow.ground(f.cx, groundY, f.cz, zoneR * 1.1 + 0.4, 0.035 + 0.03 * breath + 0.22 * chargeS + 0.22 * lightT, 1.0F, 0.34F, 0.08F);

        // --- спрайты: угольки, пламя, искры (одним смешиванием с предумноженной прозрачностью)
        premultiplied();
        useTexture(TEX_SPARK);
        beginDots(); // угольки и искры собираем в один буфер и рисуем одним вызовом (порядок тот же, картинка та же)
        double boost = emberT * 3.0 + chargeS * 2.5;
        if (f.dist < 56.0) {
            for (int i = 0; i < EMBERS; i++) {
                double ang = AnomalyNoise.rand(seed, i, 221) * Math.PI * 2.0;
                double dist = Math.sqrt(AnomalyNoise.rand(seed, i, 222)) * zoneR * 0.85;
                double a = FryLook.emberGlow(time, seed, i) * (0.6 + boost);
                double rad = 0.09 + 0.07 * AnomalyNoise.rand(seed, i, 223);
                dot(f.cx + Math.cos(ang) * dist, groundY + 0.04, f.cz + Math.sin(ang) * dist, rad * 1.5, Math.min(0.7, a), 1.0, 0.42, 0.12);
            }
        }
        if (t >= 0.0) {
            drawSparks(f);
        }
        endDots();
        // пламя нарисовано в атласе: собираем клубы, сортируем от дальних к ближним и рисуем одним проходом
        int n = collectQuads(f, idle);
        if (n > 0) {
            useTexture(TEX_FLAME);
            drawQuads(n, Math.min(1.0, flick + 0.04));
        }

        // --- общее свечение вокруг пламени: мягкий спрайт со сглаженным профилем (кольца AnomalyGlow на таком большом размере видны ступеньками)
        useTexture(TEX_SPARK);
        double dayDim = 0.25 + 0.75 * (1.0 - f.sky); // днём на ярком небе сияние выглядело бы белёсой дымкой: приглушаем
        if (f.body > 0.01) {
            halo(f.cx, f.cy + f.height * 0.45, f.cz, f.height * 0.95, 0.11 * f.body * flick * dayDim);
        } else if (t >= 0.0 && lightT > 0.01) {
            halo(f.cx, f.cy + 0.5, f.cz, f.height * 0.65, 0.08 * lightT * dayDim);
        }
    }

    /** Большое мягкое сияние лицом к камере: чистое добавление света (без затемнения фона), профиль берётся из спрайта искры. */
    private static void halo(double x, double y, double z, double half, double alpha) {
        if (alpha <= 0.003) {
            return;
        }
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        float a = (float) Math.min(1.0, alpha);
        float cr = a;
        float cg = a * 0.80F;
        float cb = a * 0.50F;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        double[][] corner = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        for (double[] c : corner) {
            double rx = c[0] * half;
            double ry = c[1] * half;
            buf.pos(x + AnomalyGlow.rightX * rx + AnomalyGlow.upX * ry, y + AnomalyGlow.upY * ry, z + AnomalyGlow.rightZ * rx + AnomalyGlow.upZ * ry)
                    .tex(c[2], c[3]).color(cr, cg, cb, a).endVertex();
        }
        tess.draw();
    }

    // ---------- сборка клубов

    /** Заполняет {@link #QUADS} клубами этой жарки (столб, огненный шар, язычки покоя), возвращает сколько их. */
    private static int collectQuads(Fx f, double idle) {
        int n = 0;
        double halfW = f.width * 0.5;
        // столб: при разогреве низкий, после выброса полный, при угасании ниже и слабее (внизу гаснет раньше)
        if (f.level > 0.02) {
            for (int i = 0; i < FryStream.PUFFS; i++) {
                if (!FryStream.puff(PUFF, f.seed, i, f.time, f.level, f.t, f.flame, f.fade)) {
                    continue;
                }
                n = fill(n, f, PUFF, f.cx + PUFF.x * halfW, f.cy + PUFF.y * f.height, f.cz + PUFF.z * halfW, PUFF.halfWidth * halfW, 1.0);
            }
        }
        // огненный шар при выбросе
        if (f.t > 0.0 && f.t < FryStream.BURST_SECONDS) {
            for (int k = 0; k < FryStream.BURST; k++) {
                if (!FryStream.burst(PUFF, f.seed, k, f.t)) {
                    continue;
                }
                n = fill(n, f, PUFF, f.cx + PUFF.x * halfW, f.cy + PUFF.y * f.height, f.cz + PUFF.z * halfW, PUFF.halfWidth * halfW, 1.0);
            }
        }
        // покой: изредка вспыхивает маленький язычок (один клуб, плавно растёт и тает)
        if (idle > 0.01 && f.dist < 56.0) {
            double zoneR = Math.max(1.5, f.radius);
            for (int lane = 0; lane < FryLook.LANES; lane++) {
                long cycle = FryLook.lickCycle(f.seed, lane, f.time);
                if (!FryLook.lickActive(f.seed, lane, cycle)) {
                    continue;
                }
                double u = FryLook.lickPhase(f.seed, lane, f.time);
                double env = FryLook.lickEnvelope(u) * idle;
                if (env < 0.02) {
                    continue;
                }
                long ls = f.seed + lane * 7919L + cycle * 104729L;
                double ang = AnomalyNoise.rand(ls, 1, 231) * Math.PI * 2.0;
                double dist = Math.sqrt(AnomalyNoise.rand(ls, 2, 232)) * zoneR * 0.7;
                double top = 0.35 + 0.45 * AnomalyNoise.rand(ls, 3, 233);
                double hw = 0.10 + 0.07 * AnomalyNoise.rand(ls, 4, 234);
                PUFF.x = 0.0;
                PUFF.z = 0.0;
                PUFF.y = 0.0;
                PUFF.stretch = 1.7;
                PUFF.lean = 0.0;
                PUFF.frame = (0.10 + 0.55 * u) * (FryStream.FRAMES - 1);
                PUFF.alpha = 0.85 * env;
                PUFF.heat = 0.9;
                PUFF.flip = AnomalyNoise.rand(ls, 5, 235) < 0.5;
                n = fill(n, f, PUFF, f.cx + Math.cos(ang) * dist, f.cy + 0.08 + top * env * 0.8, f.cz + Math.sin(ang) * dist, hw * (0.6 + 0.4 * env), 1.0);
            }
        }
        sortFarToNear(n);
        return n;
    }

    /** Кладёт клуб в {@link #QUADS}: переводит размеры в блоки и гасит клубы, которые вплотную к камере (чтобы внутри огня не ослепнуть). */
    private static int fill(int n, Fx f, FryStream.Puff p, double x, double y, double z, double halfWidthBlocks, double scale) {
        if (n >= QUADS.length) {
            return n;
        }
        double dx = x - camX;
        double dy = y - camY;
        double dz = z - camZ;
        double d2 = dx * dx + dy * dy + dz * dz;
        double near = clamp01((Math.sqrt(d2) - 0.4) / 1.2);
        double alpha = p.alpha * near * scale;
        if (alpha < 0.01) {
            return n;
        }
        Quad q = QUADS[n];
        double quadHalf = halfWidthBlocks / BODY_FRACTION;
        q.x = x;
        q.y = y;
        q.z = z;
        q.halfWidth = quadHalf;
        q.halfHeight = quadHalf * p.stretch; // кадр 128x192: высота в 1.5 раза больше ширины, stretch 1.5 это «как нарисовано»
        q.lean = p.lean;
        q.frame = p.frame;
        q.alpha = alpha;
        q.heat = p.heat;
        q.flip = p.flip;
        q.dist2 = d2;
        return n + 1;
    }

    private static void sortFarToNear(int n) {
        for (int i = 1; i < n; i++) {
            Quad key = QUADS[i];
            int j = i - 1;
            while (j >= 0 && QUADS[j].dist2 < key.dist2) {
                QUADS[j + 1] = QUADS[j];
                j--;
            }
            QUADS[j + 1] = key;
        }
    }

    // ---------- рисование

    /** Рисует собранные клубы одним проходом (порядок от дальних к ближним, смешивание с предумноженной прозрачностью). */
    private static void drawQuads(int n, double flick) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (int i = 0; i < n; i++) {
            Quad q = QUADS[i];
            double tx = camX - q.x;
            double tz = camZ - q.z;
            double len = Math.sqrt(tx * tx + tz * tz);
            double rx = len < 1.0e-6 ? 1.0 : -tz / len;
            double rz = len < 1.0e-6 ? 0.0 : tx / len;
            double frame = Math.max(0.0, Math.min(FryStream.FRAMES - 1.0, q.frame));
            int fa = (int) Math.floor(frame);
            double mix = frame - fa;
            double a = Math.min(1.0, q.alpha * flick);
            float tintG = (float) (0.62 + 0.38 * Math.pow(q.heat, 1.5));
            float tintB = (float) (0.25 + 0.75 * q.heat * q.heat);
            quad(buf, q, rx, rz, fa, a * (1.0 - mix), tintG, tintB);
            if (mix > 0.02 && fa + 1 < FryStream.FRAMES) {
                quad(buf, q, rx, rz, fa + 1, a * mix, tintG, tintB);
            }
        }
        tess.draw();
    }

    private static void quad(BufferBuilder buf, Quad q, double rx, double rz, int frame, double weight, float tintG, float tintB) {
        if (weight < 0.004) {
            return;
        }
        float w = (float) weight;
        double ua = (double) (frame % COLS) / COLS + INSET_U;
        double ub = (double) (frame % COLS + 1) / COLS - INSET_U;
        double va = (double) (frame / COLS) / ROWS + INSET_V;
        double vb = (double) (frame / COLS + 1) / ROWS - INSET_V;
        double uLeft = q.flip ? ub : ua;
        double uRight = q.flip ? ua : ub;
        double hw = q.halfWidth;
        double hh = q.halfHeight;
        double top = q.lean * hw;
        // низ клуба в кадре внизу картинки (v растёт вниз), верх вверху
        buf.pos(q.x - rx * hw, q.y - hh, q.z - rz * hw).tex(uLeft, vb).color(w, w * tintG, w * tintB, w).endVertex();
        buf.pos(q.x + rx * hw, q.y - hh, q.z + rz * hw).tex(uRight, vb).color(w, w * tintG, w * tintB, w).endVertex();
        buf.pos(q.x + rx * (hw + top), q.y + hh, q.z + rz * (hw + top)).tex(uRight, va).color(w, w * tintG, w * tintB, w).endVertex();
        buf.pos(q.x + rx * (-hw + top), q.y + hh, q.z + rz * (-hw + top)).tex(uLeft, va).color(w, w * tintG, w * tintB, w).endVertex();
    }

    private static boolean dotsOpen;
    private static int dotCount;

    /** Начинает пачку мягких точек: дальше {@link #dot} только добавляют вершины, а {@link #endDots} рисует всё разом. */
    private static void beginDots() {
        Tessellator.getInstance().getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        dotsOpen = true;
        dotCount = 0;
    }

    private static void endDots() {
        if (!dotsOpen) {
            return;
        }
        dotsOpen = false;
        if (dotCount > 0) {
            Tessellator.getInstance().draw();
        } else {
            Tessellator.getInstance().getBuffer().finishDrawing(); // пустую пачку просто закрываем
        }
    }

    /** Мягкая светящаяся точка лицом к камере (спрайт искры): угольки и искры (между {@link #beginDots} и {@link #endDots}). */
    private static void dot(double x, double y, double z, double half, double alpha, double r, double g, double b) {
        if (alpha <= 0.004) {
            return;
        }
        float a = (float) Math.min(1.0, alpha);
        float cr = (float) (r * a);
        float cg = (float) (g * a);
        float cb = (float) (b * a);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        double rx = AnomalyGlow.rightX * half;
        double rz = AnomalyGlow.rightZ * half;
        double ux = AnomalyGlow.upX * half;
        double uy = AnomalyGlow.upY * half;
        double uz = AnomalyGlow.upZ * half;
        buf.pos(x - rx - ux, y - uy, z - rz - uz).tex(0.0, 1.0).color(cr, cg, cb, a).endVertex();
        buf.pos(x + rx - ux, y - uy, z + rz - uz).tex(1.0, 1.0).color(cr, cg, cb, a).endVertex();
        buf.pos(x + rx + ux, y + uy, z + rz + uz).tex(1.0, 0.0).color(cr, cg, cb, a).endVertex();
        buf.pos(x - rx + ux, y + uy, z - rz + uz).tex(0.0, 0.0).color(cr, cg, cb, a).endVertex();
        dotCount++;
    }

    /** Искры из столба: мягкие точки летят вверх, остывают от жёлтого к красному (траектории считает {@link FryStream#spark}). */
    private static void drawSparks(Fx f) {
        double level = smooth(f.t / FryLook.IGNITION_SECONDS);
        for (int i = 0; i < FryStream.SPARKS; i++) {
            if (!FryStream.spark(SPARK, f.seed, i, f.time, level, f.t, f.flame, f.fade, f.width * 0.5)) {
                continue;
            }
            double heat = SPARK.heat;
            dot(f.cx + SPARK.x, f.cy + SPARK.y, f.cz + SPARK.z, SPARK.radius * 1.7, SPARK.alpha, 1.0, 0.30 + 0.60 * heat, 0.08 + 0.32 * heat);
        }
    }
}
