package ru.despitechernobyl.mc.client.hud;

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
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.ui.TrailBar;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.stamina.ClientStaminaState;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Панель состояния внизу справа (или слева, настройка ui.statusHudSide) по макету автора (art/ui/hud-status-mockup-v1.png): здоровье, выносливость,
 * значки еды, воды и веса, слот калибра и патроны. Координаты в пикселях макета (680 на 232), дальше масштаб из настроек.
 * Вместо неё ванильные сердечки, еда и броня не рисуются (настройка ui.showStatusHud). Слева чат поднимается над панелью.
 *
 * Что здесь настоящее: здоровье, выносливость (запас и запрет бега, `mc/stamina`), значки потребностей: еда при голоде и вес при перегрузе.
 * Значки потребностей появляются только когда потребность возникла и плавно выезжают слева направо.
 * Пока заглушки: вода (значок появится вместе с жаждой, самой жажды в игре нет), калибр и патроны (оружия нет).
 * Шкалы показывают значения плавно: здоровье растёт по 5% раз в полсекунды, но шкала идёт к нему без рывков.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class StatusHud {

    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    private static final int PANEL_W = 680;
    private static final int PANEL_H = 232;
    private static final int MARGIN = 24;

    private static final int C_BG = 0xFF1F1F1F;
    private static final int C_EDGE = 0xFF3C3C3C;
    private static final int C_BRACKET = 0xFFA8A8A8;
    private static final int C_HEALTH = 0xFFA8382C;
    private static final int C_HEALTH_TRAIL = 0xFF5A2A24;
    private static final int C_STAMINA = 0xFF3A6F9F;
    private static final int C_STAMINA_TIRED = 0xFF9A6A2E; // выдохся: бежать нельзя
    private static final int C_LOCKED = 0xFF262626; // часть запаса, закрытая болезнью
    private static final int C_SEG_OFF = 0xFF2F2F2F;
    private static final int C_TEXT = 0xFFEDEDED;
    private static final int C_LABEL = 0xFF7A7A7A;
    private static final int C_BOX_FILL = 0xFF2A2A2A;
    private static final int C_BOX_ON = 0xFF8A8A8A;
    private static final int C_ICON_ON = 0xFFE6E6E6;
    private static final int C_ICON_WARN = 0xFFD2503F;
    private static final int C_BOX_WARN = 0xFFA8382C;

    private static final int BAR_X = 78;
    private static final int BAR_W = 487;
    private static final int SEGMENTS = 10;
    private static final int HUNGRY_FOOD_LEVEL = 6; // 3 «окорочка» из 10: значок еды появляется (бег тоже запрещён)
    private static final int STARVING_FOOD_LEVEL = 2; // совсем плохо: значок краснеет
    private static final int NEEDS = 3; // еда, вода, вес
    private static final double NEED_FADE_PER_SECOND = 4.0;

    private static final String DIR = "textures/gui/hud/";
    private static final ResourceLocation CROSS = icon("cross");
    private static final ResourceLocation BOLT = icon("bolt");
    private static final ResourceLocation FOOD = icon("food");
    private static final ResourceLocation DROP = icon("drop");
    private static final ResourceLocation WEIGHT = icon("weight");
    private static final ResourceLocation AMMO = icon("ammo");

    private static final TrailBar HEALTH_BAR = new TrailBar();
    private static final TrailBar STAMINA_BAR = new TrailBar();
    private static final double[] NEED_FADE = new double[NEEDS];
    private static long lastNanos = -1;

    private StatusHud() {
    }

    private static ResourceLocation icon(String name) {
        return new ResourceLocation(Reference.MOD_ID, DIR + name + ".png");
    }

    /** Панель в правом нижнем углу (по умолчанию) или в левом: настройка ui.statusHudSide. */
    private static boolean onRight() {
        return !"left".equalsIgnoreCase(ModConfig.ui.statusHudSide);
    }

    private static boolean enabled(Minecraft mc) {
        return ModConfig.ui.showStatusHud && mc.player != null && mc.world != null && !mc.player.isSpectator();
    }

    /** Прячем ванильные сердечки, еду и броню и поднимаем чат над панелью. */
    @SubscribeEvent
    public static void onPre(RenderGameOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!enabled(mc)) {
            return;
        }
        switch (event.getType()) {
            case HEALTH:
            case FOOD:
            case ARMOR:
            case HEALTHMOUNT:
                event.setCanceled(true);
                break;
            case CHAT:
                if (!onRight() && event instanceof RenderGameOverlayEvent.Chat) { // чат слева, поднимаем его только если панель тоже слева
                    ScaledResolution sr = new ScaledResolution(mc);
                    double cs = canvasScale(mc, sr);
                    double lift = (PANEL_H * ModConfig.ui.statusHudScale + MARGIN) * cs;
                    RenderGameOverlayEvent.Chat chat = (RenderGameOverlayEvent.Chat) event;
                    chat.setPosY(chat.getPosY() - (int) Math.round(lift));
                }
                break;
            default:
                break;
        }
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        if (!enabled(mc)) {
            HEALTH_BAR.reset();
            STAMINA_BAR.reset();
            return;
        }
        EntityPlayerSP player = mc.player;
        float max = Math.max(1.0F, player.getMaxHealth());
        double healthShare = Math.max(0.0, Math.min(1.0, player.getHealth() / max));
        float capacity = ClientStaminaState.getCapacity();
        double staminaShare = Math.max(0.0, Math.min(1.0, ClientStaminaState.getValue() / capacity));
        // потребности: 0 нет, 1 есть, 2 острая (значок краснеет)
        int food = player.getFoodStats().getFoodLevel();
        int[] need = new int[NEEDS];
        need[0] = food <= STARVING_FOOD_LEVEL ? 2 : (food <= HUNGRY_FOOD_LEVEL ? 1 : 0);
        need[1] = 0; // жажды в игре ещё нет
        Encumbrance.Level load = ClientInventoryState.get().encumbrance().getLevel();
        need[2] = load == Encumbrance.Level.IMMOBILE ? 2 : (load == Encumbrance.Level.HEAVY ? 1 : 0);
        if (!mc.isGamePaused()) {
            HEALTH_BAR.update(dt, healthShare);
            STAMINA_BAR.update(dt, staminaShare);
            for (int i = 0; i < NEEDS; i++) {
                double goal = need[i] > 0 ? 1.0 : 0.0;
                NEED_FADE[i] += Math.max(-NEED_FADE_PER_SECOND * dt, Math.min(NEED_FADE_PER_SECOND * dt, goal - NEED_FADE[i]));
            }
        }
        if (mc.gameSettings.hideGUI) {
            return;
        }
        int health = (int) Math.ceil(healthShare * 100.0 - 1.0e-9);
        int stamina = (int) Math.round(ClientStaminaState.getValue() / capacity * 100.0);
        double lockedFrom = Math.max(0.0, Math.min(1.0, ClientStaminaState.getMax() / capacity));
        draw(mc, health, stamina, lockedFrom, ClientStaminaState.isExhausted(), need);
    }

    private static double canvasScale(Minecraft mc, ScaledResolution sr) {
        return Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sr.getScaleFactor();
    }

    private static void draw(Minecraft mc, int health, int stamina, double lockedFrom, boolean tired, int[] need) {
        ScaledResolution sr = new ScaledResolution(mc);
        double cs = canvasScale(mc, sr);
        double offX = (sr.getScaledWidth_double() - CANVAS_W * cs) / 2.0;
        double offY = (sr.getScaledHeight_double() - CANVAS_H * cs) / 2.0;
        double scale = ModConfig.ui.statusHudScale;

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        double panelX = onRight() ? CANVAS_W - MARGIN - PANEL_W * scale : MARGIN;
        GlStateManager.translate((float) panelX, (float) (CANVAS_H - MARGIN - PANEL_H * scale), 0.0F);
        GlStateManager.scale((float) scale, (float) scale, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();

        Gui.drawRect(0, 0, PANEL_W, PANEL_H, C_EDGE);
        Gui.drawRect(2, 2, PANEL_W - 2, PANEL_H - 2, C_BG);
        brackets();

        UiFont regular = UiFont.regular();
        // здоровье и выносливость: значок, 10 делений, число справа (все по одной линии)
        drawIcon(CROSS, 34, 34, 24, 24, C_HEALTH);
        drawBar(45.5F, HEALTH_BAR.getValue(), HEALTH_BAR.getTrail(), 1.0, C_HEALTH, C_HEALTH_TRAIL);
        number(regular, String.valueOf(health), 45.5F);
        int staminaColor = tired ? C_STAMINA_TIRED : C_STAMINA;
        drawIcon(BOLT, 36, 87, 18, 21, staminaColor);
        drawBar(97.5F, STAMINA_BAR.getValue(), STAMINA_BAR.getValue(), lockedFrom, staminaColor, staminaColor);
        number(regular, String.valueOf(stamina), 97.5F);

        Gui.drawRect(34, 138, 646, 140, 0xFF333333);

        // значки потребностей: только те, что возникли; ряд слева направо без пропусков
        ResourceLocation[] icons = {FOOD, DROP, WEIGHT};
        int slot = 0;
        for (int i = 0; i < NEEDS; i++) {
            if (NEED_FADE[i] > 0.01) {
                statusBox(34 + 64 * slot, icons[i], need[i] >= 2, NEED_FADE[i]);
                slot++;
            }
        }

        // слот калибра и патроны (пока заглушки, как в макете)
        Gui.drawRect(404, 166, 496, 206, 0xFF474747);
        Gui.drawRect(406, 168, 494, 204, C_BG);
        regular.drawMiddle(I18n.format("ui.despitechernobyl.hud.ammo_type").toUpperCase(java.util.Locale.ROOT), 450, 186, 19, 0xFF8C8C8C, 4.0F);
        drawIcon(AMMO, 512, 168, 36, 36, C_BOX_ON);
        regular.drawMiddle("0", 563, 186, 38, C_TEXT, 0.0F);
        String total = "/ 30";
        float totalW = regular.width(total, 21, 1.0F);
        regular.drawMiddle(total, 645 - totalW / 2.0F, 192, 21, C_LABEL, 1.0F);

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** Угловые скобки: верхний левый и нижний правый углы, как в макете. */
    private static void brackets() {
        int n = 10;
        Gui.drawRect(0, 0, n, 2, C_BRACKET);
        Gui.drawRect(0, 0, 2, n, C_BRACKET);
        Gui.drawRect(PANEL_W - n, PANEL_H - 2, PANEL_W, PANEL_H, C_BRACKET);
        Gui.drawRect(PANEL_W - 2, PANEL_H - n, PANEL_W, PANEL_H, C_BRACKET);
    }

    /** Число справа от шкалы; цифры по центру линии шкалы (в макете они чуть выше, выровнено по центру). */
    private static void number(UiFont font, String text, float yMiddle) {
        float size = 29;
        font.drawMiddle(text, 645 - font.width(text, size, 0.0F) / 2.0F, yMiddle, size, C_TEXT, 0.0F);
    }

    /**
     * Шкала из 10 делений высотой 16 вокруг линии {@code yMiddle}. Заполнение непрерывное (78% закрашивает 7 делений и 0.8 следующего),
     * тёмный «след потери» дальше заполнения, зазоры между делениями рисуются поверх.
     */
    private static void drawBar(float yMiddle, double fill, double trail, double lockedFrom, int color, int trailColor) {
        int y0 = Math.round(yMiddle - 8);
        int y1 = y0 + 16;
        int fillX = BAR_X + (int) Math.round(BAR_W * Math.max(0.0, Math.min(1.0, fill)));
        int trailX = BAR_X + (int) Math.round(BAR_W * Math.max(0.0, Math.min(1.0, trail)));
        Gui.drawRect(BAR_X, y0, BAR_X + BAR_W, y1, C_SEG_OFF);
        if (lockedFrom < 1.0) {
            Gui.drawRect(BAR_X + (int) Math.round(BAR_W * lockedFrom), y0, BAR_X + BAR_W, y1, C_LOCKED);
        }
        if (trailX > fillX) {
            Gui.drawRect(fillX, y0, trailX, y1, trailColor);
        }
        if (fillX > BAR_X) {
            Gui.drawRect(BAR_X, y0, fillX, y1, color);
        }
        double pitch = BAR_W / (double) SEGMENTS;
        for (int i = 1; i < SEGMENTS; i++) {
            int gx = BAR_X + (int) Math.round(i * pitch) - 1;
            Gui.drawRect(gx, y0, gx + 2, y1, C_BG);
        }
    }

    private static int withAlpha(int argb, double alpha) {
        int a = (int) Math.round((argb >>> 24) * Math.max(0.0, Math.min(1.0, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Рамка потребности: светлая, а при острой нужде красная; {@code alpha} плавное появление. */
    private static void statusBox(int x, ResourceLocation icon, boolean severe, double alpha) {
        int edge = severe ? C_BOX_WARN : C_BOX_ON;
        int tint = severe ? C_ICON_WARN : C_ICON_ON;
        Gui.drawRect(x, 160, x + 52, 212, withAlpha(edge, alpha));
        Gui.drawRect(x + 2, 162, x + 50, 210, withAlpha(C_BOX_FILL, alpha));
        drawIcon(icon, x + 11, 171, 30, 30, withAlpha(tint, alpha));
    }

    private static void drawIcon(ResourceLocation texture, int x, int y, int w, int h, int argb) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.color((argb >> 16 & 255) / 255.0F, (argb >> 8 & 255) / 255.0F, (argb & 255) / 255.0F, (argb >>> 24 & 255) / 255.0F);
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, w, h, w, h);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
