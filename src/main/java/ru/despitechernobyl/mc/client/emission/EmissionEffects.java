package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.core.emission.StormRules;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Выброс на экране (по референсам автора: красная Припять с фиолетовыми молниями, багровый мир и дымка; и чтобы было страшно):
 * <ul>
 * <li>цвет мира: картинка умножается на красно-оранжевый (синий и зелёный уходят первыми), поверх тёмно-красная вуаль; сила по стадии бури;
 * во время вспышки молнии красный налёт бледнеет (молния освещает мир белым светом), иначе белые молнии вышли бы оранжевыми;</li>
 * <li>виньетка: тёмно-красные края сжимаются тем сильнее, чем выше стадия, и «дышат» вместе с небом;</li>
 * <li>провал во тьму: сразу после вспышки мир на миг темнее обычного (глаза «ослепли»), это страшнее ровного света;</li>
 * <li>вспышка: удар выброса бьёт бело-сиреневой вспышкой на весь экран с долгим послесвечением, далёкие молнии дают слабые;</li>
 * <li>тряска камеры: заметная постоянная плюс сильный толчок на каждый удар, и «удар» по полю зрения.</li>
 * </ul>
 * Небо, туман, молнии: {@link EmissionSkyDome}, {@link EmissionFog}, {@link EmissionStorm}. Настройки клиента: {@code ui.emissionFlash} (цвет, виньетка,
 * вспышки), {@code ui.emissionShake} (тряска). Эффекты рисуются в событии интерфейса, как у заражений, поэтому при скрытом интерфейсе (F1) их нет.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionEffects {

    private static final ResourceLocation VIGNETTE = new ResourceLocation(Reference.MOD_ID, "textures/gui/emission_vignette.png");

    /** Сила вспышки по стадиям 1..3 и во сколько раз она слабее в укрытии. */
    private static final double[] FLASH_BY_STAGE = {0.80, 0.92, 1.0};
    private static final double FLASH_COVERED = 0.78;
    private static final double FLASH_RISE_SECONDS = 0.05;
    private static final double FLASH_DECAY_SECONDS = 0.45;
    /** Бледное послесвечение после вспышки: доля пика и время угасания. */
    private static final double AFTERGLOW_SHARE = 0.10;
    private static final double AFTERGLOW_DECAY_SECONDS = 1.1;

    private static final double SHAKE_DECAY_SECONDS = 0.9;
    private static final double SHAKE_KICK_PER_STAGE = 1.6;
    private static final double SHAKE_BASE_WARNING_2 = 0.30;
    private static final double SHAKE_BASE_WAVE = 0.55;
    private static final double SHAKE_BASE_WAVE_PER_STAGE = 0.12;
    private static final double FOV_PUNCH_PER_STAGE = 2.4;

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
        if (Minecraft.getMinecraft().isGamePaused()) {
            dt = 0.0;
        }
        clock += dt;
    }

    /** Яркость вспышки на весь экран сейчас, 0..1: удар выброса (быстрый подъём, спад, бледное послесвечение) или далёкая молния. */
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
        return Math.min(1.0, Math.max(flash, EmissionStorm.screenFlash()));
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
        double intensity = EmissionStorm.intensity();
        double flash = flashNow();
        double blackout = EmissionStorm.blackout();
        if (intensity < 0.02 && flash < 0.004) {
            return;
        }
        double breath = EmissionStorm.breath();
        ScaledResolution sr = new ScaledResolution(mc);
        int w = sr.getScaledWidth();
        int h = sr.getScaledHeight();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();

        // 1) цвет мира: умножаем на красно-оранжевый
        if (intensity >= 0.02) {
            double[] g = StormRules.gradeMultiply(intensity, EmissionStorm.skyFlash());
            GlStateManager.disableTexture2D();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager.color((float) g[0], (float) g[1], (float) g[2], 1.0F);
            quad(w, h);
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            // 2) тёмно-красная вуаль (дышит) и провал во тьму после вспышки
            fill(w, h, 0x1A0406, StormRules.veilAlpha(intensity) * (0.85 + 0.30 * breath));
            if (blackout > 0.01) {
                fill(w, h, 0x060001, 0.45 * blackout);
            }
            // 3) виньетка: тёмно-красные края, сжимаются с силой бури
            double vig = StormRules.vignetteAlpha(intensity, breath);
            if (vig > 0.01) {
                GlStateManager.enableTexture2D();
                mc.getTextureManager().bindTexture(VIGNETTE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GlStateManager.color(1.0F, 1.0F, 1.0F, (float) Math.min(1.0, vig));
                Tessellator tess = Tessellator.getInstance();
                BufferBuilder buf = tess.getBuffer();
                buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
                buf.pos(0.0, h, 0.0).tex(0.0, 1.0).endVertex();
                buf.pos(w, h, 0.0).tex(1.0, 1.0).endVertex();
                buf.pos(w, 0.0, 0.0).tex(1.0, 0.0).endVertex();
                buf.pos(0.0, 0.0, 0.0).tex(0.0, 0.0).endVertex();
                tess.draw();
                GlStateManager.disableTexture2D();
            }
        }
        // 4) вспышка бело-сиреневая
        if (flash >= 0.004) {
            fill(w, h, 0xF0E2FF, Math.min(1.0, flash));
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

    private static void fill(int w, int h, int rgb, double alpha) {
        GlStateManager.disableTexture2D();
        float r = (rgb >> 16 & 255) / 255.0F;
        float g = (rgb >> 8 & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;
        GlStateManager.color(r, g, b, (float) Math.max(0.0, Math.min(1.0, alpha)));
        quad(w, h);
    }

    private static void quad(int w, int h) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buf.pos(0.0, h, 0.0).endVertex();
        buf.pos(w, h, 0.0).endVertex();
        buf.pos(w, 0.0, 0.0).endVertex();
        buf.pos(0.0, 0.0, 0.0).endVertex();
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
