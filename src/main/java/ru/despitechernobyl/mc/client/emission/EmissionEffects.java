package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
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
 * Выброс на экране (пока без неба, оно придёт со скайбоксами): тёмно-синее затемнение во втором предупреждении и в волне,
 * белая вспышка на каждый удар (в укрытии слабее, как в референсе автора: из-под навеса вспышки тоже видны) и тряска камеры:
 * постоянная лёгкая и толчок на каждый удар. Сила вспышки и толчка растёт со стадией. Отключается в настройках
 * (`ui.emissionFlash`, `ui.emissionShake`). Эффекты рисуются в событии интерфейса, как у заражений, поэтому при скрытом интерфейсе (F1) их нет.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionEffects {

    /** Сила вспышки по стадиям 1..3 и во сколько раз она слабее в укрытии. */
    private static final double[] FLASH_BY_STAGE = {0.55, 0.78, 1.0};
    private static final double FLASH_COVERED = 0.55;
    private static final double FLASH_RISE_SECONDS = 0.06;
    private static final double FLASH_DECAY_SECONDS = 0.5;
    private static final double SHAKE_DECAY_SECONDS = 0.7;
    private static final double DARK_WARNING_2 = 0.24;
    private static final double DARK_WAVE = 0.45;
    private static final double DARK_SMOOTHING_SECONDS = 2.5;

    private static double dark;
    private static double clock;
    private static long lastNanos = -1L;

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
        double target = phase == EmissionPhase.WAVE ? DARK_WAVE : phase == EmissionPhase.WARNING_2 ? DARK_WARNING_2 : 0.0;
        dark += (target - dark) * (1.0 - Math.exp(-dt / DARK_SMOOTHING_SECONDS));
        clock += dt;
    }

    /** Яркость вспышки сейчас, 0..1. */
    static double flashNow() {
        double t = ClientEmissionState.secondsSincePulse();
        if (t > FLASH_RISE_SECONDS + FLASH_DECAY_SECONDS * 6.0) {
            return 0.0;
        }
        int stage = Math.max(1, Math.min(3, ClientEmissionState.getPulseStage()));
        double peak = FLASH_BY_STAGE[stage - 1] * (ClientEmissionState.wasPulseCovered() ? FLASH_COVERED : 1.0);
        double shape = t < FLASH_RISE_SECONDS ? t / FLASH_RISE_SECONDS : Math.exp(-(t - FLASH_RISE_SECONDS) / FLASH_DECAY_SECONDS);
        return peak * shape;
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
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        if (dark >= 0.004) {
            Gui.drawRect(0, 0, w, h, ((int) Math.round(Math.min(1.0, dark) * 255.0) << 24) | 0x080E1E);
        }
        if (flash >= 0.004) {
            Gui.drawRect(0, 0, w, h, ((int) Math.round(Math.min(1.0, flash) * 255.0) << 24) | 0xE6F0FF);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
    }

    /** Тряска камеры: лёгкая постоянная в предупреждении 2 и в волне плюс затухающий толчок на каждый удар. */
    @SubscribeEvent
    public static void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!ModConfig.ui.emissionShake || event.getEntity() != mc.player || mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        EmissionPhase phase = ClientEmissionState.getPhase();
        double base = phase == EmissionPhase.WAVE ? 0.16 + 0.05 * ClientEmissionState.getStage() : phase == EmissionPhase.WARNING_2 ? 0.08 : 0.0;
        double t = ClientEmissionState.secondsSincePulse();
        double kick = 0.0;
        if (t < SHAKE_DECAY_SECONDS * 5.0) {
            int stage = Math.max(1, Math.min(3, ClientEmissionState.getPulseStage()));
            kick = 0.7 * stage * Math.exp(-t / SHAKE_DECAY_SECONDS);
        }
        double amp = base + kick;
        if (amp <= 0.0) {
            return;
        }
        event.setRoll((float) (event.getRoll() + amp * (Math.sin(clock * 23.0) * 0.6 + Math.sin(clock * 37.0 + 1.3) * 0.4)));
        event.setPitch((float) (event.getPitch() + amp * 0.8 * Math.sin(clock * 29.0 + 0.4)));
        event.setYaw((float) (event.getYaw() + amp * 0.6 * Math.sin(clock * 19.0 + 2.1)));
    }
}
