package ru.despitechernobyl.mc.client.thermal;

import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.radiation.ThermalEffects;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.thermal.PlayerThermal;

/**
 * Перегрев на экране: тёплый оранжевый оттенок, красноватая виньетка по степени, жаркое марево и слепящий налёт. Марево это тонкие
 * горизонтальные полосы картинки, которые покачиваются в стороны волнами, бегущими снизу вверх (как воздух над раскалённой землёй),
 * плюс лёгкое вертикальное «дыхание» всей картинки. Налёт слепящий: с жёлтого уровня картинка выцветает к тёплому белому.
 * Чем выше доза, тем сильнее всё это, с жёлтого уровня оттенок и виньетка медленно «дышат». Что и когда включается решает ядро
 * ({@link ThermalEffects}); здесь только рисование. Кадр мира копируется в текстуру прямо перед рисованием интерфейса, поэтому окна
 * и панели остаются ровными. Дозу для показа сглаживаем, чтобы после охлаждающего геля эффекты уходили плавно.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ThermalEffectsRenderer {

    private static final ResourceLocation VIGNETTE = new ResourceLocation(Reference.MOD_ID, "textures/gui/thermal_vignette.png");
    private static final double DOSE_SMOOTHING_SECONDS = 0.8;
    private static final int STRIPS = 110;
    /** Смягчение эффектов: марево и виньетка не должны мешать играть. */
    private static final double HAZE_SCALE = 0.55;
    /** Самая сильная прозрачность слепящего налёта (при 100%): текст и цели остаются различимы. */
    private static final double GLARE_MAX_ALPHA = 0.32;
    private static final double VIGNETTE_SCALE = 0.75;

    private static ThermalEffects effects = ThermalEffects.NONE;
    private static double shownDose;
    private static boolean doseKnown;
    private static long lastNanos = -1;
    private static double clock;
    private static int frameTexture = -1;
    private static int frameW;
    private static int frameH;

    private ThermalEffectsRenderer() {
    }

    public static ThermalEffects getEffects() {
        return effects;
    }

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
        if (player == null || mc.world == null || !ModConfig.ui.thermalEffects || player.getHealth() <= 0.0F) {
            effects = ThermalEffects.NONE;
            doseKnown = false;
            return;
        }
        double target = ClientThermalState.getDose();
        if (!doseKnown) {
            shownDose = target;
            doseKnown = true;
        } else {
            shownDose += (target - shownDose) * (1.0 - Math.exp(-dt / DOSE_SMOOTHING_SECONDS));
        }
        effects = ThermalEffects.at(PlayerThermal.SETTINGS, shownDose);
        clock += dt;
    }

    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        ThermalEffects e = effects;
        if (e.getTint() <= 0.0 && e.getVignette() <= 0.0 && e.getHaze() <= 0.0 && e.getGlare() <= 0.0) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution sr = new ScaledResolution(mc);
        int w = sr.getScaledWidth();
        int h = sr.getScaledHeight();
        double breath = e.getBreath() * (0.5 + 0.5 * Math.sin(clock * 0.9)); // 0..1, медленно

        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        if (e.getHaze() > 0.01) {
            haze(mc, w, h, e.getHaze() * HAZE_SCALE);
        }

        // оттенок: умножаем цвета картинки на тёплый оранжевый (больше всего теряем синий), сверху лёгкий оранжевый налёт
        double tint = e.getTint() * (0.85 + 0.15 * breath);
        if (tint > 0.002) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager.disableTexture2D();
            GlStateManager.color((float) (1.0 - 0.02 * tint), (float) (1.0 - 0.22 * tint), (float) (1.0 - 0.58 * tint), 1.0F);
            quad(w, h);
            GlStateManager.enableTexture2D();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            int veil = (int) Math.round(Math.min(1.0, tint * 0.14) * 255.0);
            if (veil > 0) {
                Gui.drawRect(0, 0, w, h, (veil << 24) | 0xD8782C);
            }
        }
        // слепящий налёт: картинка выцветает к тёплому белому, чуть пульсирует
        double glare = e.getGlare() * GLARE_MAX_ALPHA * (0.85 + 0.15 * breath);
        if (glare > 0.003) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            Gui.drawRect(0, 0, w, h, ((int) Math.round(glare * 255.0) << 24) | 0xFFEBC8);
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        double vignette = Math.min(1.0, e.getVignette() * VIGNETTE_SCALE * (0.85 + 0.3 * breath));
        if (vignette > 0.002) {
            mc.getTextureManager().bindTexture(VIGNETTE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GlStateManager.color(1.0F, 1.0F, 1.0F, (float) vignette);
            Tessellator tess = Tessellator.getInstance();
            BufferBuilder buf = tess.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            buf.pos(0.0, h, 0.0).tex(0.0, 1.0).endVertex();
            buf.pos(w, h, 0.0).tex(1.0, 1.0).endVertex();
            buf.pos(w, 0.0, 0.0).tex(1.0, 0.0).endVertex();
            buf.pos(0.0, 0.0, 0.0).tex(0.0, 0.0).endVertex();
            tess.draw();
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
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

    /** Копирует кадр мира в текстуру (размер подстраивается под окно). */
    private static boolean captureFrame(Minecraft mc) {
        int pw = mc.displayWidth;
        int ph = mc.displayHeight;
        if (pw <= 0 || ph <= 0) {
            return false;
        }
        if (frameTexture < 0) {
            frameTexture = GlStateManager.generateTexture();
            frameW = 0;
        }
        GlStateManager.bindTexture(frameTexture);
        if (frameW != pw || frameH != ph) {
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, pw, ph, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
            frameW = pw;
            frameH = ph;
        }
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, pw, ph);
        return true;
    }

    /** Жаркое марево: каждая тонкая полоса картинки качается в сторону, волны бегут снизу вверх; вся картинка слегка «дышит» по вертикали. */
    private static void haze(Minecraft mc, int w, int h, double strength) {
        if (!captureFrame(mc)) {
            return;
        }
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.disableBlend();
        double margin = 0.025 * strength; // небольшое приближение, чтобы сдвиг не вылезал за край кадра
        double breathY = strength * 0.004 * Math.sin(clock * 1.3);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        for (int i = 0; i < STRIPS; i++) {
            double y0 = (double) i * h / STRIPS;
            double y1 = (double) (i + 1) * h / STRIPS;
            // полосы выше по экрану получают волну позже: фаза растёт с номером полосы вниз, значит гребни бегут вверх
            double shift = strength * 0.010 * (Math.sin(clock * 3.4 + i * 0.42) + 0.6 * Math.sin(clock * 5.7 + i * 0.97 + 1.3));
            double u0 = margin + shift;
            double u1 = 1.0 - margin + shift;
            double v0 = 1.0 - y0 / h;
            double v1 = 1.0 - y1 / h;
            buf.pos(0.0, y1, 0.0).tex(u0, v1 + breathY).endVertex();
            buf.pos(w, y1, 0.0).tex(u1, v1 + breathY).endVertex();
            buf.pos(w, y0, 0.0).tex(u1, v0 + breathY).endVertex();
            buf.pos(0.0, y0, 0.0).tex(u0, v0 + breathY).endVertex();
        }
        tess.draw();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
