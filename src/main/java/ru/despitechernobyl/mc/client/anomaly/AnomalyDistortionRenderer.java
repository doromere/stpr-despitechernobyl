package ru.despitechernobyl.mc.client.anomaly;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Искажение воздуха у аномалий. После отрисовки мира (до рук и интерфейса) копируем кадр и глубину в текстуры, находим на экране
 * эллипс, в который проецируется аномалия, и рисуем его шейдером {@link AnomalyShader} со смещёнными пикселями. Видно и вблизи, и издалека:
 * размер на экране считается по расстоянию, а на большой дистанции смещение не меньше нескольких пикселей. Всё, что ближе к игроку,
 * чем аномалия, остаётся нетронутым. Отключается в настройках ({@code ui.anomalyDistortion}).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class AnomalyDistortionRenderer {

    private static int sceneTexture = -1;
    private static int depthTexture = -1;
    private static int texW;
    private static int texH;
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);

    private AnomalyDistortionRenderer() {
    }

    /** Одна видимая аномалия: где на экране и какого размера. */
    private static final class Spot {
        TileEntityAnomaly tile;
        double sx;
        double sy;
        double rx;
        double ry;
        double front;
        double strength;
        double swirl;
        double core;
        double dome;
        /** Во сколько раз сильнее обычного дрожит воздух (у жарки растёт при разогреве и горении). */
        double heat = 1.0;
        boolean fry;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!ModConfig.ui.anomalyDistortion || mc.world == null || mc.player == null) {
            return;
        }
        List<TileEntityAnomaly> anomalies = AnomalyRegistry.anomaliesIn(mc.world);
        if (anomalies.isEmpty() || !AnomalyShader.ready()) {
            return;
        }
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        if (w <= 0 || h <= 0) {
            return;
        }
        Entity view = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        double pt = event.getPartialTicks();
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt + view.getEyeHeight();
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;

        MODELVIEW.clear();
        PROJECTION.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        float[] mv = new float[16];
        float[] pr = new float[16];
        MODELVIEW.get(mv);
        PROJECTION.get(pr);

        double maxDist = ModConfig.ui.anomalyDistance;
        List<Spot> spots = new ArrayList<>();
        for (TileEntityAnomaly tile : anomalies) {
            boolean vortex = tile.getKind() == TileEntityAnomaly.Kind.VORTEX;
            boolean fry = tile.getKind() == TileEntityAnomaly.Kind.FRY;
            boolean whirl = tile.getKind() == TileEntityAnomaly.Kind.WHIRL;
            if (tile.getKind() == TileEntityAnomaly.Kind.ELECTRA) {
                continue; // электра воздух не искажает: её вид рисует ElectraArcs (молнии, свечение, засветка кадра)
            }
            if (tile.getKind() == TileEntityAnomaly.Kind.KISSEL) {
                continue; // кисель это лужа на земле, воздух над ним не дрожит: рисует KisselRenderer
            }
            if (tile.getKind() == TileEntityAnomaly.Kind.STEAM) {
                continue; // пар это белые клубы (SteamPlume), воздух не искажает
            }
            if (tile.getKind() == TileEntityAnomaly.Kind.PENDULUM) {
                continue; // волну маятника рисует PendulumRenderer
            }
            if (tile.getKind() == TileEntityAnomaly.Kind.BUBBLE || tile.getKind() == TileEntityAnomaly.Kind.BUBBLE_EXIT) {
                continue; // пузырь сам преломляет картинку (SpaceBubbleRenderer), выход невидим
            }
            if (tile.getKind() == TileEntityAnomaly.Kind.PSI_WALL) {
                continue; // пси-стена это плоскость в мире, воздух за ней искажает PsiWallRenderer
            }
            if (tile.getKind() == TileEntityAnomaly.Kind.PLASMA) {
                continue; // плазма это стеклянный шар с молниями, воздух не искажает: рисует PlasmaGlobe
            }
            if (tile.getKind() == TileEntityAnomaly.Kind.FUZZ) {
                continue; // жгучий пух это свисающий занавес, воздух не искажает: рисует FuzzRenderer
            }
            // у воронки искажение покрывает всю область втягивания, у трамплина зону срабатывания
            // у жарки марево над всей зоной и выше (столб пламени высокий)
            double radius = vortex ? VortexRules.pullRadius(tile.getRadius(), GameplayConfig.anomaly.vortexPullRadiusScale) * 0.85
                    : fry ? tile.getRadius() * 1.2 + 0.4 : whirl ? tile.getRadius() + 0.4 : tile.getRadius();
            // центр искажения: купол над землёй, чуть выше маркера
            double cx = tile.getPos().getX() + 0.5;
            double cy = tile.getPos().getY() + (vortex ? 0.9 : fry ? 1.6 + 0.2 * tile.getRadius() : whirl ? radius * 0.3 : radius * 0.45); // у воронки центр купола чуть выше земли
            double cz = tile.getPos().getZ() + 0.5;
            double dx = cx - camX;
            double dy = cy - camY;
            double dz = cz - camZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > maxDist || dist < radius * 0.6) {
                continue; // слишком далеко или камера уже внутри купола
            }
            double ex = mv[0] * dx + mv[4] * dy + mv[8] * dz + mv[12];
            double ey = mv[1] * dx + mv[5] * dy + mv[9] * dz + mv[13];
            double ez = mv[2] * dx + mv[6] * dy + mv[10] * dz + mv[14];
            double cw = pr[3] * ex + pr[7] * ey + pr[11] * ez + pr[15];
            if (cw < 0.2) {
                continue; // за спиной
            }
            double nx = (pr[0] * ex + pr[4] * ey + pr[8] * ez + pr[12]) / cw;
            double ny = (pr[1] * ex + pr[5] * ey + pr[9] * ez + pr[13]) / cw;
            Spot s = new Spot();
            s.tile = tile;
            s.sx = (nx * 0.5 + 0.5) * w;
            s.sy = (ny * 0.5 + 0.5) * h;
            s.rx = Math.max(10.0, radius * pr[0] / cw * w * 0.5);
            s.ry = Math.max(10.0, radius * 0.9 * pr[5] / cw * h * 0.5);
            if (s.sx + s.rx < 0 || s.sx - s.rx > w || s.sy + s.ry < 0 || s.sy - s.ry > h) {
                continue; // вне экрана
            }
            // глубина самой ближней к игроку точки купола: всё, что ближе, не искажаем
            double ez2 = ez + radius;
            double cz2 = pr[2] * ex + pr[6] * ey + pr[10] * ez2 + pr[14];
            double cw2 = pr[3] * ex + pr[7] * ey + pr[11] * ez2 + pr[15];
            s.front = cw2 > 1.0e-3 ? Math.max(0.0, Math.min(1.0, (cz2 / cw2) * 0.5 + 0.5)) : 0.0;
            s.strength = Math.max(0.0, Math.min(1.0, (maxDist - dist) / 24.0));
            s.swirl = vortex ? 0.12 + 0.8 * AnomalyEffects.chargeLevel(tile.getPos()) : whirl ? WhirlDome.swirl(tile.getPos()) : 0.0; // у воронки в покое едва заметная закрутка воздуха
            // купол дымки: примерно с зону срабатывания, в долях области искажения
            s.core = vortex ? Math.max(0.28, Math.min(0.62, tile.getRadius() * 1.15 / radius)) : 0.0;
            s.dome = vortex ? AnomalyEffects.shock(tile.getPos()) : 0.0;
            s.heat = fry ? FryFlames.heat(tile.getPos()) : 1.0;
            s.fry = fry;
            spots.add(s);
        }
        if (spots.isEmpty()) {
            return;
        }

        captureFrame(w, h);
        double time = (AnomalyClock.nanoTime() / 1.0e9) % 10000.0;
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.matrixMode(5889);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, w, 0.0, h, -1.0, 1.0);
        GlStateManager.matrixMode(5888);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(sceneTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE2);
        GlStateManager.bindTexture(depthTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(AnomalyShader.program());
        GL20.glUniform2f(AnomalyShader.uScreen, w, h);
        GL20.glUniform1i(AnomalyShader.uScene, 0);
        GL20.glUniform1i(AnomalyShader.uDepth, 2);
        GL20.glUniform1f(AnomalyShader.uTime, (float) time);
        Tessellator tess = Tessellator.getInstance();
        for (Spot s : spots) {
            double pulse = AnomalyEffects.pulsePhase(s.tile.getPos());
            double ringGain = AnomalyEffects.ringGain(s.tile.getPos());
            double boost = AnomalyEffects.waveBoost(s.tile.getPos());
            GL20.glUniform2f(AnomalyShader.uCenter, (float) (s.sx / w), (float) (s.sy / h));
            GL20.glUniform2f(AnomalyShader.uRadius, (float) (s.rx / w), (float) (s.ry / h));
            // смещение в долях экрана: пропорционально размеру на экране, но на большой дистанции не меньше пары пикселей
            // у жарки марево тоньше: мелкая дрожь воздуха, растущая при разогреве и горении, а не волны
            double ampPixels = s.fry ? Math.max(s.ry * 0.010, 0.9) * s.heat
                    : Math.max(s.ry * 0.045, 2.4) * (1.0 + 0.8 * boost);
            GL20.glUniform1f(AnomalyShader.uAmp, (float) (ampPixels / h));
            GL20.glUniform1f(AnomalyShader.uStrength, (float) s.strength);
            GL20.glUniform1f(AnomalyShader.uPulse, (float) pulse);
            GL20.glUniform1f(AnomalyShader.uRingGain, (float) ringGain);
            GL20.glUniform1f(AnomalyShader.uFront, (float) s.front);
            GL20.glUniform1f(AnomalyShader.uSwirl, (float) s.swirl);
            GL20.glUniform1f(AnomalyShader.uCore, (float) s.core);
            GL20.glUniform1f(AnomalyShader.uDome, (float) s.dome);
            double x0 = Math.max(0.0, s.sx - s.rx);
            double x1 = Math.min(w, s.sx + s.rx);
            double y0 = Math.max(0.0, s.sy - s.ry);
            double y1 = Math.min(h, s.sy + s.ry);
            BufferBuilder buf = tess.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
            buf.pos(x0, y0, 0.0).endVertex();
            buf.pos(x1, y0, 0.0).endVertex();
            buf.pos(x1, y1, 0.0).endVertex();
            buf.pos(x0, y1, 0.0).endVertex();
            tess.draw();
        }
        GL20.glUseProgram(0);

        GlStateManager.matrixMode(5889);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(5888);
        GlStateManager.popMatrix();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Копирует цвет и глубину текущего кадра в текстуры (размер подстраивается под окно). */
    static void captureFrame(int w, int h) {
        if (sceneTexture < 0) {
            sceneTexture = GlStateManager.generateTexture();
            depthTexture = GlStateManager.generateTexture();
            texW = 0;
        }
        if (texW != w || texH != h) {
            GlStateManager.bindTexture(sceneTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            setupTexture();
            GlStateManager.bindTexture(depthTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, (ByteBuffer) null);
            setupTexture();
            texW = w;
            texH = h;
        }
        GlStateManager.bindTexture(sceneTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
        GlStateManager.bindTexture(depthTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
    }

    /** Текстура с копией кадра (после {@link #captureFrame}). */
    static int sceneTexture() {
        return sceneTexture;
    }

    /** Текстура с копией глубины кадра (после {@link #captureFrame}). */
    static int depthTexture() {
        return depthTexture;
    }

    private static void setupTexture() {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12ClampToEdge());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12ClampToEdge());
    }

    private static int GL12ClampToEdge() {
        return org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
    }
}
