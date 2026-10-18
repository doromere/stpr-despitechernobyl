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
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.radiation.FloaterField;
import ru.despitechernobyl.core.radiation.RadiationEffects;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Лучевая болезнь на экране: «мушки» (с 10%), покачивание картинки (с 30%), виньетка (с 60%), затемнение и пульс (с 90%).
 * Что и когда включается решает ядро ({@link RadiationEffects}); здесь только рисование, покачивание камеры и звук пульса.
 * Картинки мягкие и крупные (textures/gui/radiation_fx/), рисуются с плавной фильтрацией, поэтому не выглядят пикселями.
 * Дозу для показа сглаживаем: после антирада или выхода из зоны эффекты уходят плавно, а не скачком.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class RadiationEffectsRenderer {

    private static final int SHAPES = 5;
    private static final ResourceLocation[] FLOATER_TEXTURES = new ResourceLocation[SHAPES];
    private static final ResourceLocation VIGNETTE = new ResourceLocation(Reference.MOD_ID, "textures/gui/radiation_fx/vignette.png");
    private static final double DOSE_SMOOTHING_SECONDS = 0.8;
    private static final FloaterField FLOATERS = new FloaterField(14, SHAPES, 20260101L);

    private static RadiationEffects effects = RadiationEffects.NONE;
    private static double shownDose;
    private static boolean doseKnown;
    private static long lastNanos = -1;
    private static float lastYaw;
    private static float lastPitch;
    private static boolean haveRotation;
    private static double clock; // секунды (замирает на паузе): время для покачивания
    private static double pulsePhase;

    static {
        for (int i = 0; i < SHAPES; i++) {
            FLOATER_TEXTURES[i] = new ResourceLocation(Reference.MOD_ID, "textures/gui/radiation_fx/floater_" + i + ".png");
        }
    }

    private RadiationEffectsRenderer() {
    }

    public static RadiationEffects getEffects() {
        return effects;
    }

    /** Кадровый расчёт: время, сглаженная доза, пятна, пульс. */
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
            haveRotation = false;
            pulsePhase = 0.0;
            FLOATERS.update(Math.max(dt, 0.0), 0.0, 0.0, 0.0);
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

        double dYaw = 0.0;
        double dPitch = 0.0;
        if (haveRotation) {
            dYaw = clampTurn(player.rotationYaw - lastYaw);
            dPitch = clampTurn(player.rotationPitch - lastPitch);
        }
        lastYaw = player.rotationYaw;
        lastPitch = player.rotationPitch;
        haveRotation = true;

        clock += dt;
        FLOATERS.update(dt, effects.getFloaters(), dYaw, dPitch);
        updatePulse(dt);
    }

    private static double clampTurn(double degrees) {
        return Math.max(-40.0, Math.min(40.0, degrees));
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
        if (e.getVignette() <= 0.0 && e.getDarkness() <= 0.0 && FLOATERS.visible().isEmpty()) {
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
        double strength = e.getFloaters();
        for (FloaterField.Floater f : FLOATERS.visible()) {
            float alpha = (float) (0.70 * f.getPresence() * (0.30 + 0.70 * strength));
            bindSmooth(mc, FLOATER_TEXTURES[f.getShape() % SHAPES]);
            GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
            double size = f.getSize() * h;
            double cx = w * 0.5 * (1.0 + f.getX());
            double cy = h * 0.5 * (1.0 - f.getY());
            sprite(cx, cy, size, Math.toRadians(f.getRotation()));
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

    /** Текстура на весь экран. */
    private static void fullScreen(int w, int h) {
        draw(new double[] {0, w, w, 0}, new double[] {h, h, 0, 0});
    }

    /** Квадратная картинка с центром (cx, cy) и стороной {@code size}, повёрнутая на угол (радианы). */
    private static void sprite(double cx, double cy, double size, double rotation) {
        double cos = Math.cos(rotation);
        double sin = Math.sin(rotation);
        double[][] corners = {{-0.5, 0.5}, {0.5, 0.5}, {0.5, -0.5}, {-0.5, -0.5}};
        double[] xs = new double[4];
        double[] ys = new double[4];
        for (int i = 0; i < 4; i++) {
            double px = corners[i][0] * size;
            double py = corners[i][1] * size;
            xs[i] = cx + px * cos - py * sin;
            ys[i] = cy + px * sin + py * cos;
        }
        draw(xs, ys);
    }

    private static void draw(double[] xs, double[] ys) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buf.pos(xs[0], ys[0], 0.0).tex(0.0, 1.0).endVertex();
        buf.pos(xs[1], ys[1], 0.0).tex(1.0, 1.0).endVertex();
        buf.pos(xs[2], ys[2], 0.0).tex(1.0, 0.0).endVertex();
        buf.pos(xs[3], ys[3], 0.0).tex(0.0, 0.0).endVertex();
        tess.draw();
    }
}
