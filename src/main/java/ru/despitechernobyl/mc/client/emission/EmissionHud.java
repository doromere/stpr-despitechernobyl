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
import ru.despitechernobyl.core.emission.EmissionEvent;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.mc.client.hud.ZoneHudV2;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Надписи о выбросе (холст 1920 на 1080, стиль окон заражения: тёмная панель со срезанным углом, белый акцент, Inter, надписи как предложения).
 * Две части:
 * <ul>
 * <li>панель вверху по центру, крупная: что происходит, что делать, большой таймер и метка «в укрытии» или «на открытом месте»; в опасных
 * фазах слева красная полоса (мигает, пока игрок на открытом месте); после конца выброса несколько секунд «выброс закончился»;</li>
 * <li>крупное объявление по центру экрана на 5 секунд при каждой смене этапа (приближается, начинается, стадия, конец).</li>
 * </ul>
 * Все слова и числа приходят от сервера ({@link ClientEmissionState}), здесь только рисование.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionHud {

    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    private static final int W = 920;
    private static final int H = 200;
    private static final int TOP = 44;
    private static final int PAD = 44;
    private static final double END_SHOW_SECONDS = 8.0;
    private static final double END_FADE_SECONDS = 1.5;
    private static final double ANNOUNCE_SECONDS = 5.0;
    private static final int ANNOUNCE_Y = 330;

    private static final int C_TEXT = 0xFFF0F0F0;
    private static final int C_LABEL = 0xFF9A9A9A;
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
        ScaledResolution sr = new ScaledResolution(mc);
        double cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sr.getScaleFactor();
        double offX = (sr.getScaledWidth_double() - CANVAS_W * cs) / 2.0;
        double offY = (sr.getScaledHeight_double() - CANVAS_H * cs) / 2.0;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        drawPanel();
        drawAnnouncement();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static void drawPanel() {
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
        boolean covered = ClientEmissionState.isCovered();
        boolean exposed = showStatus && !covered;
        boolean dangerPhase = phase == EmissionPhase.WARNING_2 || phase == EmissionPhase.WAVE;
        double pulse = 0.65 + 0.35 * Math.sin(System.nanoTime() / 1.0e9 * 7.0);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) ((CANVAS_W - W) / 2.0), (float) TOP, 0.0F);
        ZoneHudV2.frame(W, H, 30, alpha);
        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        if (dangerPhase) { // красная полоса слева: мигает, пока игрок на открытом месте
            Gui.drawRect(0, 0, 10, H, withAlpha(C_DANGER, alpha * (exposed ? pulse : 0.55)));
        }
        // таймер справа, заголовок слева ужимается, чтобы не наезжать на таймер
        float timerSize = 92;
        float timerW = timer.isEmpty() ? 0.0F : bold.width(timer, timerSize, 0.0F);
        float leftMax = W - PAD * 2 - (timer.isEmpty() ? 0.0F : timerW + 30);
        float titleSize = fit(bold, title, 44, leftMax);
        float hintSize = fit(regular, hint, 28, leftMax);
        bold.draw(title, PAD, 24, titleSize, withAlpha(C_TEXT, alpha), 0.0F);
        regular.draw(hint, PAD, 24 + titleSize + 14, hintSize, withAlpha(exposed ? C_DANGER : C_LABEL, alpha), 0.0F);
        if (!timer.isEmpty()) {
            bold.draw(timer, W - PAD - timerW, 66, timerSize, withAlpha(exposed ? C_DANGER : C_TEXT, alpha), 0.0F);
            float lw = regular.width(timerLabel, 22, 1.5F);
            regular.draw(timerLabel, W - PAD - lw, 30, 22, withAlpha(C_LABEL, alpha), 1.5F);
        }
        if (showStatus) {
            String status = I18n.format(covered ? "ui.despitechernobyl.emission.status.covered" : "ui.despitechernobyl.emission.status.exposed");
            int color = covered ? C_OK : C_DANGER;
            Gui.drawRect(PAD, H - 62, PAD + 6, H - 24, withAlpha(color, alpha));
            regular.draw(status, PAD + 22, H - 63, 30, withAlpha(color, alpha), 0.0F);
        }
        GlStateManager.popMatrix();
    }

    /** Крупное объявление по центру экрана на несколько секунд при смене этапа: плавно появляется, держится, гаснет. */
    private static void drawAnnouncement() {
        double t = ClientEmissionState.secondsSinceAnnounce();
        if (t > ANNOUNCE_SECONDS) {
            return;
        }
        EmissionEvent.Type type = ClientEmissionState.getAnnounceType();
        String title;
        String hint;
        boolean danger = true;
        switch (type) {
            case WARNING_1:
                title = I18n.format("ui.despitechernobyl.emission.w1.title");
                hint = I18n.format("ui.despitechernobyl.emission.w1.hint");
                danger = false;
                break;
            case WARNING_2:
                title = I18n.format("ui.despitechernobyl.emission.w2.title");
                hint = I18n.format("ui.despitechernobyl.emission.w2.hint");
                break;
            case WAVE_START:
            case STAGE:
                title = I18n.format("ui.despitechernobyl.emission.wave.title", Math.max(1, ClientEmissionState.getAnnounceStage()));
                hint = I18n.format("ui.despitechernobyl.emission.w2.hint");
                break;
            default:
                title = I18n.format("ui.despitechernobyl.emission.end.title");
                hint = I18n.format("ui.despitechernobyl.emission.end.hint");
                danger = false;
                break;
        }
        double alpha = t < 0.35 ? t / 0.35 : (t > ANNOUNCE_SECONDS - 1.2 ? Math.max(0.0, (ANNOUNCE_SECONDS - t) / 1.2) : 1.0);
        // слегка «выезжает» сверху вниз в первые полсекунды
        double slide = t < 0.5 ? (1.0 - t / 0.5) * -24.0 : 0.0;
        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        float titleSize = fit(bold, title, 76, 1500);
        float hintSize = fit(regular, hint, 34, 1500);
        float tw = bold.width(title, titleSize, 0.0F);
        float hw = regular.width(hint, hintSize, 0.0F);
        int color = danger ? C_DANGER : C_TEXT;
        double y = ANNOUNCE_Y + slide;
        // тёмная подложка полосой, чтобы надпись читалась на любом небе
        int bandAlpha = (int) Math.round(alpha * 0x99);
        Gui.drawRect(0, (int) (y - 26), (int) CANVAS_W, (int) (y + titleSize + hintSize + 60), (bandAlpha << 24) | 0x05080F);
        Gui.drawRect(0, (int) (y - 26), (int) CANVAS_W, (int) (y - 23), withAlpha(color, alpha * 0.9));
        bold.draw(title, (float) ((CANVAS_W - tw) / 2.0), (float) y, titleSize, withAlpha(color, alpha), 0.0F);
        regular.draw(hint, (float) ((CANVAS_W - hw) / 2.0), (float) (y + titleSize + 16), hintSize, withAlpha(C_LABEL, alpha), 0.0F);
    }

    /** Размер шрифта не больше {@code size}, но так, чтобы текст влез в {@code maxWidth}. */
    private static float fit(UiFont font, String text, float size, float maxWidth) {
        float width = font.width(text, size, 0.0F);
        return width <= maxWidth || width <= 0.0F ? size : Math.max(14.0F, size * maxWidth / width);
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
