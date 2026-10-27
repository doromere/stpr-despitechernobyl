package ru.despitechernobyl.mc.client.anomaly;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.SpaceBubbleLook;
import ru.despitechernobyl.core.anomaly.SpaceBubbleRules;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntitySpaceBubble;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Вид аномалии «Пространственный пузырь» по видео-референсам автора: в покое почти невидимый слой стекла с тонкими светлыми дугами, при заряде
 * сфера затягивается сетью белых нитей и сильнее линзит картинку, при переносе вспышка (чуть сиреневая) и затухающие кольца; в точке выхода своя вспышка,
 * а у переносимого игрока белеет экран. Шар рисует шейдер {@link SpaceBubbleShader} по копии кадра (как у пси-стены, отключается вместе с ней
 * настройкой {@code ui.anomalyDistortion}). Заряд на экране приходит от сервера ({@code BUBBLE_CHARGE}, процент) и сглаживается
 * ({@link SpaceBubbleLook#approach}), поэтому редкие сообщения не дают рывков. Числа: {@link SpaceBubbleLook} и {@link SpaceBubbleRules}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class SpaceBubbleRenderer {

    private static final double DRAW_DISTANCE = 90.0;
    private static final int LAT = 36;
    private static final int LON = 72;

    private static final class State {
        double charge;
        double target;
        long lastEvent = Long.MIN_VALUE;
        long lastFrame = Long.MIN_VALUE;
        long departStart = Long.MIN_VALUE;
    }

    private static final class Arrival {
        final BlockPos pos;
        final long start;

        Arrival(BlockPos pos, long start) {
            this.pos = pos;
            this.start = start;
        }
    }

    private static final Map<BlockPos, State> STATES = new HashMap<>();
    private static final List<Arrival> ARRIVALS = new ArrayList<>();
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);
    private static double[][][] unitSphere;

    /** Белая вспышка экрана у игрока: когда его унесло (нарастает) и когда он прибыл (гаснет). */
    private static long screenDepart = Long.MIN_VALUE;
    private static long screenArrive = Long.MIN_VALUE;
    /** Заряд пузыря, в котором стоит игрок (для белой пелены экрана), и когда он обновлялся. */
    private static double localCharge;
    private static long localChargeTime = Long.MIN_VALUE;

    private SpaceBubbleRenderer() {
    }

    /** Сервер сообщил заряд пузыря (0..1) в {@code pos}; вызывается с клиентского потока. */
    static void charge(BlockPos pos, double fraction) {
        State s = STATES.computeIfAbsent(pos.toImmutable(), k -> new State());
        s.target = Math.max(0.0, Math.min(1.0, fraction));
        s.lastEvent = AnomalyClock.nanoTime();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && mc.player.getDistanceSqToCenter(pos) < 16.0) {
            localCharge = s.target;
            localChargeTime = s.lastEvent;
        }
    }

    /** Пузырь унёс вошедшего: вспышка шара; у игрока рядом экран белеет. */
    static void depart(BlockPos pos, int radius) {
        long now = AnomalyClock.nanoTime();
        State s = STATES.computeIfAbsent(pos.toImmutable(), k -> new State());
        s.departStart = now;
        s.target = 0.0;
        Minecraft mc = Minecraft.getMinecraft();
        double reach = SpaceBubbleRules.ballRadius(radius) + 1.0;
        if (mc.player != null && mc.player.getDistanceSqToCenter(pos) < (reach + 1.5) * (reach + 1.5) + SpaceBubbleRules.centerHeight(radius) * SpaceBubbleRules.centerHeight(radius)) {
            screenDepart = now;
            screenArrive = Long.MIN_VALUE;
        }
    }

    /** В точке выхода кого-то вынесло: вспышка; если это рядом с игроком, экран начинает светлеть. */
    static void arrive(BlockPos pos) {
        long now = AnomalyClock.nanoTime();
        ARRIVALS.add(new Arrival(pos.toImmutable(), now));
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && mc.player.getDistanceSqToCenter(pos) < 9.0) {
            screenArrive = now;
        }
    }

    private static double[][][] unitSphere() {
        if (unitSphere == null) {
            double[][][] g = new double[LAT + 1][LON + 1][];
            for (int i = 0; i <= LAT; i++) {
                double t = Math.PI * i / LAT;
                for (int j = 0; j <= LON; j++) {
                    double p = Math.PI * 2.0 * j / LON;
                    g[i][j] = new double[] {Math.sin(t) * Math.cos(p), Math.cos(t), Math.sin(t) * Math.sin(p)};
                }
            }
            unitSphere = g;
        }
        return unitSphere;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            return;
        }
        long now = AnomalyClock.nanoTime();
        for (Iterator<Arrival> it = ARRIVALS.iterator(); it.hasNext(); ) {
            if ((now - it.next().start) / 1.0e9 > SpaceBubbleLook.ARRIVE_SECONDS) {
                it.remove();
            }
        }
        Entity view = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        double eyeY = py + view.getEyeHeight();
        List<TileEntitySpaceBubble> bubbles = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a instanceof TileEntitySpaceBubble && a.getPos().distanceSq(px, py, pz) < DRAW_DISTANCE * DRAW_DISTANCE) {
                bubbles.add((TileEntitySpaceBubble) a);
            }
        }
        STATES.keySet().removeIf(p -> !(mc.world.getTileEntity(p) instanceof TileEntitySpaceBubble));
        boolean anything = !bubbles.isEmpty() || !ARRIVALS.isEmpty();
        if (!anything) {
            return;
        }
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        if (w <= 0 || h <= 0) {
            return;
        }
        AnomalyGlow.setCamera(view, pt);
        double time = (now / 1.0e9) % 10000.0;
        boolean shaderOk = ModConfig.ui.anomalyDistortion && !bubbles.isEmpty() && SpaceBubbleShader.ready();
        float pr0 = 1.0F;
        float pr5 = 1.0F;
        if (shaderOk) {
            PROJECTION.clear();
            GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
            pr0 = PROJECTION.get(0);
            pr5 = PROJECTION.get(5);
            AnomalyDistortionRenderer.captureFrame(w, h);
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        if (shaderOk) {
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(AnomalyDistortionRenderer.sceneTexture());
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE2);
            GlStateManager.bindTexture(AnomalyDistortionRenderer.depthTexture());
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
            GlStateManager.enableCull();
            GL20.glUseProgram(SpaceBubbleShader.program());
            GL20.glUniform1i(SpaceBubbleShader.uScene, 0);
            GL20.glUniform1i(SpaceBubbleShader.uDepth, 2);
            GL20.glUniform2f(SpaceBubbleShader.uScreen, w, h);
            GL20.glUniform2f(SpaceBubbleShader.uProj, pr0, pr5);
            GL20.glUniform3f(SpaceBubbleShader.uEye, (float) px, (float) eyeY, (float) pz);
            GL20.glUniform3f(SpaceBubbleShader.uRight, (float) AnomalyGlow.rightX, 0.0F, (float) AnomalyGlow.rightZ);
            GL20.glUniform3f(SpaceBubbleShader.uUp, (float) AnomalyGlow.upX, (float) AnomalyGlow.upY, (float) AnomalyGlow.upZ);
            GL20.glUniform1f(SpaceBubbleShader.uTime, (float) time);
            for (TileEntitySpaceBubble b : bubbles) {
                drawBubble(b, now, px, eyeY, pz);
            }
            GL20.glUseProgram(0);
        }
        // вспышки: свечение добавлением
        GlStateManager.disableCull();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        for (TileEntitySpaceBubble b : bubbles) {
            State st = STATES.get(b.getPos());
            if (st == null || st.departStart == Long.MIN_VALUE) {
                continue;
            }
            double f = SpaceBubbleLook.flash((now - st.departStart) / 1.0e9);
            if (f > 0.004) {
                double r = SpaceBubbleRules.ballRadius(b.getRadius());
                double cy = b.getPos().getY() + SpaceBubbleRules.centerHeight(b.getRadius());
                AnomalyGlow.glow(b.getPos().getX() + 0.5, cy, b.getPos().getZ() + 0.5, r * 2.6, 0.55 * f, 0.80F, 0.82F, 1.0F);
                AnomalyGlow.ground(b.getPos().getX() + 0.5, b.getPos().getY() + 0.05, b.getPos().getZ() + 0.5, r * 2.0, 0.35 * f, 0.85F, 0.85F, 1.0F);
            }
        }
        for (Arrival ar : ARRIVALS) {
            double f = SpaceBubbleLook.arrive((now - ar.start) / 1.0e9);
            if (f > 0.004) {
                AnomalyGlow.glow(ar.pos.getX() + 0.5, ar.pos.getY() + 1.0, ar.pos.getZ() + 0.5, 2.4, 0.6 * f, 0.80F, 0.82F, 1.0F);
                AnomalyGlow.ground(ar.pos.getX() + 0.5, ar.pos.getY() + 0.05, ar.pos.getZ() + 0.5, 2.0, 0.4 * f, 0.85F, 0.85F, 1.0F);
            }
        }
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static void drawBubble(TileEntitySpaceBubble b, long now, double eyeX, double eyeY, double eyeZ) {
        BlockPos pos = b.getPos();
        State st = STATES.computeIfAbsent(pos.toImmutable(), k -> new State());
        double dt = st.lastFrame == Long.MIN_VALUE ? 0.0 : Math.min(0.25, (now - st.lastFrame) / 1.0e9);
        st.lastFrame = now;
        // если сообщения заряда перестали приходить, внутри уже никого нет
        double sinceEvent = st.lastEvent == Long.MIN_VALUE ? 99.0 : (now - st.lastEvent) / 1.0e9;
        double target = sinceEvent > SpaceBubbleLook.CHARGE_TIMEOUT ? 0.0 : st.target;
        st.charge = SpaceBubbleLook.approach(st.charge, target, dt);
        double since = st.departStart == Long.MIN_VALUE ? -1.0 : (now - st.departStart) / 1.0e9;
        double flash = SpaceBubbleLook.flash(since);
        // кольца после вспышки: 1 сразу после, плавно до 0 за 2.5 с
        double ripple = since < 0.0 ? 0.0 : Math.max(0.0, 1.0 - Math.max(0.0, since - 0.05) / 2.5);
        long seed = pos.getX() * 73856093L ^ pos.getZ() * 19349663L ^ pos.getY() * 83492791L;
        double time = (now / 1.0e9) % 10000.0;
        int radius = b.getRadius();
        double r = SpaceBubbleRules.ballRadius(radius) * SpaceBubbleLook.breath(time, seed) * SpaceBubbleLook.chargeScale(st.charge);
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + SpaceBubbleRules.centerHeight(radius);
        double cz = pos.getZ() + 0.5;
        double ex = eyeX - cx;
        double ey = eyeY - cy;
        double ez = eyeZ - cz;
        boolean cameraInside = ex * ex + ey * ey + ez * ez < r * r;
        GlStateManager.cullFace(cameraInside ? GlStateManager.CullFace.FRONT : GlStateManager.CullFace.BACK);
        GL20.glUniform3f(SpaceBubbleShader.uCenter, (float) cx, (float) cy, (float) cz);
        GL20.glUniform1f(SpaceBubbleShader.uRadius, (float) r);
        GL20.glUniform1f(SpaceBubbleShader.uSeed, (float) ((seed & 1023L) / 97.0));
        GL20.glUniform1f(SpaceBubbleShader.uCharge, (float) st.charge);
        GL20.glUniform1f(SpaceBubbleShader.uFlash, (float) flash);
        GL20.glUniform1f(SpaceBubbleShader.uRipple, (float) ripple);
        GL20.glUniform1f(SpaceBubbleShader.uAlive, b.getTarget() == null ? 0.35F : 1.0F);
        double[][][] g = unitSphere();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        for (int i = 0; i < LAT; i++) {
            for (int j = 0; j < LON; j++) {
                double[][] q = {g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j + 1]};
                for (double[] n : q) {
                    buf.pos(cx + n[0] * r, cy + n[1] * r, cz + n[2] * r).endVertex();
                }
            }
        }
        tess.draw();
        GlStateManager.cullFace(GlStateManager.CullFace.BACK);
    }

    /** Белая пелена экрана: нарастает, пока заряжаешься внутри шара, белая вспышка при переносе, светлеет после прибытия. */
    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        long now = AnomalyClock.nanoTime();
        double flash = 0.0;
        if (screenDepart != Long.MIN_VALUE) {
            double sinceDepart = (now - screenDepart) / 1.0e9;
            double sinceArrive = screenArrive == Long.MIN_VALUE ? (sinceDepart > 1.5 ? 0.0 : -1.0) : (now - screenArrive) / 1.0e9;
            flash = SpaceBubbleLook.screenFlash(sinceDepart, sinceArrive);
            if (sinceArrive > 0.7) {
                screenDepart = Long.MIN_VALUE;
            }
        }
        double charge = 0.0;
        if (localChargeTime != Long.MIN_VALUE && (now - localChargeTime) / 1.0e9 < 0.3) {
            charge = SpaceBubbleLook.screenCharge(localCharge) * (1.0 - (now - localChargeTime) / 1.0e9 / 0.3);
        }
        double alpha = Math.min(1.0, Math.max(flash, charge));
        if (alpha < 0.004) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int w = event.getResolution().getScaledWidth();
        int h = event.getResolution().getScaledHeight();
        GlStateManager.disableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        float a = (float) alpha;
        buf.pos(0, h, 0).color(0.9F, 0.9F, 1.0F, a).endVertex();
        buf.pos(w, h, 0).color(0.9F, 0.9F, 1.0F, a).endVertex();
        buf.pos(w, 0, 0).color(0.9F, 0.9F, 1.0F, a).endVertex();
        buf.pos(0, 0, 0).color(0.9F, 0.9F, 1.0F, a).endVertex();
        tess.draw();
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
