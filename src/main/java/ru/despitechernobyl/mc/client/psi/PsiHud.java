package ru.despitechernobyl.mc.client.psi;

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
import ru.despitechernobyl.mc.client.radiation.RadiationHud;
import ru.despitechernobyl.mc.client.toxic.ToxicHud;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.psi.PlayerPsi;
import ru.despitechernobyl.mc.radiation.RadiationZones;

/**
 * Карточка пси-излучения HUD v3 (art/ui/new_zaraz.png).
 * Выезжает справа над активными карточками радиации и химии; вне зоны сворачивается в мини-иконку с убывающей шкалой дозы.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class PsiHud {

    private static final SlidePanel PANEL = new SlidePanel(0.45, 4.0);
    private static final SlidePanel SQUARE = new SlidePanel(0.35, 0.10, 0.0);
    private static long lastNanos = -1L;
    private static RadiationReadout lastReadout;

    private PsiHud() {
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
        if (player == null || mc.world == null || !ModConfig.ui.showPsiHud) {
            PANEL.reset();
            SQUARE.reset();
            lastReadout = null;
            ZoneHudV2.setMini(HazardType.PSIONIC, null);
            return;
        }
        RadiationZones.Environment env = RadiationZones.environmentAt(mc.world, player.posX, player.posY, player.posZ, PlayerPsi.SETTINGS, HazardType.PSIONIC);
        double dose = ClientPsiState.getDose();
        PlayerInventory inv = ClientInventoryState.get();
        double rating = inv.protectionRating(HazardType.PSIONIC);
        boolean inZone = env != null;
        boolean contaminated = PlayerPsi.SETTINGS.isContaminated(dose);

        PANEL.update(dt, inZone);
        SQUARE.update(dt, !inZone && contaminated && PANEL.getProgress() < 0.25);

        lastReadout = RadiationReadout.compute(PlayerPsi.SETTINGS, inZone ? env.level : 0, inZone ? env.falloff : 0.0, dose, rating);

        if (SQUARE.isVisible()) {
            double doseShare = Math.max(0.0, Math.min(1.0, dose / PlayerPsi.SETTINGS.getMaxDose()));
            ZoneHudV2.setMini(HazardType.PSIONIC, new ZoneHudV2.MiniEntry(
                    HudV3Draw.ICON_HAZARD_PSI, doseShare, ZoneHudV2.tierFromDose(lastReadout), SQUARE.eased()));
        } else {
            ZoneHudV2.setMini(HazardType.PSIONIC, null);
        }

        if (HudVisibility.isHidden() || !PANEL.isVisible() || ru.despitechernobyl.mc.client.hud.HudPreviewState.isActive()) {
            return;
        }
        drawCard(mc, lastReadout, PANEL.eased());
    }

    private static void drawCard(Minecraft mc, RadiationReadout r, double slide) {
        HudLayout.Frame hud = HudScreen.begin(mc);
        double step = ZoneHudV2.H + ZoneHudV2.GAP;
        double shownX = hud.rightX() - ZoneHudV2.W;
        double x = (hud.width + 10.0) - ((hud.width + 10.0) - shownX) * slide;
        double below = (RadiationHud.getPanelProgress() + ToxicHud.getPanelProgress()) * step;
        double y = StatusHud.hazardStackBottomY(hud) - ZoneHudV2.H - below;
        double fade = Math.min(1.0, slide * 1.6);

        GlStateManager.translate((float) x, (float) y, 0.0F);

        double share = Math.max(0.0, Math.min(1.0, r.getDisplayRate() / RadiationReadout.DISPLAY_FACTOR / PlayerPsi.SETTINGS.maxRate()));
        ZoneHudV2.Data d = new ZoneHudV2.Data();
        d.title = I18n.format("ui.despitechernobyl.hud.psi_title");
        d.tier = ZoneHudV2.tierOf(r, share);
        d.value = String.valueOf(Math.round(share * 100.0));
        d.unit = "%";
        d.fill = share;
        d.icon = HudV3Draw.ICON_HAZARD_PSI;
        d.iconBrightness = r.flashBrightness(System.nanoTime() / 1.0e9);
        ZoneHudV2.drawCard(d, fade);

        HudScreen.end();
    }
}
