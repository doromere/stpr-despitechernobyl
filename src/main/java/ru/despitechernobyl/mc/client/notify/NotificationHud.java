package ru.despitechernobyl.mc.client.notify;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.core.ui.NotificationKind;
import ru.despitechernobyl.core.ui.NotificationQueue;
import ru.despitechernobyl.mc.client.hud.HudScreen;
import ru.despitechernobyl.mc.client.hud.HudV3Draw;
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.mc.client.hud.QuickSlotsHud;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Уведомления HUD v3 по макету автора (art/ui/new_uved.png + new_VIEW.png, 1920x1080):
 * - Стоят в левом нижнем углу прямо над панелью быстрого доступа (x=48..360, растут снизу вверх от y1=956).
 * - Компактная графитовая карточка 312 px со скосами, цветной левой полоской, иконкой, заголовком заглавными,
 *   временем справа и 1-2 строками текста. Сохраняет очередь и плавные анимации выезда.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class NotificationHud {

    private static final int W = 312;
    private static final int PAD_LEFT = 36;
    private static final int PAD_RIGHT = 12;
    private static final int TEXT_W = W - PAD_LEFT - PAD_RIGHT;
    private static final int GAP = 10;
    private static final float HEADER_SIZE = 10.0F;
    private static final float TIME_SIZE = 9.5F;
    private static final float BODY_SIZE = 11.5F;
    private static final int BODY_LINE = 15;
    private static final int MIN_H = 48;

    private static final Map<Long, Double> SHOWN_Y = new HashMap<>();
    private static long lastNanos = -1L;

    private NotificationHud() {
    }

    private static double scale() {
        return ModConfig.ui.notificationScale;
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        double dt = lastNanos < 0L ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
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
        boolean preview = ru.despitechernobyl.mc.client.hud.HudPreviewState.isActive();
        if ((!preview && queue.isEmpty()) || HudVisibility.isHidden() || !ModConfig.ui.showNotifications) {
            return;
        }

        HudLayout.Frame hud = HudScreen.begin(mc);

        double s = scale();
        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        double leftX = hud.leftX();
        double bottomCursor = QuickSlotsHud.notificationsBottomY(hud);

        if (preview) {
            drawPreviewNotifications(bold, regular, leftX, bottomCursor, s);
            HudScreen.end();
            return;
        }

        List<Long> alive = new ArrayList<>();

        // Растут снизу вверх: самое свежее (последнее) ближе к панели быстрого доступа
        List<NotificationQueue.Entry> entries = queue.entries();
        for (int idx = entries.size() - 1; idx >= 0; idx--) {
            NotificationQueue.Entry e = entries.get(idx);
            Layout lay = layout(e, bold, regular);
            double cardH = lay.height * s;
            double targetY = bottomCursor - cardH;
            Double shown = SHOWN_Y.get(e.getId());
            double current = shown == null ? targetY : shown + (targetY - shown) * (1.0 - Math.exp(-dt / 0.12));
            SHOWN_Y.put(e.getId(), current);
            alive.add(e.getId());

            double alpha = e.alpha();
            if (alpha > 0.002) {
                GlStateManager.pushMatrix();
                GlStateManager.translate((float) (leftX - e.slideIn() * 48.0 * s), (float) current, 0.0F);
                GlStateManager.scale((float) s, (float) s, 1.0F);
                drawCard(e, lay, bold, regular, alpha);
                GlStateManager.popMatrix();
            }
            bottomCursor = targetY - GAP * s;
        }
        SHOWN_Y.keySet().retainAll(alive);

        HudScreen.end();
    }

    private static void drawPreviewNotifications(UiFont bold, UiFont regular, double leftX, double bottomCursor, double s) {
        NotificationQueue demo = new NotificationQueue(2);
        demo.add("demo_quest", NotificationKind.WARNING, "ЗАДАНИЕ ОБНОВЛЕНО", "Квест", "ЗАДАНИЕ ОБНОВЛЕНО", "В поисках сигнала: Проверить ретранслятор", "14:11", 10.0);
        demo.add("demo_pda", NotificationKind.INFO, "ПДА • NONAME", "ПДА", "ПДА • NONAME", "Проверь старую вышку - сигнал точно идёт оттуда.", "14:12", 10.0);
        demo.update(0.5);
        List<NotificationQueue.Entry> entries = demo.entries();
        double cursor = bottomCursor;
        for (int idx = entries.size() - 1; idx >= 0; idx--) {
            NotificationQueue.Entry e = entries.get(idx);
            Layout lay = layout(e, bold, regular);
            double cardH = lay.height * s;
            double y = cursor - cardH;
            GlStateManager.pushMatrix();
            GlStateManager.translate((float) leftX, (float) y, 0.0F);
            GlStateManager.scale((float) s, (float) s, 1.0F);
            drawCard(e, lay, bold, regular, 1.0);
            GlStateManager.popMatrix();
            cursor = y - GAP * s;
        }
    }

    private static final class Layout {
        String header;
        List<String> body;
        int height;
    }

    private static Layout layout(NotificationQueue.Entry e, UiFont bold, UiFont regular) {
        Layout l = new Layout();
        String hdr = e.getHeader();
        if (hdr == null || hdr.trim().isEmpty()) {
            hdr = e.getTitle();
        }
        l.header = hdr == null ? "" : hdr.toUpperCase(Locale.ROOT);
        String combinedBody = (e.getTitle() != null && !e.getTitle().isEmpty() && !e.getTitle().equalsIgnoreCase(e.getHeader()))
                ? (e.getBody() != null && !e.getBody().isEmpty() ? e.getTitle() + ": " + e.getBody() : e.getTitle())
                : (e.getBody() == null ? "" : e.getBody());
        l.body = wrap(regular, combinedBody, BODY_SIZE, TEXT_W, 2);
        int lines = Math.max(1, l.body.size());
        l.height = Math.max(MIN_H, 26 + lines * BODY_LINE + 8);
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
            String last = lines.get(maxLines - 1);
            while (last.length() > 1 && font.width(last + "…", size, 0.0F) > maxWidth) {
                last = last.substring(0, last.length() - 1);
            }
            lines.set(maxLines - 1, last + "…");
        }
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

    private static int accentOf(NotificationKind kind) {
        if (kind == null) {
            return HudV3Draw.C_LVL_1;
        }
        switch (kind) {
            case EMISSION:
            case DANGER:
                return HudV3Draw.C_LVL_3;
            case WARNING:
                return HudV3Draw.C_LVL_2;
            default:
                return HudV3Draw.C_LVL_1;
        }
    }

    private static ResourceLocation iconOf(NotificationKind kind) {
        if (kind == NotificationKind.WARNING || kind == NotificationKind.EMISSION || kind == NotificationKind.DANGER) {
            return HudV3Draw.ICON_UVED_QUEST;
        }
        return HudV3Draw.ICON_UVED_PDA;
    }

    private static void drawCard(NotificationQueue.Entry e, Layout l, UiFont bold, UiFont regular, double alpha) {
        int h = l.height;
        HudV3Draw.drawNotificationFrame(W, h, alpha);

        int accent = accentOf(e.getKind());
        // Цветная вертикальная полоска слева (как на new_uved.png)
        Gui.drawRect(0, 0, 2, h - 6, HudV3Draw.withAlpha(accent, alpha));

        // Иконка слева по центру (16x16)
        HudV3Draw.drawIcon(iconOf(e.getKind()), 11.0F, (h - 16.0F) * 0.5F, 16.0F, 16.0F,
                HudV3Draw.withAlpha(accent, alpha));

        // Заголовок слева и время справа
        String time = e.getTime();
        float timeW = time == null || time.isEmpty() ? 0.0F : regular.width(time, TIME_SIZE, 0.2F);
        float maxHdrW = TEXT_W - timeW - 8.0F;
        String hdr = l.header;
        while (hdr.length() > 1 && bold.width(hdr, HEADER_SIZE, 0.3F) > maxHdrW) {
            hdr = hdr.substring(0, hdr.length() - 1);
        }
        bold.draw(hdr, PAD_LEFT, 9.0F, HEADER_SIZE, HudV3Draw.withAlpha(accent, alpha), 0.3F);
        if (timeW > 0.0F) {
            regular.draw(time, W - PAD_RIGHT - timeW, 9.5F, TIME_SIZE, HudV3Draw.withAlpha(0xFF7A7A7A, alpha), 0.2F);
        }

        // Текст уведомления (1-2 строки)
        for (int i = 0; i < l.body.size(); i++) {
            regular.draw(l.body.get(i), PAD_LEFT, 24.0F + i * BODY_LINE, BODY_SIZE,
                    HudV3Draw.withAlpha(0xFFDCDCDC, alpha), 0.0F);
        }

        // Тонкая 2px полоска оставшегося времени внизу (аккуратно интегрирована в нижний край)
        int barX0 = 8;
        int barW = W - 14;
        int fill = (int) Math.round(barW * e.remaining());
        if (fill > 0) {
            Gui.drawRect(barX0, h - 2, barX0 + fill, h - 1, HudV3Draw.withAlpha(accent, alpha * 0.7));
        }
    }
}
