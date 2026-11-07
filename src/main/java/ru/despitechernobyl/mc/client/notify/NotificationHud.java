package ru.despitechernobyl.mc.client.notify;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ui.NotificationKind;
import ru.despitechernobyl.core.ui.NotificationQueue;
import ru.despitechernobyl.mc.client.ui.UiDraw;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Окно сообщений по макету автора (art/ui/notification-mockup-v1.png): слева большой белый блок со значком и подписью, справа панель
 * цвета остальных окон (как окна заражения и инвентарь) со срезанным правым верхним углом: шапка («Внимание · КПК») и время, крупный заголовок, текст, внизу шкала оставшегося времени.
 * Требования автора как у остальных окон: жёлтое сделано белым, шрифт Inter, надписи как предложения, всё выровнено по базовым линиям.
 * Окна встают стопкой слева (новые сверху, при появлении выезжают слева, при смене места плавно съезжают).
 * Размер задаётся настройкой {@code ui.notificationScale}. Правила времени и порядка в ядре ({@link NotificationQueue}).
 *
 * Все размеры внутри окна даны в единицах макета (ширина окна 864); при рисовании умножаются на масштаб.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class NotificationHud {

    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    /** Масштаб окна относительно макета при настройке 1.0: окно около 655 точек шириной на холсте 1920. */
    private static final double BASE_SCALE = 0.76;
    private static final double LEFT = 36.0;
    /** Верх стопки на холсте: ниже панели выброса (она занимает верх по центру). */
    private static final double TOP = 270.0;
    private static final double GAP = 14.0;

    // размеры макета
    private static final int W = 864;
    private static final int BLOCK_W = 192;
    private static final int CUT = 28;
    private static final int PAD = 36;
    private static final int TEXT_W = W - BLOCK_W - PAD * 2;
    private static final int HEADER_BASE = 44;
    private static final int TITLE_BASE = 100;
    private static final int TITLE_LINE = 50;
    private static final int BODY_GAP = 44;
    private static final int BODY_LINE = 34;
    private static final int BAR_GAP = 28;
    private static final int BAR_H = 6;
    private static final int BOTTOM = 24;
    private static final int MIN_H = 196;
    private static final int ICON = 96;
    private static final float HEADER_SIZE = 20;
    private static final float TITLE_SIZE = 46;
    private static final float BODY_SIZE = 24;
    private static final float LABEL_SIZE = 20;
    private static final int TITLE_LINES = 2;
    private static final int BODY_LINES = 3;

    // цвета те же, что у окон заражения, панели здоровья и инвентаря (ZoneHudV2, StatusHud, GuiCanvasScreen)
    private static final int C_ACCENT = 0xFFFFFFFF;
    private static final int C_ON_ACCENT = 0xFF111111;
    private static final int C_PANEL = 0xF0262626;
    private static final int C_EDGE = 0xFF2E2E2E;
    private static final int C_TIME = 0xFF767676;
    private static final int C_TITLE = 0xFFF0F0F0;
    private static final int C_BODY = 0xFFB4B4B4;
    private static final int C_BAR_BACK = 0xFF1B1B1B;

    private static final ResourceLocation TREFOIL = new ResourceLocation(Reference.MOD_ID, "textures/gui/radiation_trefoil.png");
    private static final Map<NotificationKind, ResourceLocation> ICONS = new HashMap<>();
    /** Где окно стоит на самом деле (плавно догоняет своё место в стопке), по номеру уведомления. */
    private static final Map<Long, Double> SHOWN_Y = new HashMap<>();

    static {
        for (NotificationKind kind : NotificationKind.values()) {
            ICONS.put(kind, kind == NotificationKind.DANGER ? TREFOIL
                    : new ResourceLocation(Reference.MOD_ID, "textures/gui/notify/" + kind.name().toLowerCase() + ".png"));
        }
    }

    private static long lastNanos = -1L;

    private NotificationHud() {
    }

    /** Размер окна по настройке (во сколько раз макет уменьшен на холсте). */
    private static double scale() {
        return BASE_SCALE * ModConfig.ui.notificationScale;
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
        NotificationQueue queue = ClientNotifications.queue();
        if (mc.player == null || mc.world == null) {
            queue.clear();
            SHOWN_Y.clear();
            return;
        }
        if (!mc.isGamePaused()) {
            queue.update(dt);
        }
        if (queue.isEmpty() || HudVisibility.isHidden() || !ModConfig.ui.showNotifications) {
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

        double s = scale();
        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        double y = TOP;
        List<Long> alive = new ArrayList<>();
        for (NotificationQueue.Entry e : queue.entries()) {
            Layout lay = layout(e, bold, regular);
            double target = y;
            Double shown = SHOWN_Y.get(e.getId());
            double current = shown == null ? target : shown + (target - shown) * (1.0 - Math.exp(-dt / 0.12));
            SHOWN_Y.put(e.getId(), current);
            alive.add(e.getId());
            double alpha = e.alpha();
            if (alpha > 0.002) {
                GlStateManager.pushMatrix();
                GlStateManager.translate((float) (LEFT - e.slideIn() * 70.0), (float) current, 0.0F);
                GlStateManager.scale((float) s, (float) s, 1.0F);
                draw(e, lay, bold, regular, alpha);
                GlStateManager.popMatrix();
            }
            y += lay.height * s + GAP;
        }
        SHOWN_Y.keySet().retainAll(alive);

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** Строки и высота окна в единицах макета. */
    private static final class Layout {
        List<String> title;
        List<String> body;
        int height;
        int titleBase;
        int bodyBase;
        int barY;
    }

    private static Layout layout(NotificationQueue.Entry e, UiFont bold, UiFont regular) {
        Layout l = new Layout();
        l.title = wrap(bold, e.getTitle(), TITLE_SIZE, TEXT_W, TITLE_LINES);
        l.body = wrap(regular, e.getBody(), BODY_SIZE, TEXT_W, BODY_LINES);
        l.titleBase = TITLE_BASE;
        int lastTitle = TITLE_BASE + TITLE_LINE * Math.max(0, l.title.size() - 1);
        l.bodyBase = lastTitle + BODY_GAP;
        int last = l.body.isEmpty() ? lastTitle : l.bodyBase + BODY_LINE * (l.body.size() - 1);
        l.barY = last + BAR_GAP;
        l.height = Math.max(MIN_H, l.barY + BAR_H + BOTTOM);
        if (l.height == MIN_H) { // у короткого окна шкала прижата к низу, как у длинного
            l.barY = MIN_H - BOTTOM - BAR_H;
        }
        return l;
    }

    /** Разбивка на строки по словам; лишнее обрезается многоточием. */
    static List<String> wrap(UiFont font, String text, float size, float maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return lines;
        }
        String[] words = text.trim().split("\\s+");
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (font.width(candidate, size, 0.0F) <= maxWidth || line.length() == 0) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            lines.add(line.toString());
            line.setLength(0);
            line.append(word);
            if (lines.size() == maxLines) {
                break;
            }
        }
        if (lines.size() < maxLines && line.length() > 0) {
            lines.add(line.toString());
        } else if (lines.size() == maxLines && line.length() > 0) {
            // текст не поместился: последняя строка заканчивается многоточием
            String last = lines.get(maxLines - 1);
            while (last.length() > 1 && font.width(last + "…", size, 0.0F) > maxWidth) {
                last = last.substring(0, last.length() - 1);
            }
            lines.set(maxLines - 1, last + "…");
        }
        // слишком длинное слово без пробелов: режем по ширине
        for (int i = 0; i < lines.size(); i++) {
            String s = lines.get(i);
            if (font.width(s, size, 0.0F) > maxWidth) {
                while (s.length() > 1 && font.width(s + "…", size, 0.0F) > maxWidth) {
                    s = s.substring(0, s.length() - 1);
                }
                lines.set(i, s + "…");
            }
        }
        return lines;
    }

    private static int withAlpha(int argb, double alpha) {
        int a = (int) Math.round((argb >>> 24) * Math.max(0.0, Math.min(1.0, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Текст так, чтобы базовая линия (низ букв и цифр) стояла на {@code baseline}. */
    private static void text(UiFont font, String text, float x, float baseline, float size, int color, float spacing) {
        font.draw(text, x, baseline - font.baselineOffset(size), size, color, spacing);
    }

    private static void draw(NotificationQueue.Entry e, Layout l, UiFont bold, UiFont regular, double alpha) {
        int h = l.height;
        // корпус: рамка и тёмная панель со срезанным правым верхним углом
        UiDraw.polygon(withAlpha(C_EDGE, alpha), 0, 0, W - CUT, 0, W, CUT, W, h, 0, h);
        UiDraw.polygon(withAlpha(C_PANEL, alpha), 0, 2, W - CUT - 1, 2, W - 2, CUT + 1, W - 2, h - 2, 0, h - 2);
        // белый блок слева на всю высоту
        Gui.drawRect(0, 0, BLOCK_W, h, withAlpha(C_ACCENT, alpha));
        // белая диагональ на срезе
        UiDraw.line(W - CUT - 1, 1, W - 1, CUT + 1, 3.0F, withAlpha(C_ACCENT, alpha));

        // значок и подпись под ним, по центру блока
        double iconCy = h * 0.43;
        drawIcon(e.getKind(), (BLOCK_W - ICON) / 2, (int) Math.round(iconCy - ICON / 2.0), alpha);
        String label = e.getLabel();
        float lw = bold.width(label, LABEL_SIZE, 4.0F);
        text(bold, label, (BLOCK_W - lw) / 2.0F, (float) (h * 0.43 + ICON / 2.0 + 44), LABEL_SIZE, withAlpha(C_ON_ACCENT, alpha), 4.0F);

        // шапка слева, время справа, на одной базовой линии
        float x0 = BLOCK_W + PAD;
        text(bold, e.getHeader(), x0, HEADER_BASE, HEADER_SIZE, withAlpha(C_ACCENT, alpha), 3.0F);
        String time = e.getTime();
        if (!time.isEmpty()) {
            float tw = regular.width(time, HEADER_SIZE + 2, 2.0F);
            text(regular, time, W - PAD - tw, HEADER_BASE, HEADER_SIZE + 2, withAlpha(C_TIME, alpha), 2.0F);
        }
        for (int i = 0; i < l.title.size(); i++) {
            text(bold, l.title.get(i), x0, l.titleBase + TITLE_LINE * i, TITLE_SIZE, withAlpha(C_TITLE, alpha), 0.0F);
        }
        for (int i = 0; i < l.body.size(); i++) {
            text(regular, l.body.get(i), x0, l.bodyBase + BODY_LINE * i, BODY_SIZE, withAlpha(C_BODY, alpha), 0.0F);
        }
        // шкала оставшегося времени: фон и белая заливка слева направо, убывает вправо-влево
        int barX0 = BLOCK_W + PAD;
        int barX1 = W - PAD;
        Gui.drawRect(barX0, l.barY, barX1, l.barY + BAR_H, withAlpha(C_BAR_BACK, alpha));
        int fill = (int) Math.round((barX1 - barX0) * e.remaining());
        if (fill > 0) {
            Gui.drawRect(barX0, l.barY, barX0 + fill, l.barY + BAR_H, withAlpha(C_ACCENT, alpha));
        }
    }

    /** Значок: тёмный силуэт на белом блоке (значки белые на прозрачном, цвет задаётся здесь). */
    private static void drawIcon(NotificationKind kind, int x, int y, double alpha) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(ICONS.get(kind));
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.color(0.067F, 0.067F, 0.067F, (float) alpha);
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, ICON, ICON, ICON, ICON);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
