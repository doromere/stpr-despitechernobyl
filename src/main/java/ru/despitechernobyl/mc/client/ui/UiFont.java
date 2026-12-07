package ru.despitechernobyl.mc.client.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Чёткий шрифт для наших экранов. Буквы рисуются из файла шрифта (IBM Plex Mono, лицензия OFL) в большую текстуру-атлас
 * один раз и дальше масштабируются плавно, поэтому текст не «пикселится» при любом размере.
 * Размер текста задаётся в пикселях макета (холст 1920×1080).
 */
@SideOnly(Side.CLIENT)
public final class UiFont {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final int ATLAS_SIZE = 1024;
    private static final int GLYPH_PX = 48; // размер букв в атласе
    private static final int PAD = 3;
    private static final String EXTRA = "№«»—–−·°×±…•▪₽↑↓←→∞✓%+-=/\\()[]{}<>:;,.!?'\"&@#$*_|~^`";

    private static UiFont regular;
    private static UiFont bold;

    private static final class Glyph {
        float u0;
        float v0;
        float u1;
        float v1;
        float advance; // в пикселях атласа
        float cellW;
        float cellH;
    }

    private final String resource;
    private final boolean isBold;
    private final Map<Character, Glyph> glyphs = new HashMap<>();
    private DynamicTexture texture;
    private float ascent;
    private float capHeight; // высота заглавных букв в пикселях атласа

    private UiFont(String resource, boolean isBold) {
        this.resource = resource;
        this.isBold = isBold;
    }

    /** Имя семейства шрифта из настроек: inter (по умолчанию) или ibmplexmono. */
    private static String family() {
        return "ibmplexmono".equalsIgnoreCase(ModConfig.ui.font) ? "IBMPlexMono" : "Inter";
    }

    public static synchronized UiFont regular() {
        String file = family() + "-Regular.ttf";
        if (regular == null || !regular.resource.equals(file)) {
            if (regular != null) {
                regular.release();
            }
            regular = new UiFont(file, false);
        }
        return regular;
    }

    public static synchronized UiFont bold() {
        String file = family() + "-Bold.ttf";
        if (bold == null || !bold.resource.equals(file)) {
            if (bold != null) {
                bold.release();
            }
            bold = new UiFont(file, true);
        }
        return bold;
    }

    private void release() {
        if (texture != null) {
            texture.deleteGlTexture();
            texture = null;
        }
    }

    private Font loadFont(String fileName) {
        try (InputStream in = UiFont.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/fonts/" + fileName)) {
            if (in != null) {
                return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(Font.PLAIN, (float) GLYPH_PX);
            }
        } catch (Exception e) {
            LOG.warn("UI font {} could not be loaded, using the system monospaced font", fileName, e);
        }
        return new Font(Font.MONOSPACED, isBold ? Font.BOLD : Font.PLAIN, GLYPH_PX);
    }

    /** Строит атлас при первом использовании (нужен поток рисования OpenGL). */
    private void ensureBuilt() {
        if (texture != null) {
            return;
        }
        Font font = loadFont(resource);
        // Встроенный запасной шрифт (IBMPlexMono содержит ₽, ↑, ↓, ←, →, ∞, ✓, которых нет в subset Inter)
        String fallbackName = "IBMPlexMono-" + (isBold ? "Bold.ttf" : "Regular.ttf");
        Font fallback = fallbackName.equals(resource) ? null : loadFont(fallbackName);
        Font sysFallback = new Font(Font.SANS_SERIF, isBold ? Font.BOLD : Font.PLAIN, GLYPH_PX);

        BufferedImage image = new BufferedImage(ATLAS_SIZE, ATLAS_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setFont(font);
        g.setColor(Color.WHITE);
        FontMetrics fm = g.getFontMetrics();
        ascent = fm.getAscent();
        capHeight = (float) font.createGlyphVector(g.getFontRenderContext(), "H").getVisualBounds().getHeight();
        int cellH = fm.getAscent() + fm.getDescent() + 2 * PAD;
        int x = 0;
        int y = 0;
        for (char c : alphabet()) {
            Font drawFont = font.canDisplay(c)
                    ? font
                    : (fallback != null && fallback.canDisplay(c) ? fallback : sysFallback);
            g.setFont(drawFont);
            FontMetrics cfm = g.getFontMetrics(drawFont);
            int adv = Math.max(1, cfm.charWidth(c));
            int cellW = adv + 2 * PAD;
            if (x + cellW > ATLAS_SIZE) {
                x = 0;
                y += cellH;
            }
            if (y + cellH > ATLAS_SIZE) {
                break;
            }
            g.drawString(String.valueOf(c), x + PAD, y + PAD + fm.getAscent());
            Glyph gl = new Glyph();
            gl.u0 = x / (float) ATLAS_SIZE;
            gl.v0 = y / (float) ATLAS_SIZE;
            gl.u1 = (x + cellW) / (float) ATLAS_SIZE;
            gl.v1 = (y + cellH) / (float) ATLAS_SIZE;
            gl.advance = adv;
            gl.cellW = cellW;
            gl.cellH = cellH;
            glyphs.put(c, gl);
            x += cellW;
        }
        g.dispose();
        texture = new DynamicTexture(image);
        GlStateManager.bindTexture(texture.getGlTextureId());
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    private static char[] alphabet() {
        StringBuilder sb = new StringBuilder();
        for (char c = 32; c < 127; c++) {
            sb.append(c);
        }
        for (char c = 0x410; c <= 0x44F; c++) {
            sb.append(c);
        }
        sb.append('Ё').append('ё').append(EXTRA);
        return sb.toString().toCharArray();
    }

    private Glyph glyph(char c) {
        Glyph g = glyphs.get(c);
        return g != null ? g : glyphs.get('?');
    }

    private static float snapK;
    private static float snapOX;
    private static float snapOY;
    private static Object snapOwner;

    /**
     * Включает привязку букв к пикселям экрана для окна {@code owner}: {@code k} это пикселей экрана на точку холста,
     * {@code offX}, {@code offY} сдвиг холста в пикселях экрана. Действует, только пока это окно открыто.
     */
    public static void setPixelSnap(Object owner, float k, float offX, float offY) {
        snapOwner = owner;
        snapK = k;
        snapOX = offX;
        snapOY = offY;
    }

    /** Ширина текста в пикселях макета. {@code spacing} добавляется между буквами. */
    public float width(String text, float size, float spacing) {
        ensureBuilt();
        float scale = size / GLYPH_PX;
        float w = 0;
        for (int i = 0; i < text.length(); i++) {
            Glyph g = glyph(text.charAt(i));
            if (g != null) {
                w += g.advance * scale + (i + 1 < text.length() ? spacing : 0);
            }
        }
        return w;
    }

    /** Рисует текст: (x, y) это левый верхний угол строки, {@code size} высота шрифта в пикселях макета, цвет в формате ARGB. */
    public void draw(String text, float x, float y, float size, int argb, float spacing) {
        ensureBuilt();
        float scale = size / GLYPH_PX;
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float gr = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        GlStateManager.color(r, gr, b, a == 0.0F ? 1.0F : a);
        GlStateManager.bindTexture(texture.getGlTextureId());
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        float pen = x;
        for (int i = 0; i < text.length(); i++) {
            Glyph g = glyph(text.charAt(i));
            if (g == null) {
                continue;
            }
            float inkX = pen;
            float inkY = y;
            if (snapK > 0 && Minecraft.getMinecraft().currentScreen == snapOwner) {
                // каждую букву ставим на целый пиксель экрана: в маленьком окне буквы иначе размываются и стоят неровно
                inkX = (Math.round(pen * snapK + snapOX) - snapOX) / snapK;
                inkY = (Math.round(y * snapK + snapOY) - snapOY) / snapK;
            }
            float x0 = inkX - PAD * scale;
            float y0 = inkY - PAD * scale;
            float x1 = x0 + g.cellW * scale;
            float y1 = y0 + g.cellH * scale;
            buf.pos(x0, y1, 0).tex(g.u0, g.v1).endVertex();
            buf.pos(x1, y1, 0).tex(g.u1, g.v1).endVertex();
            buf.pos(x1, y0, 0).tex(g.u1, g.v0).endVertex();
            buf.pos(x0, y0, 0).tex(g.u0, g.v0).endVertex();
            pen += g.advance * scale + spacing;
        }
        tess.draw();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Расстояние от верха строки до базовой линии (на ней стоят буквы и цифры) при размере {@code size}. Нужно, чтобы выровнять тексты разного размера по одной линии. */
    public float baselineOffset(float size) {
        ensureBuilt();
        return ascent * size / GLYPH_PX;
    }

    /**
     * Рисует текст так, чтобы заглавные буквы и цифры были по центру по вертикали вокруг {@code yMiddle}
     * (и по горизонтали вокруг {@code xCenter}). Нужно для значков и цифр в рамках.
     */
    public void drawMiddle(String text, float xCenter, float yMiddle, float size, int argb, float spacing) {
        ensureBuilt();
        float scale = size / GLYPH_PX;
        float top = yMiddle - (ascent - capHeight / 2.0F) * scale;
        draw(text, xCenter - width(text, size, spacing) / 2.0F, top, size, argb, spacing);
    }

    public void drawRight(String text, float xRight, float y, float size, int argb, float spacing) {
        draw(text, xRight - width(text, size, spacing), y, size, argb, spacing);
    }

    public void drawCentered(String text, float xCenter, float y, float size, int argb, float spacing) {
        draw(text, xCenter - width(text, size, spacing) / 2.0F, y, size, argb, spacing);
    }
}
