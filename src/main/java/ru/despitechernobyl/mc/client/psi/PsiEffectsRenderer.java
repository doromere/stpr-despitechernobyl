package ru.despitechernobyl.mc.client.psi;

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
import ru.despitechernobyl.core.radiation.PsiEffects;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.psi.PlayerPsi;

/**
 * Пси-излучение на экране: жёлтая «сепия» (как на кадрах из игры), фиолетовая виньетка по степени и «дрожание»: картинка мира слегка двоится (тусклая копия плывёт
 * в стороны, как при головокружении) и по ней идёт мелкая рябь тонкими горизонтальными полосами. Чем выше доза, тем сильнее всё это,
 * с жёлтого уровня оттенок и виньетка медленно «дышат». Что и когда включается решает ядро ({@link PsiEffects}); здесь только рисование.
 * Кадр мира копируется в текстуру прямо перед рисованием интерфейса, поэтому окна и панели остаются ровными. Дозу для показа
 * сглаживаем, чтобы после пси-блокатора эффекты уходили плавно.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class PsiEffectsRenderer {

    private static final ResourceLocation VIGNETTE = new ResourceLocation(Reference.MOD_ID, "textures/gui/psi_vignette.png");
    private static final double DOSE_SMOOTHING_SECONDS = 0.8;
    private static final int STRIPS = 72;
    /** Смягчение эффектов: рябь и виньетка не должны мешать играть. */
    private static final double WOBBLE_SCALE = 0.6;
    private static final double VIGNETTE_SCALE = 0.75;

    private static PsiEffects effects = PsiEffects.NONE;
    private static double shownDose;
    private static boolean doseKnown;
    private static long lastNanos = -1;
    private static double clock;
    private static int frameTexture = -1;
    private static int frameW;
    private static int frameH;

    private PsiEffectsRenderer() {
    }

    public static PsiEffects getEffects() {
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
        if (player == null || mc.world == null || !ModConfig.ui.psiEffects || player.getHealth() <= 0.0F) {
            effects = PsiEffects.NONE;
            doseKnown = false;
            return;
        }
        double target = ClientPsiState.getDose();
        if (!doseKnown) {
            shownDose = target;
            doseKnown = true;
        } else {
            shownDose += (target - shownDose) * (1.0 - Math.exp(-dt / DOSE_SMOOTHING_SECONDS));
        }
        effects = PsiEffects.at(PlayerPsi.SETTINGS, shownDose);
        clock += dt;
    }

    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        PsiEffects e = effects;
        if (e.getTint() <= 0.0 && e.getVignette() <= 0.0 && e.getWobble() <= 0.0) {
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

        if (e.getWobble() > 0.01) {
            wobble(mc, w, h, e.getWobble() * WOBBLE_SCALE);
        }

        // оттенок: умножаем цвета картинки на жёлтый (больше всего теряем синий), сверху слабый песочный налёт: получается сепия
        double tint = e.getTint() * (0.85 + 0.15 * breath);
        if (tint > 0.002) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager.disableTexture2D();
            GlStateManager.color((float) (1.0 - 0.08 * tint), (float) (1.0 - 0.20 * tint), (float) (1.0 - 0.55 * tint), 1.0F);
            quad(w, h);
            GlStateManager.enableTexture2D();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            // тусклый песочный налёт сверху: цвета выцветают в жёлто-бурую «сепию», как на кадрах из игры
            int veil = (int) Math.round(Math.min(1.0, tint * 0.16) * 255.0);
            if (veil > 0) {
                Gui.drawRect(0, 0, w, h, (veil << 24) | 0xC8A860);
            }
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

    /** «Дрожание»: мелкая рябь полосами и тусклое двоение со смещением в стороны. */
    private static void wobble(Minecraft mc, int w, int h, double strength) {
        if (!captureFrame(mc)) {
            return;
        }
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        double margin = 0.03 * strength; // небольшое приближение, чтобы сдвиг не вылезал за край кадра
        // 1) рябь: каждая полоса плывёт по своей волне
        GlStateManager.disableBlend();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        for (int i = 0; i < STRIPS; i++) {
            double y0 = (double) i * h / STRIPS;
            double y1 = (double) (i + 1) * h / STRIPS;
            double shift = strength * 0.012 * (Math.sin(clock * 2.3 + i * 0.55) + 0.5 * Math.sin(clock * 3.9 - i * 1.3));
            double u0 = margin + shift;
            double u1 = 1.0 - margin + shift;
            buf.pos(0.0, y1, 0.0).tex(u0, 1.0 - y1 / h).endVertex();
            buf.pos(w, y1, 0.0).tex(u1, 1.0 - y1 / h).endVertex();
            buf.pos(w, y0, 0.0).tex(u1, 1.0 - y0 / h).endVertex();
            buf.pos(0.0, y0, 0.0).tex(u0, 1.0 - y0 / h).endVertex();
        }
        tess.draw();
        // 2) двоение: тусклая копия кадра, смещённая то вправо, то влево
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        double offset = strength * 0.02 * Math.sin(clock * 0.8);
        double offsetY = strength * 0.006 * Math.sin(clock * 1.1 + 1.0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, (float) Math.min(0.4, 0.45 * strength));
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        double u0 = margin + offset;
        double u1 = 1.0 - margin + offset;
        double v0 = margin + offsetY;
        double v1 = 1.0 - margin + offsetY;
        buf.pos(0.0, h, 0.0).tex(u0, v0).endVertex();
        buf.pos(w, h, 0.0).tex(u1, v0).endVertex();
        buf.pos(w, 0.0, 0.0).tex(u1, v1).endVertex();
        buf.pos(0.0, 0.0, 0.0).tex(u0, v1).endVertex();
        tess.draw();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
