package ru.despitechernobyl.mc.client.anomaly;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Iterator;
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
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.KisselCloud;
import ru.despitechernobyl.core.anomaly.KisselLook;
import ru.despitechernobyl.core.anomaly.KisselVapour;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityKissel;

/**
 * Вид аномалии «Кисель» по видео-референсу автора (S.T.A.L.K.E.R. 2): матовая серно-жёлтая плёнка на земле с рваными пятнами разной толщины,
 * тёмными проплешинами и лёгкой дымкой по краю; никакого неона и блеска. Саму плёнку (пятна, край, зерно, мелкие пузыри) считает шейдер
 * {@link KisselShader}, числа пузырей и дымки {@link KisselLook} и {@link KisselVapour} (без Minecraft, с тестами). Дымка это мягкие клубы-спрайты
 * из {@code textures/fx/kissel_mist.png} (рисует {@code tools/gen_kissel_textures.py}), которые поднимаются над краем лужи и тают.
 * Когда в луже кто-то стоит (сообщение {@code KISSEL_STIR} от сервера, раз в полсекунды), плёнка течёт быстрее, пузырей и дымки больше;
 * после ухода за пару секунд всё успокаивается. Два вида: жёлтый и бирюзовый (цвета в {@link KisselLook#palette}).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class KisselRenderer {

    private static final double DRAW_DISTANCE = 80.0;
    private static final int MAX_WISP_QUADS = 192;
    private static final ResourceLocation TEX_MIST = new ResourceLocation(Reference.MOD_ID, "textures/fx/kissel_mist.png");
    private static final int MAX_CLOUD_QUADS = 160;
    private static final ResourceLocation TEX_CLOUD = new ResourceLocation(Reference.MOD_ID, "textures/fx/kissel_cloud.png");
    private static final double CLOUD_INSET = 0.5 / 512.0;
    private static final int MIST_COLS = 2;
    private static final int MIST_ROWS = 2;
    private static final double MIST_INSET = 0.5 / 256.0;

    private static final class Puddle {
        long lastTouch = Long.MIN_VALUE;
        long firstTouch = Long.MIN_VALUE;
        /** Часы течения и пузырей: идут как время, но быстрее при кипении (накапливаются по кадрам, чтобы скорость менялась без скачков). */
        double phase;
        long lastFrame = Long.MIN_VALUE;
        double stir;
    }

    /** Одна прядь дымки в этом кадре. */
    private static final class Quad {
        double x;
        double y;
        double z;
        double half;
        double alpha;
        int frame;
        boolean flip;
        float r;
        float g;
        float b;
        double dist2;
    }

    private static final Map<BlockPos, Puddle> PUDDLES = new HashMap<>();
    private static final FloatBuffer BUBBLES_A = BufferUtils.createFloatBuffer(KisselLook.BUBBLES * 4);
    private static final FloatBuffer BUBBLES_B = BufferUtils.createFloatBuffer(KisselLook.BUBBLES * 4);
    private static final KisselLook.Bubble BUBBLE = new KisselLook.Bubble();
    private static final KisselVapour.Wisp WISP = new KisselVapour.Wisp();
    private static final Quad[] QUADS = new Quad[MAX_WISP_QUADS];
    private static int quadCount;
    private static final Quad[] CLOUD_QUADS = new Quad[MAX_CLOUD_QUADS];
    private static int cloudCount;
    private static final KisselCloud.Cloud CLOUD = new KisselCloud.Cloud();
    private static final KisselCloud.Puff CLOUD_PUFF = new KisselCloud.Puff();

    static {
        for (int i = 0; i < QUADS.length; i++) {
            QUADS[i] = new Quad();
        }
        for (int i = 0; i < CLOUD_QUADS.length; i++) {
            CLOUD_QUADS[i] = new Quad();
        }
    }

    private KisselRenderer() {
    }

    /** Кто-то стоит в луже в {@code pos}: она кипит быстрее (вызывается с клиентского потока). */
    static void stir(BlockPos pos) {
        Puddle p = PUDDLES.computeIfAbsent(pos.toImmutable(), k -> new Puddle());
        long now = AnomalyClock.nanoTime();
        double since = p.lastTouch == Long.MIN_VALUE ? 99.0 : (now - p.lastTouch) / 1.0e9;
        if (since > KisselLook.STIR_FALL_SECONDS + 0.5) {
            p.firstTouch = now; // вошли заново: кипение нарастает с нуля
        }
        p.lastTouch = now;
    }

    /** Кипение лужи 0..1 сейчас (для проверок). */
    public static double stirLevel(BlockPos pos) {
        Puddle p = PUDDLES.get(pos);
        return p == null ? 0.0 : p.stir;
    }

    private static long seedOf(BlockPos pos) {
        return pos.getX() * 73856093L ^ pos.getZ() * 19349663L ^ pos.getY() * 83492791L;
    }

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        if (mc.world == null || view == null) {
            return;
        }
        boolean any = false;
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() == TileEntityAnomaly.Kind.KISSEL) {
                any = true;
                break;
            }
        }
        if (!any) {
            PUDDLES.clear();
            return;
        }
        if (!KisselShader.ready()) {
            return;
        }
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        long now = AnomalyClock.nanoTime();
        double time = (now / 1.0e9) % 10000.0;

        quadCount = 0;
        cloudCount = 0;
        boolean started = false;
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() != TileEntityAnomaly.Kind.KISSEL || !(a instanceof TileEntityKissel)) {
                continue;
            }
            BlockPos pos = a.getPos();
            double dx = pos.getX() + 0.5 - px;
            double dz = pos.getZ() + 0.5 - pz;
            double dist = Math.sqrt(dx * dx + dz * dz + (pos.getY() - py) * (pos.getY() - py));
            if (dist - a.getRadius() * 1.4 > DRAW_DISTANCE) {
                continue;
            }
            Puddle p = PUDDLES.computeIfAbsent(pos.toImmutable(), k -> new Puddle());
            double stir = 0.0;
            if (p.lastTouch != Long.MIN_VALUE) {
                stir = KisselLook.stir((now - p.lastTouch) / 1.0e9) * KisselLook.stirRise((now - p.firstTouch) / 1.0e9);
            }
            p.stir = stir;
            double dt = p.lastFrame == Long.MIN_VALUE ? 0.0 : Math.min(0.25, (now - p.lastFrame) / 1.0e9);
            p.lastFrame = now;
            p.phase += dt * KisselLook.bubbleSpeed(stir);

            boolean cyan = ((TileEntityKissel) a).isCyan();
            long seed = seedOf(pos);
            double[][] palette = KisselLook.palette(cyan);
            double radius = a.getRadius();
            double fade = Math.max(0.0, Math.min(1.0, (DRAW_DISTANCE - dist) / 16.0));
            BUBBLES_A.clear();
            BUBBLES_B.clear();
            for (int i = 0; i < KisselLook.BUBBLES; i++) {
                if (KisselLook.bubble(BUBBLE, seed, i, p.phase)) {
                    BUBBLES_A.put((float) BUBBLE.x).put((float) BUBBLE.z).put((float) (BUBBLE.size / radius)).put((float) (BUBBLE.ring / radius));
                    BUBBLES_B.put((float) BUBBLE.ringAlpha).put((float) BUBBLE.flash).put(0f).put(0f);
                } else {
                    BUBBLES_A.put(0f).put(0f).put(0f).put(0f);
                    BUBBLES_B.put(0f).put(0f).put(0f).put(0f);
                }
            }
            BUBBLES_A.flip();
            BUBBLES_B.flip();

            if (!started) {
                started = true;
                GlStateManager.pushMatrix();
                GlStateManager.translate(-px, -py, -pz);
                GlStateManager.disableLighting();
                GlStateManager.disableCull();
                GlStateManager.enableBlend();
                premultiplied();
                GlStateManager.depthMask(false);
                GlStateManager.enablePolygonOffset();
                GlStateManager.doPolygonOffset(-2.0F, -2.0F);
                GlStateManager.disableTexture2D();
                GL20.glUseProgram(KisselShader.program());
            }
            GL20.glUniform1f(KisselShader.uTime, (float) time);
            GL20.glUniform1f(KisselShader.uFlow, (float) (p.phase % 2000.0));
            GL20.glUniform1f(KisselShader.uRadius, (float) radius);
            GL20.glUniform1f(KisselShader.uSeed, (float) ((seed & 1023L) / 17.0));
            GL20.glUniform1f(KisselShader.uGlow, (float) KisselLook.glow(time, seed, stir));
            GL20.glUniform1f(KisselShader.uAlpha, (float) fade);
            GL20.glUniform3f(KisselShader.uBright, (float) palette[0][0], (float) palette[0][1], (float) palette[0][2]);
            GL20.glUniform3f(KisselShader.uMid, (float) palette[1][0], (float) palette[1][1], (float) palette[1][2]);
            GL20.glUniform3f(KisselShader.uDark, (float) palette[2][0], (float) palette[2][1], (float) palette[2][2]);
            GL20.glUniform4(KisselShader.uBubA, BUBBLES_A);
            GL20.glUniform4(KisselShader.uBubB, BUBBLES_B);

            double half = radius * 1.4;
            double y = pos.getY() + 0.02;
            double cx = pos.getX() + 0.5;
            double cz = pos.getZ() + 0.5;
            Tessellator tess = Tessellator.getInstance();
            BufferBuilder buf = tess.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            buf.pos(cx - half, y, cz - half).tex(-half, -half).endVertex();
            buf.pos(cx - half, y, cz + half).tex(-half, half).endVertex();
            buf.pos(cx + half, y, cz + half).tex(half, half).endVertex();
            buf.pos(cx + half, y, cz - half).tex(half, -half).endVertex();
            tess.draw();

            collectWisps(a, p, seed, cyan, fade * (0.75 + 0.5 * stir), px, pz);
            collectClouds(mc, a, seed, cyan, fade, now / 1.0e9, px, pz);
        }
        if (started) {
            GL20.glUseProgram(0);
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
            drawWisps(px, pz);
            drawClouds(view);
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }
        // забываем лужи, которых больше нет
        Iterator<BlockPos> it = PUDDLES.keySet().iterator();
        while (it.hasNext()) {
            BlockPos pos = it.next();
            if (!(mc.world.getTileEntity(pos) instanceof TileEntityKissel)) {
                it.remove();
            }
        }
    }

    private static void premultiplied() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    /** Собирает пряди дымки этой лужи (в мировых координатах), чтобы потом нарисовать все вместе от дальних к ближним. */
    private static void collectWisps(TileEntityAnomaly a, Puddle p, long seed, boolean cyan, double level, double camX, double camZ) {
        if (level < 0.01) {
            return;
        }
        BlockPos pos = a.getPos();
        double radius = a.getRadius();
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        int n = KisselVapour.count(a.getRadius());
        float tr = cyan ? 0.35F : 1.0F;
        float tg = cyan ? 1.0F : 0.92F;
        float tb = cyan ? 0.95F : 0.12F;
        for (int i = 0; i < n && quadCount < MAX_WISP_QUADS; i++) {
            if (!KisselVapour.wisp(WISP, seed, i, p.phase, Math.min(1.0, level))) {
                continue;
            }
            Quad q = QUADS[quadCount++];
            q.x = cx + WISP.x * radius;
            q.z = cz + WISP.z * radius;
            q.y = pos.getY() + 0.02 + WISP.y;
            q.half = WISP.halfWidth;
            q.alpha = WISP.alpha;
            q.frame = WISP.frame;
            q.flip = WISP.flip;
            q.r = tr;
            q.g = tg;
            q.b = tb;
            double ddx = q.x - camX;
            double ddz = q.z - camZ;
            q.dist2 = ddx * ddx + ddz * ddz;
        }
    }

    /**
     * Облако кислоты над лужей (если сейчас есть, {@link KisselCloud}): клубы-спрайты. Яркость по свету мира (без свечения), цвет по виду лужи.
     */
    private static void collectClouds(Minecraft mc, TileEntityAnomaly a, long seed, boolean cyan, double fade, double time, double camX, double camZ) {
        if (fade < 0.01 || !KisselCloud.cloud(CLOUD, seed, time)) {
            return;
        }
        BlockPos pos = a.getPos();
        int radius = a.getRadius();
        int packed = mc.world.getCombinedLight(pos.up(), 0);
        int light = Math.max((packed >> 4) & 15, ((packed >> 20) & 15) - mc.world.calculateSkylightSubtracted(1.0F));
        double bright = KisselCloud.brightness(light);
        float tr = (float) ((cyan ? 0.25 : 0.85) * bright);
        float tg = (float) ((cyan ? 0.85 : 0.78) * bright);
        float tb = (float) ((cyan ? 0.85 : 0.18) * bright);
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        for (int i = 0; i < KisselCloud.PUFFS && cloudCount < MAX_CLOUD_QUADS; i++) {
            if (!KisselCloud.puff(CLOUD_PUFF, CLOUD, i, radius)) {
                continue;
            }
            Quad q = CLOUD_QUADS[cloudCount++];
            q.x = cx + CLOUD_PUFF.x;
            q.z = cz + CLOUD_PUFF.z;
            q.y = pos.getY() + 0.02 + CLOUD_PUFF.y;
            q.half = CLOUD_PUFF.half;
            q.alpha = CLOUD_PUFF.alpha * fade;
            q.frame = CLOUD_PUFF.frame;
            q.flip = CLOUD_PUFF.flip;
            float sh = (float) CLOUD_PUFF.shade;
            q.r = tr * sh;
            q.g = tg * sh;
            q.b = tb * sh;
            double ddx = q.x - camX;
            double ddz = q.z - camZ;
            q.dist2 = ddx * ddx + ddz * ddz;
        }
    }

    /** Рисует клубы облаков от дальних к ближним, лицом к камере. */
    private static void drawClouds(Entity view) {
        if (cloudCount == 0) {
            return;
        }
        for (int i = 1; i < cloudCount; i++) {
            Quad key = CLOUD_QUADS[i];
            int j = i - 1;
            while (j >= 0 && CLOUD_QUADS[j].dist2 < key.dist2) {
                CLOUD_QUADS[j + 1] = CLOUD_QUADS[j];
                j--;
            }
            CLOUD_QUADS[j + 1] = key;
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(TEX_CLOUD);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        double yaw = Math.toRadians(view.rotationYaw);
        double pitch = Math.toRadians(view.rotationPitch);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        // «вверх» экрана = right × forward
        double ux = 0.0 * fz - rz * fy;
        double uy = rz * fx - rx * fz;
        double uz = rx * fy - 0.0 * fx;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (int n = 0; n < cloudCount; n++) {
            Quad q = CLOUD_QUADS[n];
            double ua = (double) (q.frame % 2) / 2 + CLOUD_INSET;
            double ub = (double) (q.frame % 2 + 1) / 2 - CLOUD_INSET;
            double va = (double) (q.frame / 2) / 2 + CLOUD_INSET;
            double vb = (double) (q.frame / 2 + 1) / 2 - CLOUD_INSET;
            double uL = q.flip ? ub : ua;
            double uR = q.flip ? ua : ub;
            float w = (float) Math.min(1.0, q.alpha);
            float cr = w * q.r;
            float cg = w * q.g;
            float cb = w * q.b;
            double h = q.half;
            buf.pos(q.x - rx * h - ux * h, q.y - uy * h, q.z - rz * h - uz * h).tex(uL, vb).color(cr, cg, cb, w).endVertex();
            buf.pos(q.x + rx * h - ux * h, q.y - uy * h, q.z + rz * h - uz * h).tex(uR, vb).color(cr, cg, cb, w).endVertex();
            buf.pos(q.x + rx * h + ux * h, q.y + uy * h, q.z + rz * h + uz * h).tex(uR, va).color(cr, cg, cb, w).endVertex();
            buf.pos(q.x - rx * h + ux * h, q.y + uy * h, q.z - rz * h + uz * h).tex(uL, va).color(cr, cg, cb, w).endVertex();
        }
        tess.draw();
    }

    private static void drawWisps(double camX, double camZ) {
        if (quadCount == 0) {
            return;
        }
        // от дальних к ближним (вставками: пряди в основном уже расположены в порядке лужи)
        for (int i = 1; i < quadCount; i++) {
            Quad key = QUADS[i];
            int j = i - 1;
            while (j >= 0 && QUADS[j].dist2 < key.dist2) {
                QUADS[j + 1] = QUADS[j];
                j--;
            }
            QUADS[j + 1] = key;
        }
        GlStateManager.enableTexture2D();
        Minecraft.getMinecraft().getTextureManager().bindTexture(TEX_MIST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (int i = 0; i < quadCount; i++) {
            Quad q = QUADS[i];
            double tx = camX - q.x;
            double tz = camZ - q.z;
            double len = Math.sqrt(tx * tx + tz * tz);
            double rx = len < 1.0e-6 ? 1.0 : -tz / len;
            double rz = len < 1.0e-6 ? 0.0 : tx / len;
            double ua = (double) (q.frame % MIST_COLS) / MIST_COLS + MIST_INSET;
            double ub = (double) (q.frame % MIST_COLS + 1) / MIST_COLS - MIST_INSET;
            double va = (double) (q.frame / MIST_COLS) / MIST_ROWS + MIST_INSET;
            double vb = (double) (q.frame / MIST_COLS + 1) / MIST_ROWS - MIST_INSET;
            double uLeft = q.flip ? ub : ua;
            double uRight = q.flip ? ua : ub;
            // дымка светится (плёнка под ней сама излучает свет): добавляет цвет и почти не затемняет то, что за ней
            float w = (float) Math.min(1.0, q.alpha);
            float cr = w * q.r;
            float cg = w * q.g;
            float cb = w * q.b;
            float wa = w * 0.40F;
            double hw = q.half;
            double hh = q.half * 0.85;
            buf.pos(q.x - rx * hw, q.y - hh, q.z - rz * hw).tex(uLeft, vb).color(cr, cg, cb, wa).endVertex();
            buf.pos(q.x + rx * hw, q.y - hh, q.z + rz * hw).tex(uRight, vb).color(cr, cg, cb, wa).endVertex();
            buf.pos(q.x + rx * hw, q.y + hh, q.z + rz * hw).tex(uRight, va).color(cr, cg, cb, wa).endVertex();
            buf.pos(q.x - rx * hw, q.y + hh, q.z - rz * hw).tex(uLeft, va).color(cr, cg, cb, wa).endVertex();
        }
        tess.draw();
    }
}
