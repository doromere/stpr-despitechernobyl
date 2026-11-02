package ru.despitechernobyl.mc.client.anomaly;

import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Проходы «света» аномалий (Электра, Жарка) поверх кадра мира: копируем цвет (и глубину) кадра в текстуры и перерисовываем кадр через {@link AnomalyLightShader}.
 * Сначала проход света и затемнения (до молний, чтобы молнии не темнели), потом проход свечения (после молний, чтобы они засияли): свечение
 * считается только от разницы между кадром с молниями и кадром без них, поэтому яркое небо или облака не светятся.
 */
@SideOnly(Side.CLIENT)
final class AnomalyLightPost {

    /** Параметры одного прохода. Не нужные для режима поля игнорируются. */
    static final class Params {
        int mode;
        double centerU;
        double centerV;
        double[] centerEye = new double[3];
        double[] proj = new double[4];
        double lightRadius;
        double light;
        double dark;
        double bloom;
        double bloomPx;
        double regionPx;
        /** Цвет света на поверхностях и цвет свечения (0..1 по каналам). По умолчанию голубой, как у электричества. */
        double[] tint = {0.55, 0.72, 1.0};
        double[] bloomTint = {0.6, 0.78, 1.0};
        /**
         * Часть кадра, которую обрабатывает проход: {x0, y0, x1, y1} в пикселях (правая и верхняя границы не включаются), {@code null} это весь кадр.
         * Вне прямоугольника проход всё равно ничего не менял бы (там свет и свечение нулевые), поэтому картинка та же, а работы меньше.
         */
        int[] rect;
    }

    /** Прямоугольник по крайним точкам на экране (с запасом {@code margin} пикселей), обрезанный по кадру. */
    static int[] rectFromBounds(double minX, double minY, double maxX, double maxY, int w, int h, double margin) {
        int x0 = (int) Math.max(0, Math.floor(minX - margin));
        int y0 = (int) Math.max(0, Math.floor(minY - margin));
        int x1 = (int) Math.min(w, Math.ceil(maxX + margin));
        int y1 = (int) Math.min(h, Math.ceil(maxY + margin));
        return new int[] {x0, y0, Math.max(x0, x1), Math.max(y0, y1)};
    }

    /** Пустой ли прямоугольник (нечего обрабатывать). {@code null} (весь кадр) не пуст. */
    static boolean isEmpty(int[] r) {
        return r != null && (r[2] <= r[0] || r[3] <= r[1]);
    }

    /** Прямоугольник того же центра, расширенный на {@code px} пикселей со всех сторон (читаем соседние пиксели при размытии). */
    static int[] expand(int[] r, int px, int w, int h) {
        if (r == null) {
            return null;
        }
        return new int[] {Math.max(0, r[0] - px), Math.max(0, r[1] - px), Math.min(w, r[2] + px), Math.min(h, r[3] + px)};
    }

    /** Квадрат со стороной 2 {@code radiusPx} вокруг центра {@code p} на экране (там, где может быть свечение). */
    static int[] squareAround(Params p, double radiusPx, int w, int h, double margin) {
        double cx = p.centerU * w;
        double cy = p.centerV * h;
        return rectFromBounds(cx - radiusPx, cy - radiusPx, cx + radiusPx, cy + radiusPx, w, h, margin);
    }

    /**
     * Прямоугольник экрана, в который целиком попадает шар радиуса {@code radius} вокруг {@code p.centerEye} (после {@link #fillCenter}). Берём
     * восемь углов описанного куба и проецируем их: это с запасом накрывает шар. {@code null}, если шар подходит к камере (ближе 0.3 блока
     * спереди): тогда считаем весь кадр.
     */
    static int[] sphereRect(Params p, double radius, float[] pr, int w, int h, double margin) {
        double ex = p.centerEye[0];
        double ey = p.centerEye[1];
        double ez = p.centerEye[2];
        if (ez + radius > -0.3) {
            return null;
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            double x = ex + ((i & 1) == 0 ? -radius : radius);
            double y = ey + ((i & 2) == 0 ? -radius : radius);
            double z = ez + ((i & 4) == 0 ? -radius : radius);
            double cw = pr[3] * x + pr[7] * y + pr[11] * z + pr[15];
            if (cw < 0.1) {
                return null;
            }
            double nx = (pr[0] * x + pr[4] * y + pr[8] * z + pr[12]) / cw;
            double ny = (pr[1] * x + pr[5] * y + pr[9] * z + pr[13]) / cw;
            double sx = (nx * 0.5 + 0.5) * w;
            double sy = (ny * 0.5 + 0.5) * h;
            minX = Math.min(minX, sx);
            maxX = Math.max(maxX, sx);
            minY = Math.min(minY, sy);
            maxY = Math.max(maxY, sy);
        }
        return rectFromBounds(minX, minY, maxX, maxY, w, h, margin);
    }

    /** Куда копировать кадр: основной (кадр для света и свечения) или опорный (кадр без молний: из разницы получается «только молнии»). */
    static final int SCENE = 0;
    static final int BASE = 1;

    /**
     * Считает положение точки мира {@code (x, y, z)} (обычно ядро аномалии) в координатах камеры и на экране (0..1) и кладёт в {@code p}.
     * Ложь, если точка за спиной камеры. {@code (px, py, pz)} это положение ног наблюдателя: вершины мира рисуются относительно ног, а в видовой
     * матрице уже есть смещение на высоту глаз.
     */
    static boolean fillCenter(Params p, double x, double y, double z, float[] mv, float[] pr, double px, double py, double pz) {
        double dx = x - px;
        double dy = y - py;
        double dz = z - pz;
        double ex = mv[0] * dx + mv[4] * dy + mv[8] * dz + mv[12];
        double ey = mv[1] * dx + mv[5] * dy + mv[9] * dz + mv[13];
        double ez = mv[2] * dx + mv[6] * dy + mv[10] * dz + mv[14];
        p.centerEye[0] = ex;
        p.centerEye[1] = ey;
        p.centerEye[2] = ez;
        double cw = pr[3] * ex + pr[7] * ey + pr[11] * ez + pr[15];
        if (cw < 0.05) {
            p.centerU = 0.5;
            p.centerV = 0.5;
            return false;
        }
        p.centerU = ((pr[0] * ex + pr[4] * ey + pr[8] * ez + pr[12]) / cw) * 0.5 + 0.5;
        p.centerV = ((pr[1] * ex + pr[5] * ey + pr[9] * ez + pr[13]) / cw) * 0.5 + 0.5;
        return true;
    }

    private static int sceneTexture = -1;
    private static int baseTexture = -1;
    private static int depthTexture = -1;
    private static int texW;
    private static int texH;

    private AnomalyLightPost() {
    }

    /** Копирует цвет кадра в текстуру {@code target} ({@link #SCENE} или {@link #BASE}) и, если {@code withDepth}, глубину. */
    static void capture(int w, int h, int target, boolean withDepth) {
        capture(w, h, target, withDepth, null);
    }

    /** То же, но копирует только прямоугольник {@code rect} ({@code null} весь кадр): остальное проход не читает. */
    static void capture(int w, int h, int target, boolean withDepth, int[] rect) {
        if (isEmpty(rect)) {
            return;
        }
        if (sceneTexture < 0) {
            sceneTexture = GlStateManager.generateTexture();
            baseTexture = GlStateManager.generateTexture();
            depthTexture = GlStateManager.generateTexture();
            texW = 0;
        }
        if (texW != w || texH != h) {
            for (int tex : new int[] {sceneTexture, baseTexture}) {
                GlStateManager.bindTexture(tex);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                setupTexture(GL11.GL_LINEAR);
            }
            GlStateManager.bindTexture(depthTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, (ByteBuffer) null);
            setupTexture(GL11.GL_NEAREST);
            texW = w;
            texH = h;
        }
        int x0 = rect == null ? 0 : rect[0];
        int y0 = rect == null ? 0 : rect[1];
        int cw = rect == null ? w : rect[2] - rect[0];
        int ch = rect == null ? h : rect[3] - rect[1];
        GlStateManager.bindTexture(target == BASE ? baseTexture : sceneTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x0, y0, x0, y0, cw, ch);
        if (withDepth) {
            GlStateManager.bindTexture(depthTexture);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x0, y0, x0, y0, cw, ch);
        }
    }

    /** Цвет читаем с плавной фильтрацией (для свечения), глубину без неё (нужны точные числа). */
    private static void setupTexture(int filter) {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    /**
     * Свечение (режим 1) считаем в уменьшенном разрешении (по умолчанию в четверти по каждой стороне): оно размытое (радиус размытия около 2%
     * высоты экрана), а читает шейдер много (56 выборок из двух текстур на пиксель), так что в 1/16 пикселей это в разы дешевле, а глазу разницы нет
     * (проверено по кадрам: отличие от полного разрешения 0.03–0.5 уровня из 255 при самом эффекте до 20–37 уровней). Запасной вариант (как раньше, в
     * полном разрешении) включается параметром запуска {@code -Ddespitechernobyl.bloomFull=true}: для сравнения кадров.
     */
    private static final boolean FULL_RES_BLOOM = Boolean.getBoolean("despitechernobyl.bloomFull");
    /** Во сколько раз картинка свечения меньше кадра по каждой стороне (по умолчанию 4: четверть; 2: половина). Для сравнения кадров: {@code -Ddespitechernobyl.bloomDiv=4}. */
    private static final int BLOOM_DIV = Math.max(1, Math.min(8, Integer.getInteger("despitechernobyl.bloomDiv", 4)));

    private static Framebuffer halfFb;

    /** Один проход шейдера поверх кадра (внутри {@code p.rect}): результат заменяет кадр (в режиме 0) или добавляет свечение (в режиме 1). */
    static void run(int w, int h, Params p) {
        if (isEmpty(p.rect)) {
            return;
        }
        if (p.mode == 1 && !FULL_RES_BLOOM) {
            runBloomHalf(w, h, p);
            return;
        }
        double[] q = p.rect == null ? new double[] {0.0, 0.0, w, h} : new double[] {p.rect[0], p.rect[1], p.rect[2], p.rect[3]};
        shaderPass(w, h, p, w, h, false, q);
    }

    /** Свечение в половинном разрешении: считаем добавку в маленькую текстуру, потом добавляем её к кадру (с плавным растяжением). */
    private static void runBloomHalf(int w, int h, Params p) {
        Minecraft mc = Minecraft.getMinecraft();
        int hw = (w + BLOOM_DIV - 1) / BLOOM_DIV;
        int hh = (h + BLOOM_DIV - 1) / BLOOM_DIV;
        if (halfFb == null || halfFb.framebufferWidth != hw || halfFb.framebufferHeight != hh) {
            if (halfFb != null) {
                halfFb.deleteFramebuffer();
            }
            halfFb = new Framebuffer(hw, hh, false);
            halfFb.setFramebufferFilter(GL11.GL_LINEAR);
        }
        int[] r = p.rect == null ? new int[] {0, 0, w, h} : p.rect;
        // считаем с запасом в два пикселя, чтобы растяжение у краёв не цепляло нетронутые точки
        double qx0 = Math.max(0.0, Math.floor(r[0] / (double) BLOOM_DIV) - 2.0);
        double qy0 = Math.max(0.0, Math.floor(r[1] / (double) BLOOM_DIV) - 2.0);
        double qx1 = Math.min(hw, Math.ceil(r[2] / (double) BLOOM_DIV) + 2.0);
        double qy1 = Math.min(hh, Math.ceil(r[3] / (double) BLOOM_DIV) + 2.0);
        halfFb.bindFramebuffer(true);
        shaderPass(w, h, p, hw, hh, true, new double[] {qx0, qy0, qx1, qy1});
        mc.getFramebuffer().bindFramebuffer(true);

        // добавляем результат к кадру: ONE + ONE (как прибавление добавки к цвету), текстура читается с плавным растяжением
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.matrixMode(5889);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, w, 0.0, h, -1.0, 1.0);
        GlStateManager.matrixMode(5888);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.enableTexture2D();
        halfFb.bindFramebufferTexture();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        double x0 = r[0];
        double y0 = r[1];
        double x1 = r[2];
        double y1 = r[3];
        double fw = hw * (double) BLOOM_DIV;
        double fh = hh * (double) BLOOM_DIV;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buf.pos(x0, y0, 0.0).tex(x0 / fw, y0 / fh).endVertex();
        buf.pos(x1, y0, 0.0).tex(x1 / fw, y0 / fh).endVertex();
        buf.pos(x1, y1, 0.0).tex(x1 / fw, y1 / fh).endVertex();
        buf.pos(x0, y1, 0.0).tex(x0 / fw, y1 / fh).endVertex();
        tess.draw();
        GlStateManager.disableBlend();
        GlStateManager.matrixMode(5889);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(5888);
        GlStateManager.popMatrix();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Рисует прямоугольник {@code q} (в пикселях цели размера {@code tw} на {@code th}) шейдером света. Для цели меньше кадра пиксельные размеры
     * (радиус размытия, радиус области) уменьшаются во столько же раз, а {@code only} просит записать только добавку свечения.
     */
    private static void shaderPass(int w, int h, Params p, int tw, int th, boolean only, double[] q) {
        double scale = tw / (double) w;
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.matrixMode(5889);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, tw, 0.0, th, -1.0, 1.0);
        GlStateManager.matrixMode(5888);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(sceneTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
        GlStateManager.bindTexture(baseTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE2);
        GlStateManager.bindTexture(depthTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(AnomalyLightShader.program());
        GL20.glUniform2f(AnomalyLightShader.uScreen, tw, th);
        GL20.glUniform1i(AnomalyLightShader.uScene, 0);
        GL20.glUniform1i(AnomalyLightShader.uBase, 1);
        GL20.glUniform1i(AnomalyLightShader.uDepth, 2);
        GL20.glUniform1f(AnomalyLightShader.uMode, p.mode);
        GL20.glUniform2f(AnomalyLightShader.uCenter, (float) p.centerU, (float) p.centerV);
        GL20.glUniform3f(AnomalyLightShader.uCenterEye, (float) p.centerEye[0], (float) p.centerEye[1], (float) p.centerEye[2]);
        GL20.glUniform4f(AnomalyLightShader.uProj, (float) p.proj[0], (float) p.proj[1], (float) p.proj[2], (float) p.proj[3]);
        GL20.glUniform1f(AnomalyLightShader.uLightR, (float) p.lightRadius);
        GL20.glUniform1f(AnomalyLightShader.uLight, (float) p.light);
        GL20.glUniform1f(AnomalyLightShader.uDark, (float) p.dark);
        GL20.glUniform1f(AnomalyLightShader.uBloom, (float) p.bloom);
        GL20.glUniform1f(AnomalyLightShader.uBloomPx, (float) (p.bloomPx * scale));
        GL20.glUniform1f(AnomalyLightShader.uRegionPx, (float) (p.regionPx * scale));
        GL20.glUniform3f(AnomalyLightShader.uTint, (float) p.tint[0], (float) p.tint[1], (float) p.tint[2]);
        GL20.glUniform3f(AnomalyLightShader.uBloomTint, (float) p.bloomTint[0], (float) p.bloomTint[1], (float) p.bloomTint[2]);
        GL20.glUniform1f(AnomalyLightShader.uOnly, only ? 1.0F : 0.0F);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buf.pos(q[0], q[1], 0.0).endVertex();
        buf.pos(q[2], q[1], 0.0).endVertex();
        buf.pos(q[2], q[3], 0.0).endVertex();
        buf.pos(q[0], q[3], 0.0).endVertex();
        tess.draw();
        GL20.glUseProgram(0);

        GlStateManager.matrixMode(5889);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(5888);
        GlStateManager.popMatrix();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
