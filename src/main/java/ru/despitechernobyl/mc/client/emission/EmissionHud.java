package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.mc.client.hud.ZoneHudV2;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Надпись о выбросе вверху по центру (холст 1920 на 1080, стиль окон заражения: тёмная панель со срезанным углом, белый акцент, Inter):
 * что происходит (приближается выброс, выброс начинается, стадия волны), что делать, таймер и значок «в укрытии» или «на открытом месте».
 * После конца выброса на несколько секунд показывает «выброс закончился». Все слова и числа приходят от сервера
 * ({@link ClientEmissionState}), здесь только рисование.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionHud {

    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    private static final int W = 640;
    private static final int H = 150;
    private static final int TOP = 36;
    private static final double END_SHOW_SECONDS = 7.0;
    private static final double END_FADE_SECONDS = 1.5;

    private static final int C_TEXT = 0xFFF0F0F0;
    private static final int C_LABEL = 0xFF8A8A8A;
    private static final int C_DANGER = 0xFFE8604C;
    private static final int C_OK = 0xFFEDEDED;

    private EmissionHud() {
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            ClientEmissionState.reset();
            return;
        }
        if (!ModConfig.ui.showEmissionHud || mc.gameSettings.hideGUI) {
            return;
        }
        EmissionPhase phase = ClientEmissionState.getPhase();
        String title;
        String hint;
        String timerLabel = "";
        String timer = "";
        boolean showStatus = false;
        double alpha;
        if (phase == EmissionPhase.CALM) {
            double since = ClientEmissionState.secondsSinceEnd();
            if (since > END_SHOW_SECONDS) {
                return;
            }
            title = I18n.format("ui.despitechernobyl.emission.end.title");
            hint = I18n.format("ui.despitechernobyl.emission.end.hint");
            alpha = since > END_SHOW_SECONDS - END_FADE_SECONDS ? Math.max(0.0, (END_SHOW_SECONDS - since) / END_FADE_SECONDS) : Math.min(1.0, since / 0.4 + 0.2);
        } else {
            alpha = Math.min(1.0, ClientEmissionState.phaseAge() / 0.4 + 0.1);
            timer = clock(ClientEmissionState.secondsLeft());
            if (phase == EmissionPhase.WARNING_1) {
                title = I18n.format("ui.despitechernobyl.emission.w1.title");
                hint = I18n.format("ui.despitechernobyl.emission.w1.hint");
                timerLabel = I18n.format("ui.despitechernobyl.emission.w1.timer");
            } else if (phase == EmissionPhase.WARNING_2) {
                title = I18n.format("ui.despitechernobyl.emission.w2.title");
                hint = I18n.format("ui.despitechernobyl.emission.w2.hint");
                timerLabel = I18n.format("ui.despitechernobyl.emission.w2.timer");
                showStatus = true;
            } else {
                title = I18n.format("ui.despitechernobyl.emission.wave.title", ClientEmissionState.getStage());
                hint = I18n.format(ClientEmissionState.isCovered() ? "ui.despitechernobyl.emission.wave.covered" : "ui.despitechernobyl.emission.wave.exposed");
                timerLabel = I18n.format("ui.despitechernobyl.emission.wave.timer");
                showStatus = true;
            }
        }
        draw(mc, title, hint, timerLabel, timer, showStatus, alpha);
    }

    private static void draw(Minecraft mc, String title, String hint, String timerLabel, String timer, boolean showStatus, double alpha) {
        ScaledResolution sr = new ScaledResolution(mc);
        double cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sr.getScaleFactor();
        double offX = (sr.getScaledWidth_double() - CANVAS_W * cs) / 2.0;
        double offY = (sr.getScaledHeight_double() - CANVAS_H * cs) / 2.0;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        GlStateManager.translate((float) ((CANVAS_W - W) / 2.0), (float) TOP, 0.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        ZoneHudV2.frame(W, H, 22, alpha);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        boolean exposed = showStatus && !ClientEmissionState.isCovered();
        boolean danger = exposed || ClientEmissionState.getPhase() == EmissionPhase.WARNING_2 || ClientEmissionState.getPhase() == EmissionPhase.WAVE;
        float titleSize = 32;
        bold.draw(title, 36, 22, titleSize, withAlpha(C_TEXT, alpha), 0.0F);
        regular.draw(hint, 36, 22 + titleSize + 12, 21, withAlpha(exposed ? C_DANGER : C_LABEL, alpha), 0.0F);
        if (!timer.isEmpty()) {
            float tw = bold.width(timer, 56, 0.0F);
            bold.draw(timer, W - 36 - tw, 52, 56, withAlpha(danger && exposed ? C_DANGER : C_TEXT, alpha), 0.0F);
            float lw = regular.width(timerLabel, 18, 1.5F);
            regular.draw(timerLabel, W - 36 - lw, 26, 18, withAlpha(C_LABEL, alpha), 1.5F);
        }
        if (showStatus) {
            String status = I18n.format(ClientEmissionState.isCovered() ? "ui.despitechernobyl.emission.status.covered" : "ui.despitechernobyl.emission.status.exposed");
            int color = ClientEmissionState.isCovered() ? C_OK : C_DANGER;
            // метка слева внизу: цветная полоска и слово
            Gui.drawRect(36, H - 40, 40, H - 18, withAlpha(color, alpha));
            regular.draw(status, 52, H - 41, 22, withAlpha(color, alpha), 0.0F);
        }
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static String clock(double seconds) {
        int total = (int) Math.ceil(Math.max(0.0, seconds) - 1.0e-9);
        return (total / 60) + ":" + (total % 60 < 10 ? "0" : "") + (total % 60);
    }

    private static int withAlpha(int argb, double alpha) {
        int a = (int) Math.round((argb >>> 24) * Math.max(0.0, Math.min(1.0, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
