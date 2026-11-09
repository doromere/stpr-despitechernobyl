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
import ru.despitechernobyl.mc.client.ui.UiDraw;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.client.ui.UiText;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Панель состояния внизу справа (или слева, настройка ui.statusHudSide) по макету автора (art/ui/hud-status-mockup-v2.png): здоровье, выносливость,
 * значки еды, воды и веса, слот калибра и патроны. Координаты в пикселях макета (680 на 256, макет 340 на 128 в двойном размере), дальше масштаб из настроек.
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
    private static final int PANEL_H = 256;
    private static final int MARGIN = 24;

    private static final int C_BG = 0xF0262626;
    private static final int C_EDGE = 0xFF2E2E2E;
    private static final int C_ACCENT = 0xFFFFFFFF;
    private static final int C_HEALTH = 0xFFC43B2D;
    private static final int C_HEALTH_TRAIL = 0xFF7A2E27;
    private static final int C_STAMINA = 0xFF3B7DB8;
    private static final int C_STAMINA_TIRED = 0xFFB57A2E; // выдохся: бежать нельзя
    private static final int C_LOCKED = 0xFF141414; // часть запаса, закрытая болезнью
    private static final int C_SEG_OFF = 0xFF1C1C1C;
    private static final int C_TEXT = 0xFFF0F0F0;
    private static final int C_LABEL = 0xFF5E5E5E;
    private static final int C_ICON_DARK = 0xFF1A1A1A;
    private static final int C_NEED_SEVERE = 0xFFC43B2D;

    private static final int BAR_X = 78;
    private static final int SEGMENTS = 20; // деления по 20 пикселей с зазором 4, каждое 5% (макет v2 показывает 21, но три цифры «100» не помещаются)
    private static final int SEG_W = 20;
    private static final int SEG_PITCH = 24;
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
        if (HudVisibility.isHidden()) {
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

        // рамка: кромка, заливка, белая полоса слева сверху и скошенный правый верхний угол с белой диагональю (макет v2)
        int cut = 28;
        UiDraw.polygon(C_EDGE, 0, 0, PANEL_W - cut, 0, PANEL_W, cut, PANEL_W, PANEL_H, 0, PANEL_H);
        UiDraw.polygon(C_BG, 2, 2, PANEL_W - cut - 1, 2, PANEL_W - 2, cut + 1, PANEL_W - 2, PANEL_H - 2, 2, PANEL_H - 2);
        Gui.drawRect(2, 2, 74, 6, C_ACCENT);
        UiDraw.line(PANEL_W - cut, 0, PANEL_W, cut, 3.0F, C_ACCENT);

        UiFont bold = UiFont.bold();
        // здоровье и выносливость: значок, 21 деление, число справа (макет v2)
        drawIcon(CROSS, 32, 34, 24, 24, C_HEALTH);
        drawBar(34, 24, HEALTH_BAR.getValue(), HEALTH_BAR.getTrail(), 1.0, C_HEALTH, C_HEALTH_TRAIL);
        number(bold, String.valueOf(health), 58);
        int staminaColor = tired ? C_STAMINA_TIRED : C_STAMINA;
        drawIcon(BOLT, 34, 90, 18, 22, staminaColor);
        drawBar(92, 20, STAMINA_BAR.getValue(), STAMINA_BAR.getValue(), lockedFrom, staminaColor, staminaColor);
        number(bold, String.valueOf(stamina), 114);

        Gui.drawRect(32, 143, 646, 145, 0xFF323232);

        // значки потребностей: только те, что возникли; ряд слева направо без пропусков
        ResourceLocation[] icons = {FOOD, DROP, WEIGHT};
        int slot = 0;
        for (int i = 0; i < NEEDS; i++) {
            if (NEED_FADE[i] > 0.01) {
                needTile(32 + 72 * slot, icons[i], need[i] >= 2, NEED_FADE[i]);
                slot++;
            }
        }

        // слот калибра и патроны (патроны из оружия в руках; калибр пока заглушка)
        Gui.drawRect(438, 176, 530, 214, 0xFF383838);
        Gui.drawRect(440, 178, 528, 212, 0xFF202020);
        String ammoType = UiText.sentenceCase(I18n.format("ui.despitechernobyl.hud.ammo_type"));
        bold.drawMiddle(ammoType, 484, 195, 18, 0xFF9A9A9A, 1.5F);
        ru.despitechernobyl.mc.client.weapon.WeaponHandler.Instance weapon = ru.despitechernobyl.mc.client.weapon.WeaponHandler.drawn();
        int ammoNow = weapon == null ? 0 : weapon.animator.getAmmo();
        int ammoMax = weapon == null ? 30 : weapon.animator.getCapacity();
        text(bold, String.valueOf(ammoNow), 556, 220, 66, ammoNow == 0 ? 0xFFC64A3C : C_TEXT, 0.0F);
        String total = "/ " + ammoMax;
        UiFont regular = UiFont.regular();
        text(regular, total, 646 - regular.width(total, 24, 1.0F), 220, 24, C_LABEL, 1.0F);

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** Число справа от шкалы (прижато к правому краю 646), базовая линия на {@code baseline}. */
    private static void number(UiFont font, String text, float baseline) {
        float size = 32;
        text(font, text, 646 - font.width(text, size, 0.0F), baseline, size, C_TEXT, 0.0F);
    }

    private static void text(UiFont font, String text, float x, float baseline, float size, int color, float spacing) {
        font.draw(text, x, baseline - font.baselineOffset(size), size, color, spacing);
    }

    /**
     * Шкала из 20 квадратных делений (20 на 4 пикселя зазора) высотой {@code h}, верх {@code y0}. Заполнение непрерывное (78% закрашивает 16 делений
     * и часть семнадцатого), «след потери» дальше заполнения штрихуется, закрытая болезнью часть запаса темнее.
     */
    private static void drawBar(int y0, int h, double fill, double trail, double lockedFrom, int color, int trailColor) {
        int y1 = y0 + h;
        double f = Math.max(0.0, Math.min(1.0, fill)) * SEGMENTS;
        double t = Math.max(0.0, Math.min(1.0, trail)) * SEGMENTS;
        for (int i = 0; i < SEGMENTS; i++) {
            int sx = BAR_X + i * SEG_PITCH;
            boolean locked = i >= Math.round(lockedFrom * SEGMENTS) && lockedFrom < 1.0;
            Gui.drawRect(sx, y0, sx + SEG_W, y1, locked ? C_LOCKED : C_SEG_OFF);
            double own = Math.max(0.0, Math.min(1.0, f - i));
            double ownTrail = Math.max(0.0, Math.min(1.0, t - i));
            int fx = sx + (int) Math.round(SEG_W * own);
            int tx = sx + (int) Math.round(SEG_W * ownTrail);
            if (tx - fx >= 4) {
                UiDraw.hatch(fx, y0, tx, y1, 8, 4, 0xFF2B1B19, trailColor);
            } else if (tx > fx) {
                Gui.drawRect(fx, y0, tx, y1, trailColor);
            }
            if (fx > sx) {
                Gui.drawRect(sx, y0, fx, y1, color);
            }
        }
    }

    private static int withAlpha(int argb, double alpha) {
        int a = (int) Math.round((argb >>> 24) * Math.max(0.0, Math.min(1.0, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Плитка потребности 60 на 60 со срезанным правым нижним углом: белая с тёмным значком, при острой нужде красная со светлым; {@code alpha} плавное появление. */
    private static void needTile(int x, ResourceLocation icon, boolean severe, double alpha) {
        int fill = withAlpha(severe ? C_NEED_SEVERE : C_ACCENT, alpha);
        UiDraw.polygon(fill, x, 166, x + 60, 166, x + 60, 210, x + 44, 226, x, 226);
        drawIcon(icon, x + 12, 178, 36, 36, withAlpha(severe ? 0xFFF4F4F4 : C_ICON_DARK, alpha));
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
