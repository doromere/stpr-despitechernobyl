package ru.despitechernobyl.mc.client.radiation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import java.util.Random;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.radiation.RadiationEffects;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Лучевая болезнь на экране: серый анимированный «белый шум» как у телевизора (с 10%, чем больше доза, тем он плотнее),
 * покачивание картинки (с 30%), виньетка и красная пульсация экрана (с 60%), затемнение и пульс (с 90%).
 * Что и когда включается решает ядро ({@link RadiationEffects}); здесь только рисование, покачивание камеры и звук пульса.
 * Шум это одна бесшовная серая плитка (textures/gui/radiation_fx/noise.png): 20 раз в секунду её случайно сдвигают и переворачивают,
 * поэтому зерно «бежит», а не стоит на месте. Зерно мельче пикселя Minecraft, на пиксельный экран не похоже.
 * Дозу для показа сглаживаем: после антирада или выхода из зоны эффекты уходят плавно, а не скачком.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class RadiationEffectsRenderer {

    private static final ResourceLocation NOISE = new ResourceLocation(Reference.MOD_ID, "textures/gui/radiation_fx/noise.png");
    private static final int NOISE_TILE = 256; // размер плитки шума в пикселях
    private static final double NOISE_TEXEL = 1.5; // сколько пикселей экрана занимает один пиксель плитки (мельче зерно, если меньше)
    private static final double NOISE_STEP_SECONDS = 1.0 / 20.0;
    private static final ResourceLocation VIGNETTE = new ResourceLocation(Reference.MOD_ID, "textures/gui/radiation_fx/vignette.png");
    private static final double DOSE_SMOOTHING_SECONDS = 0.8;
    private static final Random RANDOM = new Random();

    private static RadiationEffects effects = RadiationEffects.NONE;
    private static double shownDose;
    private static boolean doseKnown;
    private static long lastNanos = -1;
    private static double clock; // секунды (замирает на паузе): время для покачивания
    private static double pulsePhase;
    private static double noiseTimer;
    private static float noiseU;
    private static float noiseV;
    private static boolean noiseFlipU;
    private static boolean noiseFlipV;
    private static double noiseFlicker = 1.0;

    private RadiationEffectsRenderer() {
    }

    public static RadiationEffects getEffects() {
        return effects;
    }

    /** Кадровый расчёт: время, сглаженная доза, шум, пульс. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        if (mc.isGamePaused()) {
            dt = 0.0;
        }
        if (player == null || mc.world == null || !ModConfig.ui.radiationEffects || player.getHealth() <= 0.0F) {
            effects = RadiationEffects.NONE;
            doseKnown = false;
            pulsePhase = 0.0;
            return;
        }
        double target = ClientRadiationState.getDose();
        if (!doseKnown) {
            shownDose = target;
            doseKnown = true;
        } else {
            shownDose += (target - shownDose) * (1.0 - Math.exp(-dt / DOSE_SMOOTHING_SECONDS));
        }
        effects = RadiationEffects.at(PlayerRadiation.SETTINGS, shownDose);

        clock += dt;
        updateNoise(dt);
        updatePulse(dt);
    }

    /** Раз в 1/20 секунды берём новый случайный сдвиг плитки шума, поворот по осям и лёгкое «мерцание» яркости. */
    private static void updateNoise(double dt) {
        noiseTimer += dt;
        if (noiseTimer < NOISE_STEP_SECONDS) {
            return;
        }
        noiseTimer = 0.0;
        noiseU = RANDOM.nextFloat();
        noiseV = RANDOM.nextFloat();
        noiseFlipU = RANDOM.nextBoolean();
        noiseFlipV = RANDOM.nextBoolean();
        noiseFlicker = 0.82 + 0.3 * RANDOM.nextDouble();
    }

    private static void updatePulse(double dt) {
        double bpm = effects.getPulseBpm();
        if (bpm <= 0.0) {
            pulsePhase = 1.0; // следующий удар прозвучит сразу, как только пульс появится
            return;
        }
        pulsePhase += dt * bpm / 60.0;
        if (pulsePhase >= 1.0) {
            pulsePhase -= Math.floor(pulsePhase);
            double strength = effects.getPulse();
            // запись длится как два удара через 0.24 с при 70 уд/мин; ускоряем её вместе с пульсом, чтобы толчки попадали в такт
            UiSounds.play(ModSounds.RADIATION_PULSE, (float) (0.5 + 0.8 * (strength - 0.5)), (float) Math.max(1.0, bpm / 70.0));
        }
    }

    /** Покачивание: лёгкий крен и качка камеры, «картинку ведёт». Прибавляется к тому, что уже сделали другие (например, камера от первого лица). */
    @SubscribeEvent
    public static void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        double sway = effects.getSway();
        Minecraft mc = Minecraft.getMinecraft();
        if (sway <= 0.0 || event.getEntity() != mc.player || mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        double t = clock;
        event.setRoll((float) (event.getRoll() + sway * 0.9 * (0.6 * Math.sin(t * 0.45) + 0.4 * Math.sin(t * 0.83 + 1.3))));
        event.setPitch((float) (event.getPitch() + sway * 0.5 * Math.sin(t * 0.37 + 0.5)));
        event.setYaw((float) (event.getYaw() + sway * 0.5 * Math.sin(t * 0.29)));
    }

    /** Лёгкое «дыхание» поля зрения вместе с покачиванием. */
    @SubscribeEvent
    public static void onFov(EntityViewRenderEvent.FOVModifier event) {
        double sway = effects.getSway();
        if (sway > 0.0 && event.getEntity() == Minecraft.getMinecraft().player) {
            event.setFOV((float) (event.getFOV() + sway * 1.6 * Math.sin(clock * 0.6 + 0.8)));
        }
    }

    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        RadiationEffects e = effects;
        if (e.getVignette() <= 0.0 && e.getDarkness() <= 0.0 && e.getNoise() <= 0.0 && e.getDamageTint() <= 0.0) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution sr = new ScaledResolution(mc);
        int w = sr.getScaledWidth();
        int h = sr.getScaledHeight();
        double beat = e.getPulse() > 0.0 ? RadiationEffects.pulseEnvelope(pulsePhase) * e.getPulse() : 0.0;

        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);

        // красный уровень: экран слабо пульсирует красным, чем выше доза, тем сильнее и чаще («персонаж умирает»)
        double tint = e.getDamageTint();
        if (tint > 0.0) {
            double wave = 0.5 + 0.5 * Math.sin(clock * Math.PI * 2.0 * (0.5 + 1.2 * tint));
            int alphaByte = (int) Math.round(Math.min(1.0, tint * 0.22 * (0.35 + 0.65 * wave)) * 255.0);
            if (alphaByte > 0) {
                Gui.drawRect(0, 0, w, h, (alphaByte << 24) | 0xB01010);
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            }
        }
        double dark = e.getDarkness() * (0.55 + 0.14 * beat);
        if (dark > 0.002) {
            Gui.drawRect(0, 0, w, h, ((int) Math.round(Math.min(1.0, dark) * 255.0) << 24));
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        }
        GlStateManager.disableAlpha(); // иначе игра отсекает самые прозрачные пиксели и мягкие края становятся ступенчатыми
        double vignette = Math.min(1.0, 0.85 * e.getVignette() + 0.28 * beat);
        if (vignette > 0.002) {
            bindSmooth(mc, VIGNETTE);
            GlStateManager.color(1.0F, 1.0F, 1.0F, (float) vignette);
            fullScreen(w, h);
        }
        double noise = e.getNoise();
        if (noise > 0.0) {
            // сила шума растёт плавно с дозы; корень даёт заметное начало без резкого скачка на пороге
            float alpha = (float) Math.min(0.6, 0.5 * Math.pow(noise, 0.7) * noiseFlicker);
            bindSmooth(mc, NOISE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
            double perTexel = NOISE_TEXEL / sr.getScaleFactor(); // размер одного пикселя плитки в единицах экрана игры
            float uSpan = (float) (w / (NOISE_TILE * perTexel));
            float vSpan = (float) (h / (NOISE_TILE * perTexel));
            float u0 = noiseU;
            float v0 = noiseV;
            fullScreen(w, h, noiseFlipU ? u0 + uSpan : u0, noiseFlipV ? v0 + vSpan : v0, noiseFlipU ? u0 : u0 + uSpan, noiseFlipV ? v0 : v0 + vSpan);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
    }

    private static void bindSmooth(Minecraft mc, ResourceLocation texture) {
        mc.getTextureManager().bindTexture(texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    /** Текстура на весь экран; (u0, v0) соответствует левому верхнему углу, (u1, v1) правому нижнему (можно больше 1: плитка повторяется). */
    private static void fullScreen(int w, int h) {
        fullScreen(w, h, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    private static void fullScreen(int w, int h, float u0, float v0, float u1, float v1) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buf.pos(0.0, h, 0.0).tex(u0, v1).endVertex();
        buf.pos(w, h, 0.0).tex(u1, v1).endVertex();
        buf.pos(w, 0.0, 0.0).tex(u1, v0).endVertex();
        buf.pos(0.0, 0.0, 0.0).tex(u0, v0).endVertex();
        tess.draw();
    }
}
