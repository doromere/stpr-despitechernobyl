package ru.despitechernobyl.mc.client.toxic;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationReadout;
import ru.despitechernobyl.core.ui.SlidePanel;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.hud.ZoneHudV2;
import ru.despitechernobyl.mc.client.ui.UiText;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.core.radiation.ToxicEffects;
import ru.despitechernobyl.mc.client.radiation.RadiationHud;
import ru.despitechernobyl.mc.toxic.PlayerToxic;
import ru.despitechernobyl.mc.radiation.RadiationZones;

/**
 * Окно радиации по макету автора: выезжает справа, когда игрок в зоне заражения, и уезжает через несколько секунд после выхода.
 * Значение и шкала показывают силу излучения в точке игрока, значок мигает по накопленной дозе (цвет и частота).
 * Все числа считает ядро ({@link RadiationReadout}), здесь только рисование. Координаты макета 760 на 226, дальше масштаб из настроек.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ToxicHud {

    private static final ResourceLocation BIOHAZARD = new ResourceLocation(Reference.MOD_ID, "textures/gui/toxic_biohazard.png");
    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    private static final int PANEL_W = ZoneHudV2.W;
    private static final int PANEL_H = ZoneHudV2.H;
    private static final int MARGIN = 24;
    private static final int TOP = 300; // положение по вертикали на холсте 1080p

    private static final int C_BG = 0xEB2B2B2B;
    private static final int C_EDGE = 0xFF3A3A3A;
    private static final int C_LABEL = 0xFF8A8A8A;
    private static final int C_TEXT = 0xFFEDEDED;
    private static final int C_SEG_ON = 0xFFA0A0A0;
    private static final int C_SEG_TOP = 0xFFF2F2F2;
    private static final int C_SEG_OFF = 0xFF363636;

    private static final SlidePanel PANEL = new SlidePanel(0.45, 4.0);
    /** Маленький квадрат со значком: остаётся, пока игрок заражён, но вне зоны. */
    private static final SlidePanel SQUARE = new SlidePanel(0.35, 0.10, 0.0); // выезжает 0.35 с, убирается за 0.1 с (при входе в зону)
    private static final int SQUARE_SIZE = 130;
    private static long lastNanos = -1L;
    // последние показания, чтобы при выезде и уезжании панель не «прыгала» нулями
    private static RadiationReadout lastReadout;

    private ToxicHud() {
    }

    /** Верх окна на холсте: сразу под окном радиации, если оно сейчас на экране (иначе на её месте). */
    private static double top() {
        double scale = ZoneHudV2.scale();
        double below = Math.max(RadiationHud.getPanelProgress() * (PANEL_H * scale + 16), RadiationHud.getSquareProgress() * (SQUARE_SIZE * scale + 16));
        return TOP + below;
    }

    /** Насколько выехал маленький квадрат (0..1). Для проверок. */
    public static double getSquareProgress() {
        return SQUARE.getProgress();
    }

    /** Насколько выехало главное окно (0..1). Для проверок. */
    public static double getPanelProgress() {
        return PANEL.getProgress();
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        if (player == null || mc.world == null || !ModConfig.ui.showToxicHud) {
            PANEL.reset();
            SQUARE.reset();
            lastReadout = null;
            return;
        }
        RadiationZones.Environment env = RadiationZones.environmentAt(mc.world, player.posX, player.posY, player.posZ, PlayerToxic.SETTINGS, HazardType.CHEMICAL);
        double dose = ClientToxicState.getDose();
        PlayerInventory inv = ClientInventoryState.get();
        double rating = inv.protectionRating(HazardType.CHEMICAL);
        boolean inZone = env != null;
        boolean contaminated = PlayerToxic.SETTINGS.isContaminated(dose);

        PANEL.update(dt, inZone);
        // квадрат выезжает, когда главное окно уже уезжает: вне зоны, заражён, окно почти спрятано
        SQUARE.update(dt, !inZone && contaminated && PANEL.getProgress() < 0.25);

        // в зоне показания считаются по месту игрока; вне зоны (окно ещё уезжает или квадрат) излучение 0, доза актуальная
        lastReadout = RadiationReadout.compute(PlayerToxic.SETTINGS, inZone ? env.level : 0, inZone ? env.falloff : 0.0, dose, rating);
        if (HudVisibility.isHidden()) {
            return;
        }
        // квадрат рисуем первым: окно, выезжая, закрывает его, а не наоборот
        if (SQUARE.isVisible()) {
            drawSquare(mc, lastReadout, SQUARE.eased());
        }
        if (PANEL.isVisible()) {
            draw(mc, lastReadout, PANEL.eased());
        }
    }

    private static int withAlpha(int argb, double alpha) {
        int a = (int) Math.round((argb >>> 24) * Math.max(0.0, Math.min(1.0, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private static void draw(Minecraft mc, RadiationReadout r, double slide) {
        ScaledResolution sr = new ScaledResolution(mc);
        int sf = sr.getScaleFactor();
        double cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sf;
        double offX = (sr.getScaledWidth_double() - CANVAS_W * cs) / 2.0;
        double offY = (sr.getScaledHeight_double() - CANVAS_H * cs) / 2.0;
        double scale = ZoneHudV2.scale();
        double panelW = PANEL_W * scale;
        double shownX = CANVAS_W - panelW - MARGIN;
        double x = CANVAS_W + 10 - (CANVAS_W + 10 - shownX) * slide;
        double fade = Math.min(1.0, slide * 1.6);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        GlStateManager.translate((float) x, (float) top(), 0.0F);
        GlStateManager.scale((float) scale, (float) scale, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();

        ZoneHudV2.Data d = new ZoneHudV2.Data();
        d.title = UiText.sentenceCase(I18n.format("ui.despitechernobyl.tox.title"));
        d.badge = UiText.sentenceCase(I18n.format("ui.despitechernobyl.tox.zone"));
        d.value = String.valueOf(Math.round(r.getDisplayRate() / RadiationReadout.DISPLAY_FACTOR * ToxicEffects.DISPLAY_FACTOR));
        d.unit = I18n.format("ui.despitechernobyl.tox.unit");
        d.cubed = true;
        d.segments = r.getGaugeSegments();
        d.stat(UiText.sentenceCase(I18n.format("ui.despitechernobyl.tox.dose")), r.getDosePercent() + "%");
        d.stat(UiText.sentenceCase(I18n.format("ui.despitechernobyl.tox.protection")), r.getProtectionPercent() + "%");
        ZoneHudV2.drawPanel(d, (ix, iy, isize, ia) -> drawIcon2(r, ix, iy, isize, ia), fade);

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** Значок радиации: цвет по дозе (зелёный, жёлтый, красный), яркость мигает с частотой по дозе. */
    private static void drawIcon2(RadiationReadout r, int x, int y, int size, double alpha) {
        double t = System.nanoTime() / 1.0e9;
        double brightness = r.flashBrightness(t);
        float cr;
        float cg;
        float cb;
        switch (r.getTone()) {
            case GREEN:
                cr = 0.52F;
                cg = 0.88F;
                cb = 0.30F;
                break;
            case YELLOW:
                cr = 0.92F;
                cg = 0.78F;
                cb = 0.24F;
                break;
            default:
                cr = 0.90F;
                cg = 0.28F;
                cb = 0.24F;
                break;
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(BIOHAZARD);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.color(cr, cg, cb, (float) (brightness * alpha));
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, size, size, size, size);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Маленький квадрат с мигающим значком, того же стиля, что окно. Цвет и частота мигания по дозе. */
    private static void drawSquare(Minecraft mc, RadiationReadout r, double slide) {
        ScaledResolution sr = new ScaledResolution(mc);
        int sf = sr.getScaleFactor();
        double cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sf;
        double offX = (sr.getScaledWidth_double() - CANVAS_W * cs) / 2.0;
        double offY = (sr.getScaledHeight_double() - CANVAS_H * cs) / 2.0;
        double scale = ZoneHudV2.scale();
        double shownX = CANVAS_W - SQUARE_SIZE * scale - MARGIN;
        double x = CANVAS_W + 10 - (CANVAS_W + 10 - shownX) * slide;
        double fade = Math.min(1.0, slide * 1.6);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        GlStateManager.translate((float) x, (float) top(), 0.0F);
        GlStateManager.scale((float) scale, (float) scale, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        ZoneHudV2.drawSquare((ix, iy, isize, ia) -> drawIcon2(r, ix, iy, isize, ia), fade);
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }
}
