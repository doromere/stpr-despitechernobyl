package ru.despitechernobyl.mc.client.ui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import java.util.ArrayList;
import java.util.List;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.artifact.ArtifactText;
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.upgrade.ArmorStats;
import ru.despitechernobyl.core.upgrade.UpgradeRules;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.inventory.ItemNames;

/**
 * Общая основа наших экранов на «виртуальном холсте» 1920×1080 (инвентарь, контейнеры): пересчёт координат макета в окно,
 * цвета, текст нашим шрифтом, рамки, иконки предметов и обрезка по области. Все координаты в наследниках это пиксели макета.
 */
@SideOnly(Side.CLIENT)
public abstract class GuiCanvasScreen extends GuiScreen {

    // --- виртуальный холст
    protected static final double CANVAS_W = 1920.0;
    protected static final double CANVAS_H = 1080.0;


    // --- цвета
    protected static final int C_BG = 0xE60D0D0D;
    protected static final int C_PANEL = 0xFF1B1B1B;
    protected static final int C_PANEL_EDGE = 0xFF2B2B2B;
    protected static final int C_CELL = 0xFF191919;
    protected static final int C_CELL_EDGE = 0xFF2A2A2A;
    protected static final int C_CARD = 0xFF222222;
    protected static final int C_CARD_EDGE = 0xFF343434;
    protected static final int C_LABEL = 0xFF7A7A7A;
    protected static final int C_TEXT = 0xFFE4E4E4;
    protected static final int C_DIM = 0xFF555555;
    protected static final int C_RED = 0xFFB04A44;
    /** Акцент макета v2 (в макете автора он жёлтый, по просьбе автора все жёлтые элементы белые). */
    protected static final int C_ACCENT = 0xFFFFFFFF;
    /** Тёмный текст на акценте (цифры в значках). */
    protected static final int C_ON_ACCENT = 0xFF111111;
    protected static final int C_GOOD = 0x6600FF00;
    protected static final int C_BAD = 0x66FF0000;


    // --- масштаб холста (в единицах GUI) и прокрутка
    protected double cs = 1.0;
    protected double offX;
    protected double offY;
    protected int sf = 1;
    protected int scroll;


    protected void updateCanvas() {
        sf = new ScaledResolution(mc).getScaleFactor();
        cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sf;
        offX = (width - CANVAS_W * cs) / 2.0;
        offY = (height - CANVAS_H * cs) / 2.0;
        UiFont.setPixelSnap(this, (float) (cs * sf), (float) (offX * sf), (float) (offY * sf));
    }

    protected double toDesignX(int guiX) {
        return (guiX - offX) / cs;
    }

    protected double toDesignY(int guiY) {
        return (guiY - offY) / cs;
    }


    // --- вспомогательные рисовалки в координатах макета

    protected void box(int x0, int y0, int x1, int y1, int fill, int edge) {
        drawRect(x0, y0, x1, y1, edge);
        drawRect(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);
    }

    protected void brackets(int x0, int y0, int x1, int y1, int color) {
        int n = 8;
        drawRect(x0, y0, x0 + n, y0 + 1, color);
        drawRect(x0, y0, x0 + 1, y0 + n, color);
        drawRect(x1 - n, y1 - 1, x1, y1, color);
        drawRect(x1 - 1, y1 - n, x1, y1, color);
    }

    /** Множитель размера текста из настроек (ui.textScale). */
    protected float ts() {
        return (float) ModConfig.ui.textScale;
    }

    protected float textWidth(String text, float size, float spacing, boolean bold) {
        UiFont f = bold ? UiFont.bold() : UiFont.regular();
        return f.width(text, size * ts(), spacing);
    }

    /** Рисует текст; если не помещается в {@code maxWidth}, уменьшает размер (но не меньше 60%). Возвращает ширину. */
    protected float text(String text, float x, float y, float size, int color, float spacing, boolean bold, float maxWidth) {
        UiFont f = bold ? UiFont.bold() : UiFont.regular();
        float sz = size * ts();
        float w = f.width(text, sz, spacing);
        if (maxWidth > 0 && w > maxWidth) {
            sz = Math.max(size * ts() * 0.6F, sz * maxWidth / w);
            w = f.width(text, sz, spacing);
        }
        f.draw(text, x, y, sz, color, spacing);
        return w;
    }

    /** Рисует текст так, чтобы его базовая линия (низ букв и цифр) была на {@code baseline}: тексты разного размера в одной строке встают ровно. */
    protected float textOnBaseline(String text, float x, float baseline, float size, int color, float spacing, boolean bold) {
        UiFont f = bold ? UiFont.bold() : UiFont.regular();
        float sz = size * ts();
        float w = f.width(text, sz, spacing);
        f.draw(text, x, baseline - f.baselineOffset(sz), sz, color, spacing);
        return w;
    }

    protected void text(String text, float x, float y, float size, int color) {
        text(text, x, y, size, color, 0.0F, false, 0.0F);
    }

    protected void textRight(String text, float xRight, float y, float size, int color, float spacing, boolean bold) {
        float w = textWidth(text, size, spacing, bold);
        text(text, xRight - w, y, size, color, spacing, bold, 0.0F);
    }

    protected void textCentered(String text, float xCenter, float y, float size, int color, float spacing, boolean bold, float maxWidth) {
        float w = Math.min(textWidth(text, size, spacing, bold), maxWidth > 0 ? maxWidth : Float.MAX_VALUE);
        text(text, xCenter - w / 2.0F, y, size, color, spacing, bold, maxWidth);
    }

    /**
     * Рисует текст от левого края {@code left} так, чтобы заглавные буквы и цифры были по центру линии {@code yMiddle}
     * (для подписей рядом с кнопками и шкалами). Возвращает ширину текста.
     */
    protected float textMiddleLeft(String text, float left, float yMiddle, float size, int color, float spacing, boolean bold, float maxWidth) {
        UiFont f = bold ? UiFont.bold() : UiFont.regular();
        float sz = size * ts();
        float w = f.width(text, sz, spacing);
        if (maxWidth > 0 && w > maxWidth) {
            sz = Math.max(size * ts() * 0.6F, sz * maxWidth / w);
            w = f.width(text, sz, spacing);
        }
        f.drawMiddle(text, left + w / 2.0F, yMiddle, sz, color, spacing);
        return w;
    }

    /** Текст, прижатый к правому краю {@code right}, с цифрами и заглавными буквами по центру линии {@code yMiddle}. Возвращает ширину. */
    protected float textMiddleRight(String text, float right, float yMiddle, float size, int color, float spacing, boolean bold, float maxWidth) {
        UiFont f = bold ? UiFont.bold() : UiFont.regular();
        float sz = size * ts();
        float w = f.width(text, sz, spacing);
        if (maxWidth > 0 && w > maxWidth) {
            sz = Math.max(size * ts() * 0.6F, sz * maxWidth / w);
            w = f.width(text, sz, spacing);
        }
        f.drawMiddle(text, right - w / 2.0F, yMiddle, sz, color, spacing);
        return w;
    }

    /** Подпись из перевода в стиле макета v2: только первое слово с заглавной, остальные строчные (см. {@link #sentenceCase}). */
    protected String up(String key) {
        return sentenceCase(I18n.format(key));
    }

    /** Надпись как предложение, см. {@link UiText#sentenceCase}. */
    protected static String sentenceCase(String text) {
        return UiText.sentenceCase(text);
    }

    protected void heading(int[] panel, String title, String right) {
        drawRect(panel[0] + 32, 183, panel[0] + 37, 188, C_TEXT);
        text(title, panel[0] + 46, 175, 17, C_TEXT, 2.0F, true, 0.0F);
        if (right != null) {
            textRight(right, panel[2] - 30, 177, 14, C_LABEL, 1.0F, false);
        }
    }


    protected void outline(int x0, int y0, int x1, int y1, int color) {
        drawRect(x0, y0, x1, y0 + 1, color);
        drawRect(x0, y1 - 1, x1, y1, color);
        drawRect(x0, y0, x0 + 1, y1, color);
        drawRect(x1 - 1, y0, x1, y1, color);
    }

    // --- примитивы для макета v2 (скошенные углы, диагональные линии, выбранная клетка)

    private void polygon(int color, float... xy) {
        float a = (color >>> 24 & 255) / 255.0F;
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull(); // порядок обхода вершин у многоугольников произвольный
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        int n = xy.length / 2;
        for (int i = 1; i + 1 < n; i++) { // веер треугольников от первой вершины
            buf.pos(xy[0], xy[1], 0.0).color(r, g, b, a).endVertex();
            buf.pos(xy[2 * i], xy[2 * i + 1], 0.0).color(r, g, b, a).endVertex();
            buf.pos(xy[2 * i + 2], xy[2 * i + 3], 0.0).color(r, g, b, a).endVertex();
        }
        tess.draw();
        if (cull) {
            GlStateManager.enableCull(); // вернуть как было
        }
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    /** Треугольник заливкой (например, метка в углу выбранной клетки). */
    protected void fillTriangle(float x0, float y0, float x1, float y1, float x2, float y2, int color) {
        polygon(color, x0, y0, x1, y1, x2, y2);
    }

    /** Прямая линия заданной толщины (диагонали скошенных углов). */
    protected void line(float x0, float y0, float x1, float y1, float thickness, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0e-4F) {
            return;
        }
        float nx = -dy / len * thickness / 2.0F;
        float ny = dx / len * thickness / 2.0F;
        polygon(color, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny);
    }

    /**
     * Прямоугольник со срезанным правым углом (верхним или нижним): заливка, рамка 1 пиксель, на срезе линия цвета {@code cutColor} толщиной {@code cutThick}.
     * Панели в макете v2 срезаны сверху справа (белая линия), карточки слотов снизу справа (серая).
     */
    protected void chamferBox(int x0, int y0, int x1, int y1, int cut, boolean top, int fill, int edge, int cutColor, float cutThick) {
        chamferShape(x0, y0, x1, y1, cut, top, edge);
        chamferShape(x0 + 1, y0 + 1, x1 - 1, y1 - 1, cut - 2, top, fill);
        if (top) {
            line(x1 - cut, y0, x1, y0 + cut, cutThick, cutColor);
        } else {
            line(x1 - cut, y1, x1, y1 - cut, cutThick, cutColor);
        }
    }

    private void chamferShape(int x0, int y0, int x1, int y1, int cut, boolean top, int color) {
        if (top) {
            polygon(color, x0, y0, x1 - cut, y0, x1, y0 + cut, x1, y1, x0, y1);
        } else {
            polygon(color, x0, y0, x1, y0, x1, y1 - cut, x1 - cut, y1, x0, y1);
        }
    }

    /** Рамка выбранной клетки или предмета: белая в два пикселя и белый уголок слева сверху (в макете v2 это жёлтая метка). */
    protected void selectBox(int x0, int y0, int x1, int y1) {
        outline(x0, y0, x1, y1, C_ACCENT);
        outline(x0 + 1, y0 + 1, x1 - 1, y1 - 1, C_ACCENT);
        fillTriangle(x0, y0, x0 + 10, y0, x0, y0 + 10, C_ACCENT);
    }

    /**
     * Заголовок панели макета v2: маленький номер («01»), крупный заголовок, короткая белая черта под ними и тонкая линия до края панели;
     * справа мелкая подпись (счётчик, защита). Базовая линия у номера, заголовка и подписи общая.
     */
    protected void headingV2(int[] panel, int pad, String number, String title, String right) {
        int x = panel[0] + pad;
        int rightX = panel[2] - pad + 1;
        float baseline = 193.0F;
        float nw = textOnBaseline(number, x, baseline, 10, C_ACCENT, 1.0F, true);
        textOnBaseline(title, x + nw + 10, baseline, 19, C_TEXT, 0.0F, true);
        drawRect(x, 202, x + 36, 204, C_ACCENT);
        drawRect(x + 36, 203, rightX, 204, 0xFF2E2E2E);
        if (right != null) {
            float w = textWidth(right, 12, 0.5F, false);
            textOnBaseline(right, rightX - w, baseline, 12, C_LABEL, 0.5F, false);
        }
    }

    /** Заголовок как {@link #headingV2}, но справа мелкая подпись и крупнее значение («Предметов  7»). */
    protected void headingV2(int[] panel, int pad, String number, String title, String rightLabel, String rightValue) {
        headingV2(panel, pad, number, title, null);
        float baseline = 193.0F;
        int rightX = panel[2] - pad + 1;
        float vw = textWidth(rightValue, 16, 0.0F, true);
        textOnBaseline(rightValue, rightX - vw, baseline, 16, C_TEXT, 0.0F, true);
        float lw = textWidth(rightLabel, 11, 0.5F, false);
        textOnBaseline(rightLabel, rightX - vw - 8 - lw, baseline, 11, C_LABEL, 0.5F, false);
    }

    /** Значок-плашка с цифрой на акцентном фоне (номер слота оружия, уровень модуля): белый квадрат, тёмная цифра. */
    protected void accentBadge(int x0, int y0, int x1, int y1, String text) {
        drawRect(x0, y0, x1, y1, C_ACCENT);
        UiFont.bold().drawMiddle(text, (x0 + x1) / 2.0F, (y0 + y1) / 2.0F, 12 * ts(), C_ON_ACCENT, 0.0F);
    }


    // --- предметы

    protected ItemStack stackFor(ItemSpec spec, int count) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(spec.getId()));
        if (item == null) {
            item = Item.getItemFromBlock(Blocks.BARRIER);
        }
        return new ItemStack(item, Math.max(1, count));
    }

    /**
     * Фон клетки с предметом, подсвеченный цветом редкости: тонкая рамка и мягкое свечение снизу вверх.
     * Обычные предметы выглядят как раньше (серый фон и рамка).
     */
    private static final Map<Integer, ResourceLocation> DISCS = new HashMap<>();

    /**
     * Текстура белого круга со сглаженным краем размером {@code size}×{@code size} (круг считается точно, край плавный).
     * Рисуется в вдвое большем разрешении, чем на экране, поэтому при показе получается ровно сглаженный край.
     */
    private ResourceLocation discTexture(int size) {
        ResourceLocation loc = DISCS.get(size);
        if (loc == null) {
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            double center = size / 2.0;
            double radius = size / 2.0 - DISC_MARGIN;
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    double dist = Math.hypot(x + 0.5 - center, y + 0.5 - center);
                    double coverage = Math.max(0.0, Math.min(1.0, radius - dist + 0.5));
                    img.setRGB(x, y, ((int) Math.round(coverage * 255.0) << 24) | 0xFFFFFF);
                }
            }
            loc = mc.getTextureManager().getDynamicTextureLocation("dc_disc_" + size, new DynamicTexture(img));
            DISCS.put(size, loc);
        }
        return loc;
    }

    private static final double DISC_MARGIN = 2.0;

    /**
     * Залитый круг со сглаженным краем, без «лесенки» при любом размере окна: круг берётся из текстуры, которая делается
     * в вдвое большем разрешении, чем нужно на экране, и показывается с линейной фильтрацией. Цвет ARGB; радиус в точках холста.
     */
    protected void fillCircleSmooth(float cx, float cy, float radius, int color) {
        float a = (color >>> 24 & 0xFF) / 255.0F;
        float r = (color >> 16 & 0xFF) / 255.0F;
        float g = (color >> 8 & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;
        double diameterPx = 2.0 * radius / pixelSize();
        int size = (int) Math.max(32, Math.min(512, Math.ceil(diameterPx * 2.0 / 16.0) * 16));
        ResourceLocation tex = discTexture(size);
        float half = (float) (radius * (size / 2.0) / (size / 2.0 - DISC_MARGIN));
        mc.getTextureManager().bindTexture(tex);
        if (SMOOTHED.add(tex)) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.color(r, g, b, a);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buf.pos(cx - half, cy + half, 0).tex(0, 1).endVertex();
        buf.pos(cx + half, cy + half, 0).tex(1, 1).endVertex();
        buf.pos(cx + half, cy - half, 0).tex(1, 0).endVertex();
        buf.pos(cx - half, cy - half, 0).tex(0, 0).endVertex();
        tess.draw();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Сколько точек холста приходится на один пиксель экрана (для линий и краёв, которые должны быть не тоньше пикселя). */
    protected float pixelSize() {
        return (float) (1.0 / Math.max(0.2, cs * sf));
    }

    /**
     * Подсказки по клавишам макета v2: ряд «клавиша в рамке, подпись» прижат к правому краю 1618 на высоте {@code midY}; строка берётся из перевода,
     * части разделены « · », клавиша и подпись « — ». Подпись с заглавной буквы только у первого слова. Если ряд не помещается между {@code minX} и
     * правым краем, промежутки и шрифт слегка уменьшаются. Выключается настройкой ui.showKeyHints.
     */
    protected void drawKeyHints(String langKey, int midY, int minX) {
        drawKeyHintsText(I18n.format(langKey), midY, minX);
    }

    /** То же, но строка уже готова (в ней подставлены значения, например название действия клавиши Enter). */
    protected void drawKeyHintsText(String hints, int midY, int minX) {
        if (!ModConfig.ui.showKeyHints) {
            return;
        }
        String[] parts = hints.trim().split("\\s*·\\s*");
        String[][] items = new String[parts.length][];
        for (int i = 0; i < parts.length; i++) {
            String[] kv = parts[i].split("\\s+—\\s+", 2);
            items[i] = kv.length == 2 ? new String[] {kv[0].length() > 1 ? sentenceCase(kv[0]) : kv[0], sentenceCase(kv[1])} : new String[] {"", sentenceCase(parts[i])};
        }
        float right = 1618.0F;
        float avail = right - minX;
        float scale = 1.0F;
        float total;
        do {
            total = hintsWidth(items, scale);
            if (total <= avail || scale <= 0.78F) {
                break;
            }
            scale -= 0.04F;
        } while (true);
        float x = Math.max(minX, right - total);
        float gap = 22.0F * scale;
        for (String[] item : items) {
            if (!item[0].isEmpty()) {
                int capW = Math.round(capWidth(item[0], scale));
                box(Math.round(x), midY - 10, Math.round(x) + capW, midY + 10, 0xFF1E1E1E, 0xFF454545);
                UiFont.bold().drawMiddle(item[0], x + capW / 2.0F, midY, 10 * scale * ts(), C_TEXT, 0.5F);
                x += capW + 8.0F * scale;
            }
            x += textMiddleLeft(item[1], x, midY, 10.5F * scale, 0xFF8A8A8A, 0.5F, false, 0.0F) + gap;
        }
    }

    /** Подсказки по клавишам внизу экрана (окна без своей раскладки, например верстак). */
    protected void drawKeyHints(String langKey) {
        drawKeyHints(langKey, 1004, 400);
    }

    private float capWidth(String key, float scale) {
        return Math.max(24.0F, textWidth(key, 10 * scale, 0.5F, true) + 14.0F);
    }

    private float hintsWidth(String[][] items, float scale) {
        float total = 0.0F;
        for (int i = 0; i < items.length; i++) {
            total += (items[i][0].isEmpty() ? 0.0F : capWidth(items[i][0], scale) + 8.0F * scale)
                    + textWidth(items[i][1], 10.5F * scale, 0.5F, false) + (i + 1 < items.length ? 22.0F * scale : 0.0F);
        }
        return total;
    }

    /** Небольшая кнопка с подписью (как «Взять всё» в окне контейнера, но без значка клавиши). */
    protected void drawSmallButton(int[] r, String label, boolean hover) {
        box(r[0], r[1], r[2], r[3], hover ? 0xFF262626 : 0xFF1E1E1E, hover ? 0xFF8A8A8A : 0xFF4A4A4A);
        float labelWidth = Math.min(r[2] - r[0] - 24, textWidth(label, 11.5F, 0.8F, true));
        textMiddleLeft(label, r[0] + (r[2] - r[0] - labelWidth) / 2.0F, (r[1] + r[3]) / 2, 11.5F, hover ? C_TEXT : 0xFFB8B8B8, 0.8F, true, r[2] - r[0] - 24);
    }

    protected void drawItemCell(ItemSpec spec, int x, int y, int w, int h) {
        Rarity rarity = RarityColors.of(spec.getId());
        if (rarity == Rarity.COMMON) {
            box(x, y, x + w, y + h, 0xFF222222, C_CELL_EDGE);
            return;
        }
        int color = RarityColors.color(rarity);
        box(x, y, x + w, y + h, 0xFF222222, RarityColors.mix(color, C_CELL_EDGE, 0.75));
        drawGradientRect(x + 1, y + 1, x + w - 1, y + h - 1, RarityColors.withAlpha(color, 0x10), RarityColors.withAlpha(color, 0x4A));
    }

    /** Какую долю меньшей стороны области занимает иконка предмета (в сетке, в слотах, в круговом меню). */
    protected static final float ICON_FILL = 0.86F;

    protected void drawItem(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim) {
        drawItem(spec, count, x, y, w, h, dim, 200, false);
    }

    /** То же, но предмет повёрнут в сетке (клавиша R): картинка тоже поворачивается на 90 градусов вместе с клеткой. */
    protected void drawItem(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim, boolean rotated) {
        drawItem(spec, count, x, y, w, h, dim, 200, rotated);
    }

    protected void drawItem(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim, int maxPx) {
        drawItem(spec, count, x, y, w, h, dim, maxPx, false);
    }

    /**
     * Иконка занимает {@link #ICON_FILL} (около 86%) меньшей стороны области, но не больше {@code maxPx} пикселей макета. Раньше было 62%, но
     * предметы 1x1 в сетке получались мелкими и плохо различимыми (решение автора: крупнее).
     * {@code rotated}: картинка поворачивается на 90 градусов по часовой вокруг центра области, число стопки остаётся прямым.
     */
    protected void drawItem(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim, int maxPx, boolean rotated) {
        drawItemSized(spec, count, x, y, w, h, dim, Math.max(28.0F, Math.min(maxPx, ICON_FILL * Math.min(w, h))), rotated);
    }

    /**
     * Иконка крупно: занимает почти всю область (отступ {@code margin} с каждой стороны), в отличие от {@link #drawItem}, где она около 60% клетки.
     * Для окон, где иконку надо хорошо разглядеть (верстак).
     */
    protected void drawItemFill(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim, int margin) {
        drawItemSized(spec, count, x, y, w, h, dim, Math.max(16.0F, Math.min(w, h) - 2.0F * margin), false);
    }

    private void drawItemSized(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim, float px, boolean rotated) {
        if (rotated) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + w / 2.0F, y + h / 2.0F, 0.0F);
            GlStateManager.rotate(90.0F, 0.0F, 0.0F, 1.0F);
            GlStateManager.translate(-(x + w / 2.0F), -(y + h / 2.0F), 0.0F);
        }
        ResourceLocation icon = iconFor(spec);
        if (icon != null) {
            drawIconTexture(icon, x + (w - px) / 2.0F, y + (h - px) / 2.0F, px, dim ? 0.35F : 1.0F);
        } else {
            drawItemModel(spec, count, x, y, w, h, dim, px);
        }
        if (rotated) {
            GlStateManager.popMatrix();
        }
        if (count > 1) {
            String text = String.valueOf(count);
            UiFont f = UiFont.bold();
            float sz = 11.0F;
            float tw = f.width(text, sz, 0.0F);
            float tx = x + w - 5.0F - tw;
            float ty = y + h - 15.0F;
            f.draw(text, tx + 0.8F, ty + 0.8F, sz, 0xCC000000, 0.0F);
            f.draw(text, tx, ty, sz, 0xFFEAEAEA, 0.0F);
        }
    }

    /** Подпись состояния без ступени: «45%» у брони и оружия, «3/4» (осталось использований) у ремнабора. Пусто, если состояния нет. */
    protected String conditionLabel(ItemSpec spec, ItemState state) {
        if (spec.isRepairKit()) {
            return Repair.usesLeft(spec, state.getCondition()) + "/" + spec.getRepairUses();
        }
        if (spec.isDurable() || (spec.isArtifact() && (state.isStudied() || state.getCondition() < Condition.MAX))) {
            return Math.round(state.getCondition()) + "%";
        }
        return null;
    }

    /** Подпись ступени улучшения «+3» (пусто у предметов без улучшений и на ступени 0). */
    protected String gradeLabel(ItemSpec spec, ItemState state) {
        return spec.isUpgradable() && state.getGrade() > 0 ? "+" + state.getGrade() : null;
    }

    /**
     * Состояние предмета в углах ячейки {@code x, y, w}: износ «45%» (или «3/4» у ремнабора) справа сверху, ступень «+3» слева сверху.
     * Всегда белым (решение автора). Цифры и знак рисуются одним вызовом на общей базовой линии, поэтому строка ровная.
     */
    protected void drawItemState(ItemSpec spec, ItemState state, int x, int y, int w) {
        drawItemCondition(spec, state, x + w - 8, y + 8, 13.0F);
        drawItemGrade(spec, state, x + 8, y + 8, 13.0F);
    }

    /** Износ текстом, правый край {@code rightX}, верх строки {@code topY} (как верх подписи слота такого же размера). */
    protected void drawItemCondition(ItemSpec spec, ItemState state, int rightX, int topY, float size) {
        String label = conditionLabel(spec, state);
        if (label == null) {
            return;
        }
        float width = textWidth(label, size, 0.5F, false);
        textOnBaseline(label, rightX - width, topY + UiFont.regular().baselineOffset(size * ts()), size, C_TEXT, 0.5F, false);
    }

    /** Ступень улучшения текстом, левый край {@code leftX}, верх строки {@code topY}. */
    protected void drawItemGrade(ItemSpec spec, ItemState state, int leftX, int topY, float size) {
        String label = gradeLabel(spec, state);
        if (label == null) {
            return;
        }
        textOnBaseline(label, leftX, topY + UiFont.regular().baselineOffset(size * ts()), size, C_TEXT, 0.5F, false);
    }

    /** Износ справа, по вертикали по центру строки {@code yMiddle} (для строк списка рядом с названием). */
    protected void drawItemConditionMiddle(ItemSpec spec, ItemState state, int rightX, float yMiddle, float size) {
        String label = conditionLabel(spec, state);
        if (label != null) {
            textMiddleRight(label, rightX, yMiddle, size, C_TEXT, 0.5F, false, 0.0F);
        }
    }

    /** То же только с износом числом (для мест, где есть только процент). */
    protected void drawConditionLabel(ItemSpec spec, float condition, int rightX, int topY) {
        drawItemCondition(spec, ItemState.of(condition), rightX, topY, 13.0F);
    }

    protected static final Map<String, ResourceLocation> ICONS = new HashMap<>();

    /** Своя гладкая иконка из textures/gui/icons/<имя>.png, если файл есть (иначе null). */
    protected ResourceLocation iconFor(ItemSpec spec) {
        String id = spec.getId();
        if (ICONS.containsKey(id)) {
            return ICONS.get(id);
        }
        ResourceLocation item = new ResourceLocation(id);
        ResourceLocation loc = new ResourceLocation(item.getResourceDomain(), "textures/gui/icons/" + item.getResourcePath() + ".png");
        ResourceLocation found = null;
        try {
            mc.getResourceManager().getResource(loc).close();
            found = loc;
        } catch (IOException e) {
            // файла нет: используем обычную модель предмета
        }
        ICONS.put(id, found);
        return found;
    }

    protected static final java.util.Set<ResourceLocation> SMOOTHED = new java.util.HashSet<>();

    protected void drawIconTexture(ResourceLocation loc, float x, float y, float size, float alpha) {
        mc.getTextureManager().bindTexture(loc);
        if (SMOOTHED.add(loc)) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
        drawModalRectWithCustomSizedTexture((int) Math.round(x), (int) Math.round(y), 0, 0, Math.round(size), Math.round(size), size, size);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Запасной вариант: обычная модель предмета Minecraft (для предметов без своей иконки). */
    protected void drawItemModel(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim, float px) {
        ItemStack stack = stackFor(spec, count);
        float s = px / 16.0F;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + (w - 16 * s) / 2.0F, y + (h - 16 * s) / 2.0F, 0);
        GlStateManager.scale(s, s, 1.0F);
        if (dim) {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 0.35F);
        }
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(stack, 0, 0);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // --- обрезка по области (для прокрутки): координаты макета переводим в пиксели окна

    protected void scissor(int x0, int y0, int x1, int y1) {
        double px0 = (offX + x0 * cs) * sf;
        double px1 = (offX + x1 * cs) * sf;
        double py0 = mc.displayHeight - (offY + y1 * cs) * sf;
        double py1 = mc.displayHeight - (offY + y0 * cs) * sf;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) Math.floor(px0), (int) Math.floor(py0), (int) Math.ceil(px1 - px0), (int) Math.ceil(py1 - py0));
    }

    protected void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    /**
     * Шкала нагрузки игрока: вес, предел без перегруза (красная отметка) и деления. {@code labelY} это строка подписи «Нагрузка»,
     * {@code scaleY} строка цифр под шкалой; сама шкала на высоте 803.
     */
    protected void drawLoadMeter(PlayerInventory inv, int x0, int x1, int labelY, int scaleY) {
        double weight = inv.totalWeight();
        double capacity = inv.carryProfile().getCapacity();
        double hard = inv.hardLimit();
        double scaleMax = Math.ceil(hard / 10.0) * 10.0;
        double perKg = (x1 - x0) / scaleMax;
        Encumbrance state = inv.encumbrance();

        // подпись, число и предел стоят на одной базовой линии (раньше большое число «съезжало» ниже подписи)
        float baseline = labelY + UiFont.regular().baselineOffset(13 * ts());
        textOnBaseline(up("ui.despitechernobyl.load"), x0, baseline, 13, C_LABEL, 0.8F, true);
        String cap = " / " + String.format(Locale.ROOT, "%.1f", capacity) + " " + I18n.format("ui.despitechernobyl.kg");
        float capW = textWidth(cap, 13, 0.0F, false);
        textOnBaseline(cap, x1 - capW, baseline, 13, C_LABEL, 0.0F, false);
        String value = String.format(Locale.ROOT, "%.1f", weight);
        int valueColor = state.getLevel() == Encumbrance.Level.NORMAL ? C_TEXT : C_RED;
        float valueW = textWidth(value, 19, 0.0F, true);
        textOnBaseline(value, x1 - capW - valueW - 4, baseline, 19, valueColor, 0.0F, true);

        // шкала из делений по 4 кг (макет v2): заполненные белые, за вместимостью красные; пустые в зоне перегруза в красную штриховку
        int barY = Math.round(baseline) + 16; // шкала на 16 пикселей ниже строки с числом, где бы эта строка ни стояла
        int barH = 11;
        int gap = 3;
        double segKg = 4.0;
        int segs = (int) Math.round(scaleMax / segKg);
        float segW = (x1 - x0) / (float) segs;
        int capX = x0 + (int) Math.round(capacity * perKg);
        for (int i = 0; i < segs; i++) {
            int a = x0 + Math.round(i * segW);
            int b = x0 + Math.round((i + 1) * segW) - gap;
            double start = i * segKg;
            boolean over = start >= capacity - 0.001;
            drawRect(a, barY, b, barY + barH, over ? 0xFF241817 : 0xFF222222);
            if (over) {
                for (int k = 0; k + barH <= b - a; k += 6) {
                    line(a + k, barY + barH, a + k + barH, barY, 1.5F, 0xFF6A2E2B);
                }
            }
            double frac = Math.max(0.0, Math.min(1.0, (weight - start) / segKg));
            if (frac > 0.0) {
                drawRect(a, barY, a + (int) Math.round((b - a) * frac), barY + barH, over ? C_RED : C_ACCENT);
            }
        }
        drawRect(capX - 1, barY - 4, capX + 1, barY + barH + 1, C_RED);
        for (double kg = 0; kg <= scaleMax + 0.001; kg += 10.0) {
            String label = String.valueOf((int) kg);
            int lx = x0 + (int) Math.round(kg * perKg);
            boolean mark = Math.abs(kg - capacity) < 5.0;
            float lw = textWidth(label, 12, 0.0F, false);
            float lxText = kg == 0 ? lx : (kg >= scaleMax - 0.001 ? lx - lw : lx - lw / 2.0F);
            text(label, lxText, scaleY, 12, mark ? C_RED : C_DIM, 0.0F, false, 0.0F);
        }
    }

    /** Строки подсказки для предмета: название, количество, размер, вес, защита и свойства. */
    protected List<String> itemTooltipLines(ItemSpec spec, int count) {
        return itemTooltipLines(spec, count, Condition.MAX);
    }

    /** То же с состоянием в процентах: для брони и оружия строка «Состояние», защита с поправкой на износ. */
    protected List<String> itemTooltipLines(ItemSpec spec, int count, float condition) {
        return itemTooltipLines(spec, count, ItemState.of(condition));
    }

    /** То же с полным состоянием: износ, ступень улучшения, пулестойкость, модификации. */
    protected List<String> itemTooltipLines(ItemSpec spec, int count, ItemState state) {
        float condition = state.getCondition();
        List<String> lines = new ArrayList<>();
        lines.add(RARITY_MARK + String.valueOf(RarityColors.of(spec.getId()).ordinal()) + stackFor(spec, 1).getDisplayName());
        String description = ItemNames.description(spec.getId(), mc.gameSettings.language);
        if (description != null) {
            lines.addAll(wrapDescription(description, 360));
        }
        if (count > 1) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.count", count));
        }
        lines.add(I18n.format("gui.despitechernobyl.inventory.tip.size", spec.getWidth(), spec.getHeight()));
        lines.add(I18n.format("gui.despitechernobyl.inventory.tip.weight", String.format(Locale.ROOT, "%.2f", spec.getWeight() * count)));
        if (spec.isRepairKit()) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.kit_uses", Repair.usesLeft(spec, condition), spec.getRepairUses()));
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.kit_repairs", I18n.format("ui.despitechernobyl.repair.class." + spec.getRepairClass())));
        } else if (spec.isDurable() || (spec.isArtifact() && (state.isStudied() || condition < Condition.MAX))) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.condition", Math.round(condition) + "%"));
            if (Condition.isBroken(condition)) {
                lines.add(spec.isArtifact()
                        ? (BAD_MARK + I18n.format("gui.despitechernobyl.inventory.tip.artifact_broken"))
                        : I18n.format("gui.despitechernobyl.inventory.tip.broken"));
            }
            if (spec.isRepairable()) {
                lines.add(I18n.format("gui.despitechernobyl.inventory.tip.repair_class", I18n.format("ui.despitechernobyl.repair.class." + spec.getRepairClass())));
            }
        }
        for (HazardType t : HazardType.values()) {
            double full = ArmorStats.protection(spec, state.withCondition(Condition.MAX), t);
            if (full > 0.0) {
                double now = ArmorStats.protection(spec, state, t);
                lines.add(I18n.format("ui.despitechernobyl.hazard." + t.name()) + " " + (int) Math.round(now)
                        + (now < full - 0.5 ? " / " + (int) Math.round(full) : ""));
            }
        }
        if (spec.isUpgradable()) {
            UpgradeRules rules = UpgradeRules.current();
            double bullet = ArmorStats.bulletResist(spec, state);
            double bulletFull = ArmorStats.bulletResist(spec, state.withCondition(Condition.MAX));
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.bullet", Math.round(bullet) + "%"
                    + (bullet < bulletFull - 0.5 ? " / " + Math.round(bulletFull) + "%" : "")));
            double bleedFull = ArmorStats.bleedProtection(spec, state.withCondition(Condition.MAX));
            if (bleedFull > 0.0) {
                double bleedNow = ArmorStats.bleedProtection(spec, state);
                lines.add(I18n.format("gui.despitechernobyl.inventory.tip.bleed_prot", Math.round(bleedNow) + "%"
                        + (bleedNow < bleedFull - 0.5 ? " / " + Math.round(bleedFull) + "%" : "")));
            }
            if (rules.getMaxGrade() > 0) {
                lines.add(I18n.format("gui.despitechernobyl.inventory.tip.grade", state.getGrade(), rules.getMaxGrade()));
            }
            UpgradeRules.ClassDef def = rules.classDef(spec.getRepairClass());
            if (def != null && def.getSlots() > 0) {
                List<String> names = new ArrayList<>();
                for (String id : state.getMods()) {
                    UpgradeRules.ModDef mod = rules.mod(id);
                    names.add(mod == null ? id : stackFor(ModItemCatalog.get().get(mod.getItemId()), 1).getDisplayName());
                }
                lines.add(I18n.format("gui.despitechernobyl.inventory.tip.mods", state.getMods().size(), def.getSlots(),
                        names.isEmpty() ? I18n.format("gui.despitechernobyl.inventory.tip.mods_none") : String.join(", ", names)));
            }
        }
        UpgradeRules.ModDef modItem = UpgradeRules.current().modForItem(spec.getId());
        if (modItem != null) {
            lines.addAll(modEffectLines(modItem));
        }
        if (spec.getRadiationCure() > 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.cure", (int) spec.getRadiationCure()));
        }
        if (spec.getUse().getToxicCure() > 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.toxic_cure", (int) spec.getUse().getToxicCure()));
        }
        if (spec.getUse().getPsiCure() > 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.psi_cure", (int) spec.getUse().getPsiCure()));
        }
        if (spec.getUse().getThermalCure() > 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.thermal_cure", (int) spec.getUse().getThermalCure()));
        }
        if (spec.getUse().getBleedCure() > 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.bleed_cure", (int) Math.round(spec.getUse().getBleedCure())));
        }
        if (spec.getHeal() > 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.heal", (int) Math.round(spec.getHeal() / 20.0 * 100.0)));
        }
        if (spec.getUse().getFoodHunger() > 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.food", (int) spec.getUse().getFoodHunger()));
        }
        if (spec.isUsable()) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.use"));
        }
        if (spec.getCapacityBonus() > 0.0) {
            lines.add(I18n.format("ui.despitechernobyl.pack.capacity", (int) spec.getCapacityBonus()));
        }
        if (spec.getStaminaBonus() > 0.0) {
            lines.add(I18n.format("ui.despitechernobyl.pack.stamina", (int) spec.getStaminaBonus()));
        }
        addArtifactLines(lines, spec, state);
        return lines;
    }

    /** Артефакт: статус изучения, эффективность, свойства с учётом масштаба и где они действуют; контейнер артефактов: сколько в нём ячеек. */
    private void addArtifactLines(List<String> lines, ItemSpec spec, ItemState state) {
        ArtifactCatalog catalog = ArtifactCatalog.current();
        ArtifactSpec artifact = catalog.get(spec.getId());
        if (artifact != null) {
            boolean ru = mc.gameSettings.language != null && mc.gameSettings.language.toLowerCase(Locale.ROOT).startsWith("ru");
            if (state != null && state.isStudied()) {
                lines.add(GOOD_MARK + I18n.format("gui.despitechernobyl.inventory.tip.artifact_studied",
                        Math.round(state.getEfficiency()) + "%"));
            } else {
                lines.add(BAD_MARK + I18n.format("gui.despitechernobyl.inventory.tip.artifact_unstudied"));
            }
            double scale = state == null ? 1.0 : state.artifactScale();
            for (ArtifactText.Line line : ArtifactText.lines(artifact, scale, ru)) {
                lines.add((line.isGood() ? GOOD_MARK : BAD_MARK) + line.getText());
            }
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.artifact_works"));
        }
        int cells = catalog.containerSlots(spec.getId());
        if (cells > 0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.artifact_cells", cells));
        }
    }

    /** Что даёт модификация, строками для подсказки (пулестойкость, защита, вес, лечение). */
    protected List<String> modEffectLines(UpgradeRules.ModDef mod) {
        List<String> lines = new ArrayList<>();
        if (mod.getBulletPoints() != 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.mod_bullet", signed(mod.getBulletPoints()) + "%"));
        }
        for (HazardType t : HazardType.values()) {
            if (mod.getProtect(t) != 0.0) {
                lines.add(I18n.format("ui.despitechernobyl.hazard." + t.name()) + " " + signed(mod.getProtect(t)));
            }
        }
        if (mod.getWeightPercent() != 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.mod_weight", signed(mod.getWeightPercent()) + "%"));
        }
        if (mod.getRegenPerSecond() > 0.0) {
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.mod_regen", String.format(Locale.ROOT, "%.1f", mod.getRegenPerSecond())));
        }
        return lines;
    }

    protected static String signed(double value) {
        String n = value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.1f", value);
        return value > 0 ? "+" + n : n;
    }

    /** Рисует подсказку рядом с курсором (координаты макета); первая строка заголовок. */
    /** Метка в начале строки подсказки: так рисуется описание предмета (ярче, чем строки с числами). */
    protected static final char DESCRIPTION_MARK = '\u0001';

    /** Режет описание на строки по словам, чтобы подсказка не получалась шире {@code maxWidth} (в точках холста). */
    protected List<String> wrapDescription(String text, float maxWidth) {
        List<String> out = new ArrayList<>();
        for (String paragraph : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && textWidth(candidate, 14, 0.0F, false) > maxWidth) {
                    out.add(DESCRIPTION_MARK + line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            out.add(DESCRIPTION_MARK + line.toString());
        }
        return out;
    }

    /** Метка в начале первой строки подсказки: следом цифра, номер редкости; название рисуется её цветом. */
    protected static final char RARITY_MARK = '\u0002';

    /** Метка в начале строки подсказки: полезное свойство (зелёное) и вредное (красное), например у артефактов. */
    protected static final char GOOD_MARK = '\u0003';
    protected static final char BAD_MARK = '\u0004';
    private static final int C_TIP_GOOD = 0xFF7BD36B;
    private static final int C_TIP_BAD = 0xFFE5645A;

    private static String plain(String line) {
        if (line.isEmpty()) {
            return line;
        }
        if (line.charAt(0) == DESCRIPTION_MARK || line.charAt(0) == GOOD_MARK || line.charAt(0) == BAD_MARK) {
            return line.substring(1);
        }
        return line.charAt(0) == RARITY_MARK && line.length() >= 2 ? line.substring(2) : line;
    }

    private static int titleColor(String line, int fallback) {
        if (line.length() >= 2 && line.charAt(0) == RARITY_MARK) {
            int index = line.charAt(1) - '0';
            Rarity[] all = Rarity.values();
            if (index > 0 && index < all.length) {
                return RarityColors.color(all[index]);
            }
        }
        return fallback;
    }

    protected void drawTooltipLines(List<String> lines, double dmx, double dmy) {
        if (lines.isEmpty()) {
            return;
        }
        float w = 0;
        for (int i = 0; i < lines.size(); i++) {
            w = Math.max(w, textWidth(plain(lines.get(i)), i == 0 ? 16 : 14, 0.0F, i == 0));
        }
        float lineH = 22 * ts();
        float h = lines.size() * lineH + 14;
        float bw = w + 24;
        float x = (float) dmx + 24;
        float y = (float) dmy + 8;
        if (x + bw > CANVAS_W - 10) {
            x = (float) dmx - bw - 12;
        }
        if (y + h > CANVAS_H - 10) {
            y = (float) CANVAS_H - 10 - h;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 400);
        box((int) x, (int) y, (int) (x + bw), (int) (y + h), 0xFF141414, 0xFF4A4A4A);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            boolean description = !line.isEmpty() && line.charAt(0) == DESCRIPTION_MARK;
            int color = i == 0 ? titleColor(line, C_TEXT) : description ? C_TEXT : C_LABEL;
            if (i > 0 && !line.isEmpty() && line.charAt(0) == GOOD_MARK) {
                color = C_TIP_GOOD;
            } else if (i > 0 && !line.isEmpty() && line.charAt(0) == BAD_MARK) {
                color = C_TIP_BAD;
            }
            text(plain(line), x + 12, y + 8 + i * lineH, i == 0 ? 16 : 14, color, 0.0F, i == 0, 0.0F);
        }
        GlStateManager.popMatrix();
    }
}
