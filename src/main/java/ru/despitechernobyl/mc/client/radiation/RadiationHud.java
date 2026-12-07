package ru.despitechernobyl.mc.client.radiation;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationReadout;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.core.ui.SlidePanel;
import ru.despitechernobyl.mc.client.hud.HudScreen;
import ru.despitechernobyl.mc.client.hud.HudV3Draw;
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.mc.client.hud.StatusHud;
import ru.despitechernobyl.mc.client.hud.ZoneHudV2;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;
import ru.despitechernobyl.mc.radiation.RadiationZones;

/**
 * Карточка радиации HUD v3 (art/ui/new_zaraz.png):
 * - При входе в зону заражения плавно выезжает справа над строкой статусов (уезжает через 4 с после выхода).
 * - Пока игрок заражён вне зоны, отображается мини-иконка с убывающей шкалой дозы в общей строке StatusHud.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class RadiationHud {

    private static final SlidePanel PANEL = new SlidePanel(0.45, 4.0);
    private static final SlidePanel SQUARE = new SlidePanel(0.35, 0.10, 0.0);
    private static long lastNanos = -1L;
    private static RadiationReadout lastReadout;

    private RadiationHud() {
    }

    public static double getSquareProgress() {
        return SQUARE.getProgress();
    }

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
        double dt = lastNanos < 0L ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        if (player == null || mc.world == null || !ModConfig.ui.showRadiationHud) {
            PANEL.reset();
            SQUARE.reset();
            lastReadout = null;
            ZoneHudV2.setMini(HazardType.RADIATION, null);
            return;
        }
        RadiationZones.Environment env = RadiationZones.environmentAt(mc.world, player.posX, player.posY, player.posZ, PlayerRadiation.SETTINGS);
        double dose = ClientRadiationState.getDose();
        PlayerInventory inv = ClientInventoryState.get();
        double rating = inv.protectionRating(HazardType.RADIATION);
        boolean inZone = env != null;
        boolean contaminated = PlayerRadiation.SETTINGS.isContaminated(dose);

        PANEL.update(dt, inZone);
        SQUARE.update(dt, !inZone && contaminated && PANEL.getProgress() < 0.25);

        lastReadout = RadiationReadout.compute(PlayerRadiation.SETTINGS, inZone ? env.level : 0, inZone ? env.falloff : 0.0, dose, rating);

        if (SQUARE.isVisible()) {
            double doseShare = Math.max(0.0, Math.min(1.0, dose / PlayerRadiation.SETTINGS.getMaxDose()));
            ZoneHudV2.setMini(HazardType.RADIATION, new ZoneHudV2.MiniEntry(
                    HudV3Draw.ICON_HAZARD_RAD, doseShare, ZoneHudV2.tierFromDose(lastReadout), SQUARE.eased()));
        } else {
            ZoneHudV2.setMini(HazardType.RADIATION, null);
        }

        if (HudVisibility.isHidden() || !PANEL.isVisible() || ru.despitechernobyl.mc.client.hud.HudPreviewState.isActive()) {
            return;
        }
        drawCard(mc, lastReadout, PANEL.eased());
    }

    private static void drawCard(Minecraft mc, RadiationReadout r, double slide) {
        HudLayout.Frame hud = HudScreen.begin(mc);
        double shownX = hud.rightX() - ZoneHudV2.W;
        double x = (hud.width + 10.0) - ((hud.width + 10.0) - shownX) * slide;
        double y = StatusHud.hazardStackBottomY(hud) - ZoneHudV2.H;
        double fade = Math.min(1.0, slide * 1.6);

        GlStateManager.translate((float) x, (float) y, 0.0F);

        double fill = Math.max(0.0, Math.min(1.0, r.getGaugeSegments() / (double) RadiationReadout.GAUGE_SEGMENTS));
        ZoneHudV2.Data d = new ZoneHudV2.Data();
        d.title = I18n.format("ui.despitechernobyl.hud.rad_title");
        d.tier = ZoneHudV2.tierOf(r, fill);
        d.value = String.format(Locale.ROOT, "%.2f", r.getDisplayRate());
        d.unit = I18n.format("ui.despitechernobyl.rad.unit");
        d.fill = fill;
        d.icon = HudV3Draw.ICON_HAZARD_RAD;
        d.iconBrightness = r.flashBrightness(System.nanoTime() / 1.0e9);
        ZoneHudV2.drawCard(d, fade);

        HudScreen.end();
    }
}
