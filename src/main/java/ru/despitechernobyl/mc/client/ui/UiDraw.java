package ru.despitechernobyl.mc.client.ui;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

/**
 * Простые фигуры для HUD и экранов макета v2: залитые многоугольники, линии, скошенные углы, диагональная штриховка. Координаты те же,
 * что у {@code Gui.drawRect} (нынешняя матрица). Цвет в формате ARGB.
 */
public final class UiDraw {

    private UiDraw() {
    }

    /** Выпуклый многоугольник заливкой (вершины x0, y0, x1, y1, ...). */
    public static void polygon(int color, float... xy) {
        float a = (color >>> 24 & 255) / 255.0F;
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull(); // порядок обхода вершин произвольный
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
            GlStateManager.enableCull(); // вернуть как было: другие рисовальщики экранов от этого состояния зависят
        }
        GlStateManager.enableTexture2D();
    }

    /** Прямая линия заданной толщины. */
    public static void line(float x0, float y0, float x1, float y1, float thickness, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy / len * thickness / 2.0F;
        float ny = dx / len * thickness / 2.0F;
        polygon(color, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny);
    }

    /** Многоугольник по вертикальным границам [minX, maxX] (отсечение Сазерленда: подходит для выпуклых фигур). */
    private static float[] clipX(float[] poly, float minX, float maxX) {
        float[] cur = poly;
        for (int side = 0; side < 2; side++) {
            float edge = side == 0 ? minX : maxX;
            boolean keepGreater = side == 0;
            float[] out = new float[cur.length * 2 + 4];
            int n = 0;
            int count = cur.length / 2;
            for (int i = 0; i < count; i++) {
                float ax = cur[2 * i];
                float ay = cur[2 * i + 1];
                float bx = cur[2 * ((i + 1) % count)];
                float by = cur[2 * ((i + 1) % count) + 1];
                boolean ain = keepGreater ? ax >= edge : ax <= edge;
                boolean bin = keepGreater ? bx >= edge : bx <= edge;
                if (ain) {
                    out[n++] = ax;
                    out[n++] = ay;
                }
                if (ain != bin) {
                    float t = (edge - ax) / (bx - ax);
                    out[n++] = edge;
                    out[n++] = ay + (by - ay) * t;
                }
            }
            cur = java.util.Arrays.copyOf(out, n);
            if (n < 6) {
                return cur;
            }
        }
        return cur;
    }

    /**
     * Диагональные полосы в прямоугольнике (предупреждающая штриховка): фон {@code back}, полосы цвета {@code stripe} шириной {@code stripeW}
     * с шагом {@code pitch}, наклон 45 градусов вправо вверх. Всё обрезано по прямоугольнику.
     */
    public static void hatch(float x0, float y0, float x1, float y1, float pitch, float stripeW, int back, int stripe) {
        net.minecraft.client.gui.Gui.drawRect(Math.round(x0), Math.round(y0), Math.round(x1), Math.round(y1), back);
        float h = y1 - y0;
        for (float x = x0 - h; x < x1; x += pitch) {
            float[] quad = {x, y1, x + stripeW, y1, x + stripeW + h, y0, x + h, y0};
            float[] clipped = clipX(quad, x0, x1);
            if (clipped.length >= 6) {
                polygon(stripe, clipped);
            }
        }
    }
}
