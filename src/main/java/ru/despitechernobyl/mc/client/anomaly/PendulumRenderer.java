package ru.despitechernobyl.mc.client.anomaly;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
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
import ru.despitechernobyl.core.anomaly.PendulumLook;
import ru.despitechernobyl.core.anomaly.PendulumRules;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityPendulum;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Вид аномалии «Маятник»: по полосе туда-обратно ходит волна сжатого воздуха (вытянутый поперёк полосы эллипсоид, который шейдер {@link PendulumShader}
 * рисует как сильную линзу с холодными дугами, бегущими кольцами и яркой передней кромкой). Положение волны считается по времени мира и тем же законом,
 * что и на сервере ({@link PendulumRules#wavePosition}), поэтому видимая волна и удары совпадают; между тиками время интерполируется
 * ({@code partialTicks}), поэтому движение гладкое на любой частоте кадров. Под волной по земле скользит бледное пятно. Использует ту же копию кадра, что и
 * остальные искажения, и отключается вместе с ними ({@code ui.anomalyDistortion}).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class PendulumRenderer {

    private static final double DRAW_DISTANCE = 100.0;
    private static final int LAT = 28;
    private static final int LON = 56;

    private static final Map<BlockPos, Long> HITS = new HashMap<>();
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);
    private static double[][][] unitSphere;

    private PendulumRenderer() {
    }

    /** Волна ударила по кому-то: на мгновение ярче (вызывается с клиентского потока). */
    static void hit(BlockPos pos) {
        HITS.put(pos.toImmutable(), AnomalyClock.nanoTime());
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
        Entity view = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        List<TileEntityPendulum> list = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a instanceof TileEntityPendulum && a.getPos().distanceSq(px, py, pz) < DRAW_DISTANCE * DRAW_DISTANCE) {
                list.add((TileEntityPendulum) a);
            }
        }
        HITS.keySet().removeIf(p -> !(mc.world.getTileEntity(p) instanceof TileEntityPendulum));
        if (list.isEmpty() || !ModConfig.ui.anomalyDistortion || !PendulumShader.ready()) {
            return;
        }
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        if (w <= 0 || h <= 0) {
            return;
        }
        PROJECTION.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        float pr0 = PROJECTION.get(0);
        float pr5 = PROJECTION.get(5);
        AnomalyGlow.setCamera(view, pt);
        AnomalyDistortionRenderer.captureFrame(w, h);
        double eyeY = py + view.getEyeHeight();
        long now = AnomalyClock.nanoTime();
        double worldTime = TileEntityPendulum.waveTime(mc.world.getTotalWorldTime(), pt);
        double period = GameplayConfig.anomaly.pendulumPeriodSeconds;

        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(AnomalyDistortionRenderer.sceneTexture());
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE2);
        GlStateManager.bindTexture(AnomalyDistortionRenderer.depthTexture());
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.enableCull();
        GL20.glUseProgram(PendulumShader.program());
        GL20.glUniform1i(PendulumShader.uScene, 0);
        GL20.glUniform1i(PendulumShader.uDepth, 2);
        GL20.glUniform2f(PendulumShader.uScreen, w, h);
        GL20.glUniform2f(PendulumShader.uProj, pr0, pr5);
        GL20.glUniform3f(PendulumShader.uEye, (float) px, (float) eyeY, (float) pz);
        GL20.glUniform3f(PendulumShader.uRight, (float) AnomalyGlow.rightX, 0.0F, (float) AnomalyGlow.rightZ);
        GL20.glUniform3f(PendulumShader.uUp, (float) AnomalyGlow.upX, (float) AnomalyGlow.upY, (float) AnomalyGlow.upZ);
        GL20.glUniform1f(PendulumShader.uTime, (float) (worldTime % 10000.0));
        List<double[]> glows = new ArrayList<>();
        for (TileEntityPendulum t : list) {
            double[] g = drawWave(t, now, worldTime, period, px, eyeY, pz);
            glows.add(g);
        }
        GL20.glUseProgram(0);
        // пятно под волной (свечение добавлением)
        GlStateManager.disableCull();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        for (double[] g : glows) {
            AnomalyGlow.ground(g[0], g[1], g[2], g[3], g[4], 0.65F, 0.82F, 1.0F);
        }
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** Рисует волну одной полосы; возвращает {x, y, z, радиус, прозрачность} пятна на земле под ней. */
    private static double[] drawWave(TileEntityPendulum t, long now, double worldTime, double period, double eyeX, double eyeY, double eyeZ) {
        BlockPos pos = t.getPos();
        int radius = t.getRadius();
        int axis = t.getAxis();
        double length = PendulumRules.length(radius);
        double wavePos = PendulumRules.wavePosition(length, period, worldTime, 0.0);
        double velocity = PendulumRules.waveVelocity(length, period, worldTime, 0.0);
        double maxSpeed = PendulumRules.maxSpeed(length, period);
        double speed = PendulumLook.speedFactor(velocity, maxSpeed);
        double sign = velocity >= 0.0 ? 1.0 : -1.0;
        Long hitAt = HITS.get(pos);
        double flare = hitAt == null ? 0.0 : PendulumLook.hitFlare((now - hitAt) / 1.0e9);
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        double along = wavePos - length * 0.5; // от центра полосы
        double wx = axis == 0 ? cx + along : cx;
        double wz = axis == 1 ? cz + along : cz;
        double halfWidth = t.getWidth() * 0.5 + 0.35;
        double halfHeight = (PendulumRules.ZONE_HEIGHT + PendulumRules.ZONE_DEPTH) * 0.5;
        double wy = pos.getY() - PendulumRules.ZONE_DEPTH + halfHeight;
        double thick = PendulumRules.WAVE_HALF * 0.8; // тоньше шара: высокая узкая «стенка» воздуха, а не шар
        double sx = axis == 0 ? thick : halfWidth;
        double sz = axis == 0 ? halfWidth : thick;
        double ex = eyeX - wx;
        double ey = eyeY - wy;
        double ez = eyeZ - wz;
        boolean cameraInside = (ex * ex) / (sx * sx) + (ey * ey) / (halfHeight * halfHeight) + (ez * ez) / (sz * sz) < 1.0;
        GlStateManager.cullFace(cameraInside ? GlStateManager.CullFace.FRONT : GlStateManager.CullFace.BACK);
        GL20.glUniform3f(PendulumShader.uCenter, (float) wx, (float) wy, (float) wz);
        GL20.glUniform3f(PendulumShader.uScale, (float) sx, (float) halfHeight, (float) sz);
        GL20.glUniform3f(PendulumShader.uTravel, axis == 0 ? (float) sign : 0.0F, 0.0F, axis == 1 ? (float) sign : 0.0F);
        GL20.glUniform1f(PendulumShader.uSpeed, (float) speed);
        long seed = pos.getX() * 73856093L ^ pos.getZ() * 19349663L ^ pos.getY() * 83492791L;
        GL20.glUniform1f(PendulumShader.uSeed, (float) ((seed & 1023L) / 97.0));
        GL20.glUniform1f(PendulumShader.uHit, (float) flare);
        double[][][] g = unitSphere();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        for (int i = 0; i < LAT; i++) {
            for (int j = 0; j < LON; j++) {
                double[][] q = {g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j + 1]};
                for (double[] n : q) {
                    buf.pos(wx + n[0] * sx, wy + n[1] * halfHeight, wz + n[2] * sz).endVertex();
                }
            }
        }
        tess.draw();
        GlStateManager.cullFace(GlStateManager.CullFace.BACK);
        return new double[] {wx, pos.getY() + 0.04, wz, Math.max(sx, sz) * 1.3, PendulumLook.groundGlow(speed) * (1.0 + 2.0 * flare)};
    }
}
