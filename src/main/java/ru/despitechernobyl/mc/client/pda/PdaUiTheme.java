package ru.despitechernobyl.mc.client.pda;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.mc.client.ui.UiFont;

/**
 * Единая палитра и графические примитивы экранов 3D-ПДА (1536×1060) строго по макетам автора
 * (art/ui/PDA_profile.png, PDA_map.png, PDA_zadan.png, PDA_sprav.png).
 */
final class PdaUiTheme {

    static final int W = 1536;
    static final int H = 1060;

    // Палитра (строго по макетам 1536×1060)
    static final int C_CANVAS = 0xFF111111;
    static final int C_PANEL = 0xFF1A1A1A;
    static final int C_CARD = 0xFF141414;
    static final int C_CARD_HOVER = 0xFF202020;
    static final int C_CARD_SEL = 0xFF252525;
    static final int C_TAB_IDLE = 0xFF161616;
    static final int C_TAB_ACTIVE = 0xFF232323;
    static final int C_BORDER_PANEL = 0xFF4B4B4B;
    static final int C_BORDER_CARD = 0xFF333333;
    static final int C_BORDER_HI = 0xFF8A8A8A;
    static final int C_DIVIDER = 0xFF2B2B2B;

    static final int C_TEXT = 0xFFEAEAEA;
    static final int C_SUB = 0xFF9A9A9A;
    static final int C_MUTED = 0xFF666666;
    static final int C_GOLD = 0xFFD8A838;
    static final int C_GOLD_BG = 0xFF221D12;
    static final int C_GOLD_BORDER = 0xFF7B6328;
    static final int C_GREEN = 0xFF5FB86A;
    static final int C_GREEN_BG = 0xFF162218;
    static final int C_GREEN_BORDER = 0xFF3B7344;
    static final int C_CYAN = 0xFF5AC4D8;
    static final int C_KEY_BG = 0xFF222222;
    static final int C_KEY_BORDER = 0xFF585858;
    static final int C_GRID = 0xFF202020;

    private PdaUiTheme() {
    }

    /** Панель со скошенными углами и верхним/нижним трапециевидным вырезом (фирменный стиль HUD v3 / ПДА). */
    static void drawNotchedPanel(int x0, int y0, int x1, int y1, boolean notchTop, boolean notchBottom) {
        int cut = 10;
        int mid = (x0 + x1) / 2;
        int nw = 28;
        int nd = 6;

        // Заливка
        Gui.drawRect(x0 + 1, y0 + 1, x1 - 1, y1 - 1, C_PANEL);

        // Контур по периметру с вырезами и скошенными углами
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GL11.glLineWidth(1.5F);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
        // Верхняя грань
        put(buf, x0 + cut, y0, C_BORDER_PANEL);
        if (notchTop) {
            put(buf, mid - nw, y0, C_BORDER_PANEL);
            put(buf, mid - nw + nd, y0 + nd, C_BORDER_PANEL);
            put(buf, mid + nw - nd, y0 + nd, C_BORDER_PANEL);
            put(buf, mid + nw, y0, C_BORDER_PANEL);
        }
        put(buf, x1 - cut, y0, C_BORDER_PANEL);
        // Правая грань
        put(buf, x1, y0 + cut, C_BORDER_PANEL);
        put(buf, x1, y1 - cut, C_BORDER_PANEL);
        // Нижняя грань
        put(buf, x1 - cut, y1, C_BORDER_PANEL);
        if (notchBottom) {
            put(buf, mid + nw, y1, C_BORDER_PANEL);
            put(buf, mid + nw - nd, y1 - nd, C_BORDER_PANEL);
            put(buf, mid - nw + nd, y1 - nd, C_BORDER_PANEL);
            put(buf, mid - nw, y1, C_BORDER_PANEL);
        }
        put(buf, x0 + cut, y1, C_BORDER_PANEL);
        // Левая грань
        put(buf, x0, y1 - cut, C_BORDER_PANEL);
        put(buf, x0, y0 + cut, C_BORDER_PANEL);
        tess.draw();

        // Скрываем уголки фоном холста, чтобы скосы были чистыми
        fillCornerTri(x0, y0, cut, true, true, C_CANVAS);
        fillCornerTri(x1, y0, cut, false, true, C_CANVAS);
        fillCornerTri(x0, y1, cut, true, false, C_CANVAS);
        fillCornerTri(x1, y1, cut, false, false, C_CANVAS);
        if (notchTop) {
            fillTrapezoid(mid - nw, y0, mid + nw, y0, mid + nw - nd, y0 + nd, mid - nw + nd, y0 + nd, C_CANVAS);
        }
        if (notchBottom) {
            fillTrapezoid(mid - nw, y1, mid + nw, y1, mid + nw - nd, y1 - nd, mid - nw + nd, y1 - nd, C_CANVAS);
        }
        GlStateManager.enableTexture2D();
    }

    static void drawCard(int x0, int y0, int x1, int y1, int fill, int border) {
        Gui.drawRect(x0, y0, x1, y1, fill);
        drawBorder(x0, y0, x1, y1, border);
    }

    static void drawBorder(int x0, int y0, int x1, int y1, int color) {
        Gui.drawRect(x0, y0, x1, y0 + 1, color);
        Gui.drawRect(x0, y1 - 1, x1, y1, color);
        Gui.drawRect(x0, y0, x0 + 1, y1, color);
        Gui.drawRect(x1 - 1, y0, x1, y1, color);
    }

    static void drawSectionHeader(UiFont bold, int x, int y, String title, int barColor, int textColor) {
        Gui.drawRect(x, y + 1, x + 3, y + 17, barColor);
        bold.draw(title, x + 13, y - 2, 16, textColor, 0.7F);
    }

    /** Рисует кнопку-подсказку в подвале (например [ЛКМ] Выбор) и возвращает следующий X. */
    static int drawKeyHint(UiFont bold, UiFont reg, int x, int y, String keyText, String label) {
        int kw = Math.max(34, (int) Math.ceil(bold.width(keyText, 14, 0.4F)) + 20);
        int kh = 26;
        drawCard(x, y, x + kw, y + kh, C_KEY_BG, C_KEY_BORDER);
        float midY = y + kh * 0.5F;
        bold.drawMiddle(keyText, x + kw * 0.5F, midY, 14, C_TEXT, 0.4F);
        float lblW = reg.width(label, 15, 0.25F);
        reg.drawMiddle(label, x + kw + 10 + lblW * 0.5F, midY, 15, C_SUB, 0.25F);
        return x + kw + 10 + (int) Math.ceil(lblW) + 28;
    }

    /** Векторная иконка «свернуть/развернуть боковую панель карты» (как на макете PDA_map.png). */
    static void drawSidebarToggleIcon(int cx, int cy, boolean expandedFullMap, int color) {
        // Правая вертикальная «панель» (прямоугольник справа)
        int rx0 = cx + 3, ry0 = cy - 8, rx1 = cx + 10, ry1 = cy + 8;
        drawBorder(rx0, ry0, rx1, ry1, color);
        if (!expandedFullMap) {
            // Стрелка вправо (→): скрыть боковую панель, открыть полную карту
            Gui.drawRect(cx - 10, cy - 1, cx + 1, cy + 1, color);
            Gui.drawRect(cx - 3, cy - 4, cx - 1, cy - 2, color);
            Gui.drawRect(cx - 1, cy - 3, cx + 1, cy + 3, color);
            Gui.drawRect(cx - 3, cy + 2, cx - 1, cy + 4, color);
        } else {
            // Стрелка влево (←): вернуть боковую панель
            Gui.drawRect(cx - 10, cy - 1, cx + 1, cy + 1, color);
            Gui.drawRect(cx - 9, cy - 3, cx - 7, cy + 3, color);
            Gui.drawRect(cx - 7, cy - 4, cx - 5, cy - 2, color);
            Gui.drawRect(cx - 7, cy + 2, cx - 5, cy + 4, color);
        }
    }

    /** Векторная иконка подробной статистики (3 столбика диаграммы + линия основания). */
    static void drawStatsIcon(int cx, int cy, int color) {
        Gui.drawRect(cx - 8, cy + 6, cx + 9, cy + 7, color);
        Gui.drawRect(cx - 7, cy + 1, cx - 4, cy + 6, color);
        Gui.drawRect(cx - 2, cy - 4, cx + 1, cy + 6, color);
        Gui.drawRect(cx + 3, cy - 7, cx + 6, cy + 6, color);
    }

    /** 4 столбика уровня сигнала связи в правом верхнем углу. */
    static void drawSignalBars(int x, int y, int activeBars) {
        for (int i = 0; i < 4; i++) {
            int bh = 5 + i * 4;
            int bx = x + i * 5;
            int by = y + (17 - bh);
            Gui.drawRect(bx, by, bx + 3, y + 17, i < activeBars ? C_SUB : 0xFF333333);
        }
    }

    /** Статичная иконка батареи в шапке ПДА (как на макетах PDA_pochta.png / PDA_Auc.png). */
    static void drawBatteryIcon(int x, int y) {
        // Корпус батареи 24×13 + плюсовой контакт справа 2×5
        drawBorder(x, y + 2, x + 24, y + 15, C_SUB);
        Gui.drawRect(x + 24, y + 6, x + 26, y + 11, C_SUB);
        // Статичный уровень заряда (~75%, аккуратная белая полоска внутри)
        Gui.drawRect(x + 3, y + 5, x + 18, y + 12, C_TEXT);
    }

    /** Тонкое анимированное кольцо загрузки в шапке (иногда мелькает при переходе на вкладку). */
    static void drawLoadingSpinner(int cx, int cy, double timeSec) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GL11.glLineWidth(2.0F);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();

        float radius = 8.0F;
        // Тусклое фоновое кольцо
        buf.begin(GL11.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 20; i++) {
            double a = (i / 20.0) * Math.PI * 2.0;
            put(buf, cx + (float) Math.cos(a) * radius, cy + (float) Math.sin(a) * radius, 0xFF343434);
        }
        tess.draw();

        // Вращающаяся светлая дуга (210°)
        double startAngle = timeSec * 7.0;
        buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= 12; i++) {
            double a = startAngle + (i / 12.0) * (Math.PI * 1.15);
            put(buf, cx + (float) Math.cos(a) * radius, cy + (float) Math.sin(a) * radius, C_TEXT);
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }

    /** Тонкий вертикальный ползунок прокрутки. */
    static void drawScrollBar(int x, int y0, int y1, int scrollPx, int maxScrollPx) {
        int trackH = y1 - y0;
        if (trackH <= 12) {
            return;
        }
        Gui.drawRect(x, y0, x + 4, y1, 0xFF222222);
        if (maxScrollPx <= 0) {
            Gui.drawRect(x, y0, x + 4, y1, 0xFF454545);
            return;
        }
        float ratio = (float) trackH / (float) (trackH + maxScrollPx);
        int thumbH = Math.max(36, Math.round(trackH * ratio));
        int thumbY = y0 + Math.round((trackH - thumbH) * (scrollPx / (float) maxScrollPx));
        Gui.drawRect(x, thumbY, x + 4, thumbY + thumbH, 0xFF6B6B6B);
    }

    static boolean inRect(float x, float y, int x0, int y0, int x1, int y1) {
        return x >= x0 && x <= x1 && y >= y0 && y <= y1;
    }

    static String trimText(UiFont font, String text, float size, float maxWidth) {
        if (text == null || text.isEmpty() || font.width(text, size, 0.25F) <= maxWidth) {
            return text == null ? "" : text;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            String cand = sb.toString() + text.charAt(i) + "…";
            if (font.width(cand, size, 0.25F) > maxWidth) {
                break;
            }
            sb.append(text.charAt(i));
        }
        return sb.append('…').toString();
    }

    static List<String> wrap(UiFont font, String text, float size, float maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return lines;
        }
        String[] words = text.trim().split("\\s+");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            String next = cur.length() == 0 ? w : cur + " " + w;
            if (font.width(next, size, 0.25F) <= maxWidth) {
                cur.setLength(0);
                cur.append(next);
            } else {
                if (cur.length() > 0) {
                    lines.add(cur.toString());
                    if (lines.size() >= maxLines) {
                        return lines;
                    }
                }
                cur.setLength(0);
                cur.append(w);
            }
        }
        if (cur.length() > 0 && lines.size() < maxLines) {
            lines.add(cur.toString());
        }
        return lines;
    }

    private static void fillCornerTri(int cx, int cy, int cut, boolean left, boolean top, int argb) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        int dx = left ? cut : -cut;
        int dy = top ? cut : -cut;
        buf.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        put(buf, cx, cy, argb);
        put(buf, cx + dx, cy, argb);
        put(buf, cx, cy + dy, argb);
        tess.draw();
    }

    private static void fillTrapezoid(int x0, int y0, int x1, int y1, int x2, int y2, int x3, int y3, int argb) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        put(buf, x0, y0, argb);
        put(buf, x1, y1, argb);
        put(buf, x2, y2, argb);
        put(buf, x3, y3, argb);
        tess.draw();
    }

    private static void put(BufferBuilder buf, float x, float y, int argb) {
        float a = ((argb >>> 24) & 255) / 255.0F;
        float r = ((argb >> 16) & 255) / 255.0F;
        float g = ((argb >> 8) & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        buf.pos(x, y, 0.0).color(r, g, b, a).endVertex();
    }
}
