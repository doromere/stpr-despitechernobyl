package ru.despitechernobyl.mc.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;

/**
 * Геометрия и палитра нового HUD v3 по авторским макетам (art/ui/new_VIEW.png, 1920x1080):
 * глубокий полупрозрачный графит (#1E1E1E, alpha 224 / ~88%), чёткий 1px контур (#727272, alpha 225),
 * скошенные углы, трапециевидные вырезы и 4-секционные шкалы.
 */
public final class HudV3Draw {

    public static final double CANVAS_W = 1920.0;
    public static final double CANVAS_H = 1080.0;

    /** Правый и нижний отступ на холсте 1920x1080 (из new_VIEW.png: x1=1872, y1=1032). */
    public static final int RIGHT_MARGIN = 48;
    public static final int BOTTOM_MARGIN = 48;

    public static final int C_BG = 0xE01E1E1E;
    public static final int C_EDGE = 0xE1727272;
    public static final int C_TRACK = 0xFF121212;
    public static final int C_TRACK_TICK = 0xFF0A0A0A;
    public static final int C_TRACK_END = 0x66949494;
    public static final int C_TEXT = 0xFFEAEAEA;
    public static final int C_MUTED = 0xFF8A8A8A;
    public static final int C_DIM = 0xFF666666;

    /** Цвета уровней заражения (строго по new_miniicons_color.png и new_zaraz.png). */
    public static final int C_LVL_1 = 0xFFE0E0E0; // Ур. 1 • СЛАБОЕ (белый)
    public static final int C_LVL_2 = 0xFFD8A838; // Ур. 2 • ОПАСНО (жёлтый)
    public static final int C_LVL_3 = 0xFFD04C4C; // Ур. 3 • КРИТИЧЕСКОЕ (красный)

    public static final int C_HEALTH = 0xFFC74C4C;
    public static final int C_HEALTH_TRAIL = 0xFF7D3030;
    public static final int C_STAMINA = 0xFF4C84C8;
    public static final int C_STAMINA_TIRED = 0xFFB88438;
    public static final int C_STAMINA_LOCKED = 0xFF0B0B0B;

    public static final int C_STATUS_GREEN = 0xFF5FB86A;
    public static final int C_STATUS_WHITE = 0xFFE0E0E0;
    public static final int C_STATUS_YELLOW = 0xFFD8A838;
    public static final int C_STATUS_RED = 0xFFD04C4C;

    private static final String DIR = "textures/gui/hud_new/";
    public static final ResourceLocation ICON_HEART = tex("heart");
    public static final ResourceLocation ICON_BOLT = tex("bolt");
    public static final ResourceLocation ICON_FOOD = tex("food");
    public static final ResourceLocation ICON_WATER = tex("water");
    public static final ResourceLocation ICON_WEIGHT = tex("weight");
    public static final ResourceLocation ICON_BLEED = tex("bleed");
    public static final ResourceLocation ICON_FIRE_SINGLE = tex("fire_single");
    public static final ResourceLocation ICON_FIRE_AUTO = tex("fire_auto");
    public static final ResourceLocation ICON_HAZARD_RAD = tex("hazard_rad");
    public static final ResourceLocation ICON_HAZARD_CHEM = tex("hazard_chem");
    public static final ResourceLocation ICON_HAZARD_PSI = tex("hazard_psi");
    public static final ResourceLocation ICON_HAZARD_THERM = tex("hazard_therm");
    public static final ResourceLocation ICON_SLOT_MEDKIT = tex("slot_medkit");
    public static final ResourceLocation ICON_SLOT_BANDAGE = tex("slot_bandage");
    public static final ResourceLocation ICON_SLOT_ANTIRAD = tex("slot_antirad");
    public static final ResourceLocation ICON_SLOT_STIM = tex("slot_stim");
    public static final ResourceLocation ICON_SLOT_FOOD = tex("slot_food");
    public static final ResourceLocation ICON_UVED_PDA = tex("uved_pda");
    public static final ResourceLocation ICON_UVED_QUEST = tex("uved_quest");
    public static final ResourceLocation ICON_SQUAD_PERSON = tex("squad_person");
    public static final ResourceLocation ICON_SQUAD_MIC_SPEAKING = tex("squad_mic_speaking");
    public static final ResourceLocation ICON_SQUAD_MIC_IDLE = tex("squad_mic_idle");
    public static final ResourceLocation ICON_SQUAD_MIC_MUTED = tex("squad_mic_muted");
    public static final ResourceLocation ICON_RADIAL_WATER = tex("radial_water");
    public static final ResourceLocation ICON_RADIAL_GRENADE = tex("radial_grenade");
    public static final ResourceLocation ICON_RADIAL_BOLT = tex("radial_bolt");

    private HudV3Draw() {
    }

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(Reference.MOD_ID, DIR + name + ".png");
    }

    public static int withAlpha(int argb, double alpha) {
        int a = (int) Math.round((argb >>> 24) * Math.max(0.0, Math.min(1.0, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static int hazardLevelColor(int tier) {
        if (tier >= 3) {
            return C_LVL_3;
        }
        if (tier == 2) {
            return C_LVL_2;
        }
        return C_LVL_1;
    }

    /**
     * Заливает и обводит многоугольник (в том числе невыпуклый с вырезами — через триангуляцию от центральной точки,
     * корректную для всех звёздчатых рамок HUD v3).
     */
    public static void drawNotchedShape(float cx, float cy, float[] poly, int fillColor, int edgeColor) {
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

        int n = poly.length / 2;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();

        // 1. Заливка (веер треугольников из центра)
        float fa = (fillColor >>> 24 & 255) / 255.0F;
        float fr = (fillColor >> 16 & 255) / 255.0F;
        float fg = (fillColor >> 8 & 255) / 255.0F;
        float fb = (fillColor & 255) / 255.0F;
        buf.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            buf.pos(cx, cy, 0.0).color(fr, fg, fb, fa).endVertex();
            buf.pos(poly[2 * i], poly[2 * i + 1], 0.0).color(fr, fg, fb, fa).endVertex();
            buf.pos(poly[2 * j], poly[2 * j + 1], 0.0).color(fr, fg, fb, fa).endVertex();
        }
        tess.draw();

        // 2. Тонкий 1px контур по периметру
        float ea = (edgeColor >>> 24 & 255) / 255.0F;
        float er = (edgeColor >> 16 & 255) / 255.0F;
        float eg = (edgeColor >> 8 & 255) / 255.0F;
        float eb = (edgeColor & 255) / 255.0F;
        GL11.glLineWidth(1.0F);
        buf.begin(GL11.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < n; i++) {
            buf.pos(poly[2 * i], poly[2 * i + 1], 0.0).color(er, eg, eb, ea).endVertex();
        }
        tess.draw();

        if (cull) {
            GlStateManager.enableCull();
        }
        GlStateManager.enableTexture2D();
    }

    /** Панель здоровья и выносливости 273x116 (new_stamina_health.png): 4 скошенных угла + 4 выреза по центрам сторон. */
    public static void drawStaminaHealthFrame(double alpha) {
        float w = 273.0F, h = 116.0F;
        float[] poly = {
                5, 0,   116, 0,   120, 4,   153, 4,   157, 0,   w - 5, 0,
                w, 5,   w, 49,    w - 4, 53, w - 4, 63, w, 67,  w, h - 5,
                w - 5, h, 157, h, 153, h - 4, 120, h - 4, 116, h, 5, h,
                0, h - 5, 0, 67,  4, 63,    4, 53,    0, 49,    0, 5
        };
        drawNotchedShape(w * 0.5F, h * 0.5F, poly, withAlpha(C_BG, alpha), withAlpha(C_EDGE, alpha));
    }

    /** Панель патронов 212x76 (new_amuniton.png): большой скос слева снизу + вырезы сверху и снизу. */
    public static void drawAmmoFrame(double alpha) {
        float w = 212.0F, h = 76.0F;
        float[] poly = {
                5, 0,   115, 0,   119, 4,   151, 4,   155, 0,   w - 5, 0,
                w, 5,   w, h - 5, w - 5, h,
                103, h, 99, h - 4, 57, h - 4, 53, h,  11, h,
                0, h - 11, 0, 5
        };
        drawNotchedShape(w * 0.5F, h * 0.5F, poly, withAlpha(C_BG, alpha), withAlpha(C_EDGE, alpha));
    }

    /** Карточка заражения 273x64 (new_zaraz.png / new_himhazard.png / new_thermohazard.png). */
    public static void drawHazardCardFrame(double alpha) {
        float w = 273.0F, h = 64.0F;
        float[] poly = {
                5, 0,   116, 0,   120, 4,   153, 4,   157, 0,   w - 5, 0,
                w, 5,   w, h - 5, w - 5, h, 9, h,
                0, h - 9, 0, 5
        };
        drawNotchedShape(w * 0.5F, h * 0.5F, poly, withAlpha(C_BG, alpha), withAlpha(C_EDGE, alpha));
    }

    /** Октагон 36x36 для значков статусов и мини-иконок заражений (new_status.png / new_miniicons.png). */
    public static void drawTileFrame(float x, float y, float size, double alpha) {
        float c = size >= 48.0F ? 5.0F : 4.0F;
        float[] poly = {
                x + c, y, x + size - c, y,
                x + size, y + c, x + size, y + size - c,
                x + size - c, y + size, x + c, y + size,
                x, y + size - c, x, y + c
        };
        drawNotchedShape(x + size * 0.5F, y + size * 0.5F, poly, withAlpha(C_BG, alpha), withAlpha(C_EDGE, alpha));
    }

    /** Карточка уведомления HUD v3 (new_uved.png): скос правого верхнего и левого нижнего углов. */
    public static void drawNotificationFrame(float w, float h, double alpha) {
        float cut = 6.0F;
        float[] poly = {
                0, 0,  w - cut, 0,  w, cut,
                w, h,  cut, h,  0, h - cut
        };
        drawNotchedShape(w * 0.5F, h * 0.5F, poly, withAlpha(C_BG, alpha), withAlpha(C_EDGE, alpha));
    }

    /**
     * Крупная панель экрана HUD v3 (new_invent.png / new_loot.png):
     * 4 скошенных угла + декоративные трапециевидные вырезы на указанных сторонах.
     */
    public static void drawPanelFrame(float x0, float y0, float x1, float y1,
                                      boolean notchTop, boolean notchBottom, boolean notchRight, double alpha) {
        float c = 10.0F;
        float d = 4.0F;
        float nHalf = Math.min(28.0F, (x1 - x0) * 0.10F);
        float nHalfY = Math.min(24.0F, (y1 - y0) * 0.08F);
        float mx = (x0 + x1) * 0.5F;
        float my = (y0 + y1) * 0.5F;
        java.util.List<Float> pts = new java.util.ArrayList<>(36);
        // Верхняя грань (слева направо)
        pts.add(x0 + c); pts.add(y0);
        if (notchTop) {
            pts.add(mx - nHalf - d); pts.add(y0);
            pts.add(mx - nHalf); pts.add(y0 + d);
            pts.add(mx + nHalf); pts.add(y0 + d);
            pts.add(mx + nHalf + d); pts.add(y0);
        }
        pts.add(x1 - c); pts.add(y0);
        // Правая грань (сверху вниз)
        pts.add(x1); pts.add(y0 + c);
        if (notchRight) {
            pts.add(x1); pts.add(my - nHalfY - d);
            pts.add(x1 - d); pts.add(my - nHalfY);
            pts.add(x1 - d); pts.add(my + nHalfY);
            pts.add(x1); pts.add(my + nHalfY + d);
        }
        pts.add(x1); pts.add(y1 - c);
        // Нижняя грань (справа налево)
        pts.add(x1 - c); pts.add(y1);
        if (notchBottom) {
            pts.add(mx + nHalf + d); pts.add(y1);
            pts.add(mx + nHalf); pts.add(y1 - d);
            pts.add(mx - nHalf); pts.add(y1 - d);
            pts.add(mx - nHalf - d); pts.add(y1);
        }
        pts.add(x0 + c); pts.add(y1);
        // Левая грань (снизу вверх)
        pts.add(x0); pts.add(y1 - c);
        pts.add(x0); pts.add(y0 + c);

        float[] poly = new float[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            poly[i] = pts.get(i);
        }
        drawNotchedShape(mx, my, poly, withAlpha(C_BG, alpha), withAlpha(C_EDGE, alpha));
    }

    /**
     * Тонкая 4-секционная полоса (как в new_stamina_health.png и new_zaraz.png):
     * непрерывное заполнение, след потери, закрытая часть и 3 тёмных разделителя (25%, 50%, 75%).
     */
    public static void drawQuadBar(int x, int y, int w, int h, double fill, double trail, double lockedFrom,
                                   int fillColor, int trailColor, double alpha) {
        double f = Math.max(0.0, Math.min(1.0, fill));
        double t = Math.max(f, Math.min(1.0, trail));
        double lock = Math.max(0.0, Math.min(1.0, lockedFrom));

        // Трек фона
        Gui.drawRect(x, y, x + w, y + h, withAlpha(C_TRACK, alpha));
        if (lock < 0.999) {
            int lx = x + (int) Math.round(w * lock);
            Gui.drawRect(lx, y, x + w, y + h, withAlpha(C_STAMINA_LOCKED, alpha));
        }
        // След потери
        int tx = x + (int) Math.round(w * t);
        int fx = x + (int) Math.round(w * f);
        if (tx > fx) {
            Gui.drawRect(fx, y, tx, y + h, withAlpha(trailColor, alpha));
        }
        // Основное заполнение
        if (fx > x) {
            Gui.drawRect(x, y, fx, y + h, withAlpha(fillColor, alpha));
        }
        // 3 разделителя на 25%, 50%, 75%
        int tickCol = withAlpha(C_TRACK_TICK, alpha);
        for (int i = 1; i <= 3; i++) {
            int sx = x + (int) Math.round(w * (i * 0.25));
            Gui.drawRect(sx, y, sx + 2, y + h, tickCol);
        }
        // Небольшая концевая засечка справа (как на макете)
        Gui.drawRect(x + w + 1, y - 2, x + w + 2, y + h + 2, withAlpha(C_TRACK_END, alpha));
    }

    /** Рисует белую альфа-иконку с перекраской в ARGB. */
    public static void drawIcon(ResourceLocation texture, float x, float y, float w, float h, int argb) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        GlStateManager.color(r, g, b, a);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buf.pos(x, y + h, 0.0).tex(0.0, 1.0).endVertex();
        buf.pos(x + w, y + h, 0.0).tex(1.0, 1.0).endVertex();
        buf.pos(x + w, y, 0.0).tex(1.0, 0.0).endVertex();
        buf.pos(x, y, 0.0).tex(0.0, 0.0).endVertex();
        tess.draw();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
