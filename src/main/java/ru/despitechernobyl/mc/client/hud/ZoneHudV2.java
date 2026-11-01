package ru.despitechernobyl.mc.client.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Gui;
import ru.despitechernobyl.mc.client.ui.UiDraw;
import ru.despitechernobyl.mc.client.ui.UiFont;

/**
 * Окно зоны заражения по макету v2 (радиация, химия, пси): значок в рамке с предупреждающей штриховкой, заголовок и плашка вида зоны, крупное значение
 * с единицей, шкала из 10 делений и ряд «подпись и значение» внизу. Одинаковое для трёх окон: они отличаются только данными и значком.
 * Координаты холста 760 на 280 (макет 380 на 140 в двойном размере). Всё, что было жёлтым в макете, белое (по просьбе автора).
 */
public final class ZoneHudV2 {

    public static final int W = 760;
    public static final int H = 280;
    public static final int SQUARE = 130;
    /** Окна заражения чуть уже макета (автор: «выглядят большими»): множитель к настройке ui.radiationHudScale. */
    private static final double BASE_SCALE = 0.8;

    private static final int C_BG = 0xF0262626;
    private static final int C_EDGE = 0xFF2E2E2E;
    private static final int C_BOX = 0xFF222222;
    private static final int C_BOX_EDGE = 0xFF303030;
    private static final int C_ACCENT = 0xFFFFFFFF;
    private static final int C_ON_ACCENT = 0xFF111111;
    private static final int C_TEXT = 0xFFF0F0F0;
    private static final int C_UNIT = 0xFF7C7C7C;
    private static final int C_LABEL = 0xFF767676;
    private static final int C_SEG_ON = 0xFFD2D2D2;
    private static final int C_SEG_TOP = 0xFFFFFFFF;
    private static final int C_SEG_OFF = 0xFF242424;
    private static final int C_STRIPE_BACK = 0xFF1B1B1B;

    private static final int SEGMENTS = 10;

    /** Рисует значок в квадрате {@code size} с левым верхним углом {@code (x, y)}. */
    public interface Icon {
        void draw(int x, int y, int size, double alpha);
    }

    /** Содержимое окна. */
    public static final class Data {
        public String title = "";
        public String badge = "";
        public String value = "";
        public String unit = "";
        /** После единицы рисуется маленькая тройка («мг/м³»: в шрифте нет такого знака). */
        public boolean cubed;
        /** Строчная подпись после единицы («%  интенсивность»). */
        public String unitTail = "";
        /** Заполненных делений шкалы из 10; последнее заполненное самое яркое. */
        public int segments;
        /** Ряд внизу: подпись и значение (две или три штуки: первая слева, последняя справа, средняя в середине). */
        public final List<String[]> stats = new ArrayList<>();

        public Data stat(String label, String value) {
            stats.add(new String[] {label, value});
            return this;
        }
    }

    private ZoneHudV2() {
    }

    /** Общий масштаб окон заражения: настройка ui.radiationHudScale на {@link #BASE_SCALE}. */
    public static double scale() {
        return ru.despitechernobyl.mc.config.ModConfig.ui.radiationHudScale * BASE_SCALE;
    }

    private static int withAlpha(int argb, double alpha) {
        int a = (int) Math.round((argb >>> 24) * Math.max(0.0, Math.min(1.0, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Рамка окна: заливка, тонкая кромка, белая полоса в левом верхнем углу и скошенный правый верхний угол с белой диагональю. */
    public static void frame(int w, int h, int cut, double alpha) {
        UiDraw.polygon(withAlpha(C_EDGE, alpha), 0, 0, w - cut, 0, w, cut, w, h, 0, h);
        UiDraw.polygon(withAlpha(C_BG, alpha), 2, 2, w - cut - 1, 2, w - 2, cut + 1, w - 2, h - 2, 2, h - 2);
        Gui.drawRect(2, 2, 74, 6, withAlpha(C_ACCENT, alpha));
        UiDraw.line(w - cut, 0, w, cut, 3.0F, withAlpha(C_ACCENT, alpha));
    }

    /** Окно целиком. */
    public static void drawPanel(Data d, Icon icon, double alpha) {
        frame(W, H, 28, alpha);
        drawIconBox(32, 32, 160, 200, icon, alpha);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        // заголовок и плашка вида зоны
        text(bold, d.title, 224, 66, 37, withAlpha(C_TEXT, alpha), 0.5F);
        float badgeSize = 19;
        float badgeW = bold.width(d.badge, badgeSize, 1.8F) + 40;
        float badgeRight = 730;
        Gui.drawRect(Math.round(badgeRight - badgeW), 34, Math.round(badgeRight), 68, withAlpha(C_ACCENT, alpha));
        bold.drawMiddle(d.badge, badgeRight - badgeW / 2.0F, 51, badgeSize, withAlpha(C_ON_ACCENT, alpha), 1.8F);

        // значение и единица на общей базовой линии
        float valueSize = 70;
        text(bold, d.value, 224, 150, valueSize, withAlpha(C_TEXT, alpha), 0.0F);
        float x = 224 + bold.width(d.value, valueSize, 0.0F) + 16;
        float unitSize = 26;
        text(regular, d.unit, x, 150, unitSize, withAlpha(C_UNIT, alpha), 2.0F);
        x += regular.width(d.unit, unitSize, 2.0F);
        if (d.cubed) {
            regular.draw("3", x + 1, 150 - regular.baselineOffset(unitSize) - 8, unitSize * 0.6F, withAlpha(C_UNIT, alpha), 0.0F);
            x += regular.width("3", unitSize * 0.6F, 0.0F) + 2;
        }
        if (!d.unitTail.isEmpty()) {
            text(regular, d.unitTail, x + 14, 150, unitSize, withAlpha(C_UNIT, alpha), 1.5F);
        }

        // шкала из 10 делений: 44 на 18 пикселей, последнее заполненное самое яркое
        float segW = 44;
        float gap = (730 - 224 - SEGMENTS * segW) / (SEGMENTS - 1);
        for (int i = 0; i < SEGMENTS; i++) {
            int sx = 224 + Math.round(i * (segW + gap));
            int color = i < d.segments ? (i == d.segments - 1 ? C_SEG_TOP : C_SEG_ON) : C_SEG_OFF;
            Gui.drawRect(sx, 174, sx + Math.round(segW), 192, withAlpha(color, alpha));
        }

        // ряд внизу: подпись серая, значение жирное белое
        float labelSize = 20;
        float valueStat = 31;
        int n = d.stats.size();
        for (int i = 0; i < n; i++) {
            String[] s = d.stats.get(i);
            float vw = bold.width(s[1], valueStat, 0.0F);
            float lw = regular.width(s[0], labelSize, 1.5F);
            float lx;
            if (i == 0) {
                lx = 224;
            } else if (i == n - 1) {
                lx = 726 - vw - 20 - lw;
            } else {
                lx = 392;
            }
            text(regular, s[0], lx, 244, labelSize, withAlpha(C_LABEL, alpha), 1.5F);
            text(bold, s[1], lx + lw + 20, 242, valueStat, withAlpha(C_TEXT, alpha), 0.0F);
        }
    }

    /** Квадрат со значком, когда игрок заражён, но вышел из зоны (того же стиля, что окно). */
    public static void drawSquare(Icon icon, double alpha) {
        frame(SQUARE, SQUARE, 22, alpha);
        icon.draw(25, 25, SQUARE - 50, alpha); // без серой подложки под значком
    }

    /** Рамка значка со штриховкой внизу; значок по центру рамки. */
    private static void drawIconBox(int x, int y, int w, int h, Icon icon, double alpha) {
        Gui.drawRect(x, y, x + w, y + h, withAlpha(C_BOX_EDGE, alpha));
        Gui.drawRect(x + 2, y + 2, x + w - 2, y + h - 2, withAlpha(C_BOX, alpha));
        UiDraw.hatch(x, y + h, x + w, y + h + 16, 26, 13, withAlpha(C_STRIPE_BACK, alpha), withAlpha(C_ACCENT, alpha));
        int size = 96;
        icon.draw(x + (w - size) / 2, y + (h - size) / 2, size, alpha);
    }

    /** Текст так, чтобы базовая линия (низ букв и цифр) стояла на {@code baseline}. */
    private static void text(UiFont font, String text, float x, float baseline, float size, int color, float spacing) {
        font.draw(text, x, baseline - font.baselineOffset(size), size, color, spacing);
    }
}
