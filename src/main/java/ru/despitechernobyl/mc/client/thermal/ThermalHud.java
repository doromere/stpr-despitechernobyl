package ru.despitechernobyl.mc.client.thermal;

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
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.core.radiation.ThermalEffects;
import ru.despitechernobyl.mc.client.radiation.RadiationHud;
import ru.despitechernobyl.mc.client.psi.PsiHud;
import ru.despitechernobyl.mc.client.toxic.ToxicHud;
import ru.despitechernobyl.mc.thermal.PlayerThermal;
import ru.despitechernobyl.mc.radiation.RadiationZones;

/**
 * Окно термо-заражения (горячая зона): как окна радиации, химии и пси-излучения, только значение это температура в градусах Цельсия
 * (растёт с силой зоны в точке игрока, {@link ThermalEffects#temperatureCelsius}), а вместо дозы показан перегрев. Выезжает справа под окнами
 * радиации, химии и пси-излучения. Макета автора пока нет: общий вид взят из {@link ZoneHudV2}, значок пламени делает tools/gen_thermal_icon.py.
 * Все числа считает ядро ({@link RadiationReadout}, {@link ThermalEffects}), здесь только рисование.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ThermalHud {

    private static final ResourceLocation THERMAL_ICON = new ResourceLocation(Reference.MOD_ID, "textures/gui/thermal_icon.png");
    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    private static final int PANEL_W = ZoneHudV2.W;
    private static final int PANEL_H = ZoneHudV2.H;
    private static final int MARGIN = 24;
    private static final int TOP = 300; // положение по вертикали на холсте 1080p

    private static final SlidePanel PANEL = new SlidePanel(0.45, 4.0);
    /** Маленький квадрат со значком: остаётся, пока игрок заражён, но вне зоны. */
    private static final SlidePanel SQUARE = new SlidePanel(0.35, 0.10, 0.0); // выезжает 0.35 с, убирается за 0.1 с (при входе в зону)
    private static final int SQUARE_SIZE = 130;
    private static long lastNanos = -1L;
    // последние показания, чтобы при выезде и уезжании панель не «прыгала» нулями
    private static RadiationReadout lastReadout;

    private ThermalHud() {
    }

    /** Верх окна на холсте: под окнами радиации, химии и пси-излучения, если они сейчас на экране (иначе выше). */
    private static double top() {
        double scale = ZoneHudV2.scale();
        double rad = Math.max(RadiationHud.getPanelProgress() * (PANEL_H * scale + 16), RadiationHud.getSquareProgress() * (SQUARE_SIZE * scale + 16));
        double tox = Math.max(ToxicHud.getPanelProgress() * (PANEL_H * scale + 16), ToxicHud.getSquareProgress() * (SQUARE_SIZE * scale + 16));
        double psi = Math.max(PsiHud.getPanelProgress() * (PANEL_H * scale + 16), PsiHud.getSquareProgress() * (SQUARE_SIZE * scale + 16));
        return TOP + rad + tox + psi;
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
        if (player == null || mc.world == null || !ModConfig.ui.showThermalHud) {
            PANEL.reset();
            SQUARE.reset();
            lastReadout = null;
            return;
        }
        RadiationZones.Environment env = RadiationZones.environmentAt(mc.world, player.posX, player.posY, player.posZ, PlayerThermal.SETTINGS, HazardType.THERMAL);
        double dose = ClientThermalState.getDose();
        PlayerInventory inv = ClientInventoryState.get();
        double rating = inv.protectionRating(HazardType.THERMAL);
        boolean inZone = env != null;
        boolean contaminated = PlayerThermal.SETTINGS.isContaminated(dose);

        PANEL.update(dt, inZone);
        // квадрат выезжает, когда главное окно уже уезжает: вне зоны, заражён, окно почти спрятано
        SQUARE.update(dt, !inZone && contaminated && PANEL.getProgress() < 0.25);

        // в зоне показания считаются по месту игрока; вне зоны (окно ещё уезжает или квадрат) излучение 0, доза актуальная
        lastReadout = RadiationReadout.compute(PlayerThermal.SETTINGS, inZone ? env.level : 0, inZone ? env.falloff : 0.0, dose, rating);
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
        d.title = UiText.sentenceCase(I18n.format("ui.despitechernobyl.thermal.title"));
        d.badge = UiText.sentenceCase(I18n.format("ui.despitechernobyl.thermal.zone"));
        d.value = String.valueOf(Math.round(ThermalEffects.temperatureCelsius(r.getDisplayRate() / RadiationReadout.DISPLAY_FACTOR)));
        d.unit = "°C";
        d.segments = r.getGaugeSegments();
        d.stat(UiText.sentenceCase(I18n.format("ui.despitechernobyl.thermal.dose")), r.getDosePercent() + "%");
        d.stat(UiText.sentenceCase(I18n.format("ui.despitechernobyl.thermal.protection")), r.getProtectionPercent() + "%");
        ZoneHudV2.drawPanel(d, (ix, iy, isize, ia) -> drawIcon2(r, ix, iy, isize, ia), fade);

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** Значок пламени: цвет по дозе (светлый, оранжевый, красный), яркость мигает с частотой по дозе. */
    private static void drawIcon2(RadiationReadout r, int x, int y, int size, double alpha) {
        double t = System.nanoTime() / 1.0e9;
        double brightness = r.flashBrightness(t);
        float cr;
        float cg;
        float cb;
        switch (r.getTone()) {
            case GREEN: // малая доза: светлое тёплое пламя
                cr = 0.98F;
                cg = 0.86F;
                cb = 0.56F;
                break;
            case YELLOW: // средняя: оранжевое
                cr = 0.98F;
                cg = 0.60F;
                cb = 0.20F;
                break;
            default: // тяжёлая: красное
                cr = 0.92F;
                cg = 0.22F;
                cb = 0.18F;
                break;
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(THERMAL_ICON);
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
