package ru.despitechernobyl.mc.client.toxic;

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
import ru.despitechernobyl.core.radiation.ToxicEffects;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.toxic.PlayerToxic;

/**
 * Отравление химией на экране: зелёный оттенок, зеленоватая виньетка и «таяние»: картинка мира делится на тонкие горизонтальные полосы,
 * которые плавно плывут вправо и влево и чуть оседают вниз, как будто изображение течёт. Чем выше доза, тем сильнее всё это.
 * Что и когда включается решает ядро ({@link ToxicEffects}); здесь только рисование. Кадр мира копируется в текстуру
 * прямо перед рисованием интерфейса, поэтому окна и панели остаются ровными. Дозу для показа сглаживаем, чтобы после антидота
 * эффекты уходили плавно.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ToxicEffectsRenderer {

    private static final ResourceLocation VIGNETTE = new ResourceLocation(Reference.MOD_ID, "textures/gui/toxic_vignette.png");
    private static final double DOSE_SMOOTHING_SECONDS = 0.8;
    private static final int STRIPS = 72;
    /** Смягчение эффектов: оттенок болотный, а не «кислотный», «таяние» и виньетка слабее. */
    private static final double MELT_SCALE = 0.55;
    private static final double VIGNETTE_SCALE = 0.7;

    private static ToxicEffects effects = ToxicEffects.NONE;
    private static double shownDose;
    private static boolean doseKnown;
    private static long lastNanos = -1;
    private static double clock;
    private static int frameTexture = -1;
    private static int frameW;
    private static int frameH;

    private ToxicEffectsRenderer() {
    }

    public static ToxicEffects getEffects() {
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
        if (player == null || mc.world == null || !ModConfig.ui.toxicEffects || player.getHealth() <= 0.0F) {
            effects = ToxicEffects.NONE;
            doseKnown = false;
            return;
        }
        double target = ClientToxicState.getDose();
        if (!doseKnown) {
            shownDose = target;
            doseKnown = true;
        } else {
            shownDose += (target - shownDose) * (1.0 - Math.exp(-dt / DOSE_SMOOTHING_SECONDS));
        }
        effects = ToxicEffects.at(PlayerToxic.SETTINGS, shownDose);
        clock += dt;
    }

    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        ToxicEffects e = effects;
        if (e.getTint() <= 0.0 && e.getVignette() <= 0.0 && e.getMelt() <= 0.0) {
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

        if (e.getMelt() > 0.01) {
            melt(mc, w, h, e.getMelt() * MELT_SCALE);
        }

        // оттенок: умножаем цвета картинки на приглушённый зелёный (слегка теряем красный и синий), без яркого тумана
        double tint = e.getTint() * (0.85 + 0.15 * breath);
        if (tint > 0.002) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager.disableTexture2D();
            GlStateManager.color((float) (1.0 - 0.26 * tint), (float) (1.0 - 0.03 * tint), (float) (1.0 - 0.30 * tint), 1.0F);
            quad(w, h);
            GlStateManager.enableTexture2D();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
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

    /** «Таяние»: копия кадра рисуется полосами, у каждой полосы свой сдвиг по волне (вбок и чуть вниз). */
    private static void melt(Minecraft mc, int w, int h, double strength) {
        int pw = mc.displayWidth;
        int ph = mc.displayHeight;
        if (pw <= 0 || ph <= 0) {
            return;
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

        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        double marginU = 0.035 * strength; // небольшое приближение, чтобы сдвиг не вылезал за край кадра
        double marginV = 0.02 * strength;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        for (int i = 0; i < STRIPS; i++) {
            double y0 = (double) i * h / STRIPS;
            double y1 = (double) (i + 1) * h / STRIPS;
            double shift = strength * (0.022 * Math.sin(clock * 1.3 + i * 0.35) + 0.012 * Math.sin(clock * 2.1 - i * 0.8));
            double sag = marginV * (0.5 + 0.5 * Math.sin(clock * 0.7 + i * 0.12)) - marginV * 0.5;
            double u0 = marginU + shift;
            double u1 = 1.0 - marginU + shift;
            // v в текстуре идёт снизу вверх; полоса сверху экрана это верх текстуры
            double v0 = 1.0 - (y0 / h) * (1.0 - 2 * marginV) - marginV + sag;
            double v1 = 1.0 - (y1 / h) * (1.0 - 2 * marginV) - marginV + sag;
            buf.pos(0.0, y1, 0.0).tex(u0, v1).endVertex();
            buf.pos(w, y1, 0.0).tex(u1, v1).endVertex();
            buf.pos(w, y0, 0.0).tex(u1, v0).endVertex();
            buf.pos(0.0, y0, 0.0).tex(u0, v0).endVertex();
        }
        tess.draw();
        GlStateManager.enableBlend();
    }
}
