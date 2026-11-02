package ru.despitechernobyl.mc.client.emission;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Выброс на экране (пока без неба, оно придёт со скайбоксами; по референсу автора, S.T.A.L.K.E.R. 2):
 * <ul>
 * <li>тёмно-синее затемнение (сильное в волне) и оранжевое зарево над горизонтом (положение считается по наклону головы, чтобы стояло на линии горизонта);</li>
 * <li>косые светящиеся полосы, как искры или дождь из референса: в волне постоянно, на вспышке длиннее и ярче;</li>
 * <li>белая вспышка на каждый удар (на открытом месте на весь экран, под крышей чуть слабее, как в референсе из-под навеса) с долгим бледным послесвечением;</li>
 * <li>далёкие молнии: короткие слабые вспышки в предупреждении 2 и между ударами;</li>
 * <li>тряска камеры: заметная постоянная плюс сильный толчок на каждый удар, и «удар» по полю зрения.</li>
 * </ul>
 * Настройки клиента: {@code ui.emissionFlash} (вспышки, затемнение, зарево, полосы), {@code ui.emissionShake} (тряска). Эффекты рисуются в событии
 * интерфейса, как у заражений, поэтому при скрытом интерфейсе (F1) их нет.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionEffects {

    /** Сила вспышки по стадиям 1..3 и во сколько раз она слабее в укрытии. */
    private static final double[] FLASH_BY_STAGE = {0.80, 0.92, 1.0};
    private static final double FLASH_COVERED = 0.78;
    private static final double FLASH_RISE_SECONDS = 0.05;
    private static final double FLASH_DECAY_SECONDS = 0.85;
    /** Бледное послесвечение после вспышки: доля пика и время угасания. */
    private static final double AFTERGLOW_SHARE = 0.30;
    private static final double AFTERGLOW_DECAY_SECONDS = 2.4;

    private static final double SHAKE_DECAY_SECONDS = 0.9;
    private static final double SHAKE_KICK_PER_STAGE = 1.6;
    private static final double SHAKE_BASE_WARNING_2 = 0.30;
    private static final double SHAKE_BASE_WAVE = 0.55;
    private static final double SHAKE_BASE_WAVE_PER_STAGE = 0.12;
    private static final double FOV_PUNCH_PER_STAGE = 2.4;

    private static final double DARK_WARNING_2 = 0.42;
    private static final double DARK_WAVE = 0.60;
    private static final double DARK_SMOOTHING_SECONDS = 2.0;
    private static final double GLOW_WARNING_2 = 0.30;
    private static final double GLOW_WAVE = 0.75;

    private static final int STREAKS = 60;
    private static final float[] SX = new float[STREAKS];
    private static final float[] SY = new float[STREAKS];
    private static final float[] SLEN = new float[STREAKS];
    private static final float[] SSPEED = new float[STREAKS];
    private static final float[] SWARM = new float[STREAKS];
    private static final Random RANDOM = new Random();

    private static double dark;
    private static double glow;
    private static double clock;
    private static long lastNanos = -1L;
    private static double nextLightning = 4.0;
    private static double lightning;
    private static double lightningSecond = -1.0;
    private static boolean streaksReady;

    private EmissionEffects() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.isGamePaused()) {
            dt = 0.0;
        }
        EmissionPhase phase = ClientEmissionState.getPhase();
        double targetDark = phase == EmissionPhase.WAVE ? DARK_WAVE : phase == EmissionPhase.WARNING_2 ? DARK_WARNING_2 : 0.0;
        dark += (targetDark - dark) * (1.0 - Math.exp(-dt / DARK_SMOOTHING_SECONDS));
        double targetGlow = phase == EmissionPhase.WAVE ? GLOW_WAVE : phase == EmissionPhase.WARNING_2 ? GLOW_WARNING_2 : 0.0;
        glow += (targetGlow - glow) * (1.0 - Math.exp(-dt / (DARK_SMOOTHING_SECONDS * 1.5)));
        clock += dt;

        // далёкие молнии: в предупреждении 2 и в волне через случайные 3-9 секунд короткая слабая двойная вспышка
        lightning *= Math.exp(-dt / 0.12);
        if (lightningSecond >= 0.0) {
            lightningSecond -= dt;
            if (lightningSecond < 0.0) {
                lightning = Math.max(lightning, 0.30 + 0.20 * RANDOM.nextDouble());
                lightningSecond = -1.0;
            }
        }
        if (phase == EmissionPhase.WARNING_2 || phase == EmissionPhase.WAVE) {
            nextLightning -= dt;
            if (nextLightning <= 0.0) {
                nextLightning = 3.0 + 6.0 * RANDOM.nextDouble();
                lightning = 0.35 + 0.30 * RANDOM.nextDouble();
                lightningSecond = 0.16 + 0.1 * RANDOM.nextDouble();
            }
        } else {
            nextLightning = 4.0;
        }
        updateStreaks(dt, phase);
    }

    /** Яркость вспышки сейчас, 0..1: быстрый подъём, спад и бледное послесвечение; плюс далёкая молния. */
    static double flashNow() {
        double t = ClientEmissionState.secondsSincePulse();
        double flash = 0.0;
        if (t < FLASH_RISE_SECONDS + AFTERGLOW_DECAY_SECONDS * 5.0) {
            int stage = Math.max(1, Math.min(3, ClientEmissionState.getPulseStage()));
            double peak = FLASH_BY_STAGE[stage - 1] * (ClientEmissionState.wasPulseCovered() ? FLASH_COVERED : 1.0);
            if (t < FLASH_RISE_SECONDS) {
                flash = peak * t / FLASH_RISE_SECONDS;
            } else {
                double since = t - FLASH_RISE_SECONDS;
                flash = peak * (1.0 - AFTERGLOW_SHARE) * Math.exp(-since / FLASH_DECAY_SECONDS) + peak * AFTERGLOW_SHARE * Math.exp(-since / AFTERGLOW_DECAY_SECONDS);
            }
        }
        return Math.min(1.0, Math.max(flash, lightning));
    }

    private static void updateStreaks(double dt, EmissionPhase phase) {
        if (!streaksReady) {
            for (int i = 0; i < STREAKS; i++) {
                respawn(i, true);
            }
            streaksReady = true;
        }
        if (phase != EmissionPhase.WAVE && phase != EmissionPhase.WARNING_2) {
            return;
        }
        for (int i = 0; i < STREAKS; i++) {
            SX[i] -= SSPEED[i] * 0.42F * (float) dt;
            SY[i] += SSPEED[i] * (float) dt;
            if (SY[i] > 1.15F || SX[i] < -0.25F) {
                respawn(i, false);
            }
        }
    }

    /** Новая полоска: координаты как доли экрана (0..1), скорость в долях экрана за секунду. */
    private static void respawn(int i, boolean anywhere) {
        SX[i] = -0.1F + 1.4F * RANDOM.nextFloat();
        SY[i] = anywhere ? -0.15F + 1.3F * RANDOM.nextFloat() : -0.15F - 0.2F * RANDOM.nextFloat();
        SLEN[i] = 0.07F + 0.16F * RANDOM.nextFloat();
        SSPEED[i] = 0.9F + 1.0F * RANDOM.nextFloat();
        SWARM[i] = RANDOM.nextFloat(); // 0 белая искра, 1 оранжевая
    }

    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL || !ModConfig.ui.emissionFlash) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            return;
        }
        double flash = flashNow();
        EmissionPhase phase = ClientEmissionState.getPhase();
        boolean streaks = phase == EmissionPhase.WAVE || phase == EmissionPhase.WARNING_2;
        if (dark < 0.004 && flash < 0.004 && glow < 0.004 && !streaks) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        int w = sr.getScaledWidth();
        int h = sr.getScaledHeight();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull(); // порядок обхода вершин у косых полос произвольный
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        if (dark >= 0.004) {
            fill(0, 0, w, h, 0x060B1A, Math.min(1.0, dark));
        }
        // зарево и полосы складываются со светом экрана (светятся), остальное обычным смешиванием
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
        if (glow >= 0.004) {
            drawHorizonGlow(mc, w, h, glow * (0.8 + 0.2 * Math.sin(clock * 0.9)));
        }
        if (streaks) {
            drawStreaks(w, h, mc.displayHeight / (double) h, phase == EmissionPhase.WAVE ? 0.85 : 0.45, flash);
        }
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        if (flash >= 0.004) {
            fill(0, 0, w, h, 0xE6F0FF, Math.min(1.0, flash));
        }
        if (cull) {
            GlStateManager.enableCull();
        }
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
    }

    private static void fill(int x0, int y0, int x1, int y1, int rgb, double alpha) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        float r = (rgb >> 16 & 255) / 255.0F;
        float g = (rgb >> 8 & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;
        float a = (float) Math.max(0.0, Math.min(1.0, alpha));
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(x0, y1, 0.0).color(r, g, b, a).endVertex();
        buf.pos(x1, y1, 0.0).color(r, g, b, a).endVertex();
        buf.pos(x1, y0, 0.0).color(r, g, b, a).endVertex();
        buf.pos(x0, y0, 0.0).color(r, g, b, a).endVertex();
        tess.draw();
    }

    /** Оранжевое зарево над линией горизонта: плавный переход от прозрачного вверху к яркому у горизонта и обратно к прозрачному чуть ниже. */
    private static void drawHorizonGlow(Minecraft mc, int w, int h, double strength) {
        double fov = Math.toRadians(Math.max(30.0, Math.min(110.0, mc.gameSettings.fovSetting)));
        double pitch = Math.toRadians(Math.max(-89.0, Math.min(89.0, mc.player.rotationPitch)));
        double horizon = h / 2.0 - Math.tan(pitch) / Math.tan(fov / 2.0) * h / 2.0;
        double top = horizon - h * 0.40;
        double bottom = horizon + h * 0.06;
        float a = (float) Math.max(0.0, Math.min(1.0, strength));
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        // верхняя половина: прозрачный → оранжевый у горизонта
        buf.pos(0, horizon, 0.0).color(1.0F, 0.45F, 0.08F, a).endVertex();
        buf.pos(w, horizon, 0.0).color(1.0F, 0.45F, 0.08F, a).endVertex();
        buf.pos(w, top, 0.0).color(0.9F, 0.22F, 0.04F, 0.0F).endVertex();
        buf.pos(0, top, 0.0).color(0.9F, 0.22F, 0.04F, 0.0F).endVertex();
        // нижняя часть: оранжевый у горизонта → прозрачный
        buf.pos(0, bottom, 0.0).color(1.0F, 0.45F, 0.08F, 0.0F).endVertex();
        buf.pos(w, bottom, 0.0).color(1.0F, 0.45F, 0.08F, 0.0F).endVertex();
        buf.pos(w, horizon, 0.0).color(1.0F, 0.45F, 0.08F, a).endVertex();
        buf.pos(0, horizon, 0.0).color(1.0F, 0.45F, 0.08F, a).endVertex();
        tess.draw();
    }

    /** Косые светящиеся полосы: яркая голова внизу слева, хвост прозрачный. На вспышке длиннее и ярче. */
    private static void drawStreaks(int w, int h, double pixelsPerUnit, double base, double flash) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        double alpha = Math.min(1.0, base + 0.6 * flash);
        float stretch = (float) (1.0 + 1.6 * flash);
        // толщина в настоящих пикселях экрана (около 3, на вспышке до 6), чтобы не зависеть от масштаба интерфейса
        float half = (float) ((1.6 + 1.4 * flash) / Math.max(1.0, pixelsPerUnit));
        for (int i = 0; i < STREAKS; i++) {
            float hx = SX[i] * w;
            float hy = SY[i] * h;
            float len = SLEN[i] * h * stretch;
            float dx = 0.42F; // косой наклон: вправо-вверх от головы
            float tx = hx + len * dx;
            float ty = hy - len;
            float norm = (float) Math.sqrt(1.0 + dx * dx);
            float nx = half / norm;
            float ny = half * dx / norm;
            float r = 1.0F;
            float g = 0.85F - 0.35F * SWARM[i];
            float b = 0.70F - 0.55F * SWARM[i];
            float head = (float) (alpha * (0.6 + 0.4 * SWARM[i]));
            buf.pos(hx - nx, hy - ny, 0.0).color(r, g, b, head).endVertex();
            buf.pos(hx + nx, hy + ny, 0.0).color(r, g, b, head).endVertex();
            buf.pos(tx + nx, ty + ny, 0.0).color(r, g, b, head * 0.10F).endVertex();
            buf.pos(tx - nx, ty - ny, 0.0).color(r, g, b, head * 0.10F).endVertex();
        }
        tess.draw();
    }

    /** Тряска камеры: заметная постоянная в предупреждении 2 и в волне плюс затухающий толчок на каждый удар. */
    @SubscribeEvent
    public static void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!ModConfig.ui.emissionShake || event.getEntity() != mc.player || mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        double amp = shakeAmplitude();
        if (amp <= 0.0) {
            return;
        }
        event.setRoll((float) (event.getRoll() + amp * (Math.sin(clock * 23.0) * 0.6 + Math.sin(clock * 37.0 + 1.3) * 0.4)));
        event.setPitch((float) (event.getPitch() + amp * 0.8 * Math.sin(clock * 29.0 + 0.4)));
        event.setYaw((float) (event.getYaw() + amp * 0.6 * Math.sin(clock * 19.0 + 2.1)));
    }

    /** Удар по полю зрения: на каждый удар картинка на мгновение «вздрагивает» (приближение), потом возвращается. */
    @SubscribeEvent
    public static void onFov(EntityViewRenderEvent.FOVModifier event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!ModConfig.ui.emissionShake || event.getEntity() != mc.player) {
            return;
        }
        double t = ClientEmissionState.secondsSincePulse();
        if (t > SHAKE_DECAY_SECONDS * 5.0) {
            return;
        }
        int stage = Math.max(1, Math.min(3, ClientEmissionState.getPulseStage()));
        event.setFOV((float) (event.getFOV() - FOV_PUNCH_PER_STAGE * stage * Math.exp(-t / (SHAKE_DECAY_SECONDS * 0.6))));
    }

    /** Размах тряски в градусах: постоянная часть по фазе и стадии плюс толчок после последнего удара. */
    static double shakeAmplitude() {
        EmissionPhase phase = ClientEmissionState.getPhase();
        double base = phase == EmissionPhase.WAVE ? SHAKE_BASE_WAVE + SHAKE_BASE_WAVE_PER_STAGE * ClientEmissionState.getStage()
                : phase == EmissionPhase.WARNING_2 ? SHAKE_BASE_WARNING_2 : 0.0;
        double t = ClientEmissionState.secondsSincePulse();
        double kick = 0.0;
        if (t < SHAKE_DECAY_SECONDS * 5.0) {
            int stage = Math.max(1, Math.min(3, ClientEmissionState.getPulseStage()));
            kick = SHAKE_KICK_PER_STAGE * stage * Math.exp(-t / SHAKE_DECAY_SECONDS);
        }
        return base + kick;
    }
}
