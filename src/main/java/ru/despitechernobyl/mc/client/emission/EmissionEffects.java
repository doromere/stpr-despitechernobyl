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
 * <li>тёмно-синее затемнение (сильное в волне);</li>
 * <li>белая вспышка на каждый удар (на открытом месте на весь экран, под крышей чуть слабее, как в референсе из-под навеса) с долгим бледным послесвечением;</li>
 * <li>далёкие молнии: короткие слабые вспышки в предупреждении 2 и между ударами;</li>
 * <li>тряска камеры: заметная постоянная плюс сильный толчок на каждый удар, и «удар» по полю зрения.</li>
 * </ul>
 * Оранжевого зарева над горизонтом и косых светящихся полос («капель») здесь больше нет: автор их убрал, они вернутся только как часть неба.
 * Настройки клиента: {@code ui.emissionFlash} (вспышки, молнии, затемнение), {@code ui.emissionShake} (тряска). Эффекты рисуются в событии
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

    private static final Random RANDOM = new Random();

    private static double dark;
    private static double clock;
    private static long lastNanos = -1L;
    private static double nextLightning = 4.0;
    private static double lightning;
    private static double lightningSecond = -1.0;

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
        if (dark < 0.004 && flash < 0.004) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        int w = sr.getScaledWidth();
        int h = sr.getScaledHeight();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull();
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
