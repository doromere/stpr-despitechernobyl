package ru.despitechernobyl.mc.client.emission;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import ru.despitechernobyl.core.emission.SkyLightning;

/**
 * Рисует небесные молнии-деревья лентами лицом к камере (камера в начале координат, как в проходе неба). Четыре прохода: широкое слабое
 * фиолетовое сияние, среднее сиреневое, тонкая светлая сердцевина и белая раскалённая нить (цвета с референса автора: фиолетово-белые молнии на
 * красном небе).
 *
 * Чтобы молния не выглядела линией или набором прямоугольников:
 * <ul>
 * <li>поперёк ленты свет падает мягко, как гауссов колокол (в середине яркая нить, к краям плавно гаснет), а не ровной полосой;</li>
 * <li>слои складываются не сложением, а «наибольшим» ({@code GL_MAX}): в местах, где соседние звенья ленты перекрываются на изгибе, нет ярких
 *     квадратов, а цвета лежат поверх неба, не заливая его;</li>
 * <li>ствол сужается к низу, ветви тоньше и к кончику гаснут, у мелких веточек нет белой сердцевины;</li>
 * <li>молния растёт сверху вниз за ~0.07 с, как ведущий разряд, а не появляется целиком.</li>
 * </ul>
 * Ширина постоянна на экране (задаётся в пикселях).
 *
 * Скорость. Одна молния это около 80 нитей и 6 тысяч точек. Раньше все её вершины (около 280 тысяч) собирались заново в каждом кадре через
 * {@code Tessellator}: залп из нескольких молний давал больше миллиона вершин за кадр на процессоре. Теперь форма молнии не меняется за её жизнь, поэтому
 * вершины (положения и поперечная координата «колокола») строятся один раз в {@link Cache} при первом показе, а в кадре обновляется только яркость (цвет
 * вершин, простой цикл по массиву), и всё рисуется четырьмя вызовами {@code glDrawArrays}. «Колокол» поперёк ленты это маленькая картинка-градиент
 * (текстура), а не лишние ряды вершин: вершин вчетверо меньше при том же виде. Нити вне кадра в цвете обнуляются (их не видно).
 */
@SideOnly(Side.CLIENT)
final class SkyBoltDraw {

    /** Время, за которое молния «прорастает» от тучи к земле, секунд. */
    static final double GROW_SECONDS = 0.07;

    private static final float[][] PALETTE = {{0.52F, 0.20F, 1.0F}, {0.78F, 0.60F, 1.0F}, {0.94F, 0.88F, 1.0F}, {1.0F, 1.0F, 1.0F}};
    /** Для каждого из четырёх проходов: шаг по точкам, множитель ширины, усиление яркости и «зажим» (true: не больше 1). */
    private static final int[] STRIDE = {3, 2, 1, 1};
    private static final double[] WIDTH = {10.0, 4.0, 1.7, 0.65};
    private static final double[] GAIN = {0.42, 1.0, 2.0, 2.6};
    private static final boolean[] CLAMP = {false, true, true, true};
    private static final int PASSES = 4;
    private static final int PROFILE_SIZE = 128;

    private static int profileTexture = -1;

    private SkyBoltDraw() {
    }

    /** Данные одной молнии, построенные один раз: положения, поперечная координата для «колокола», яркость вдоль нити. */
    static final class Cache {
        final double radius;
        final double worldPerPixel;
        final double halfPx;
        final int bolts;
        final FloatBuffer[] pos = new FloatBuffer[PASSES];
        final FloatBuffer[] uv = new FloatBuffer[PASSES];
        final FloatBuffer[] col = new FloatBuffer[PASSES];
        /** Цвет вершин в обычном массиве (его считаем в цикле и разом копируем в {@link #col}) и последняя записанная сила каждой нити. */
        final float[][] colArr = new float[PASSES][];
        final float[][] lastAmp = new float[PASSES][];
        /** Яркость вдоль нити для каждой вершины (0..1): к концу нить тускнеет. */
        final float[][] along = new float[PASSES][];
        /** Для каждого звена: номер последней точки исходной нити, до которой оно доходит (для роста сверху вниз). */
        final int[][] segEnd = new int[PASSES][];
        /** Для каждого прохода и нити: с какого звена начинаются её вершины и сколько там звеньев. */
        final int[][] segStart = new int[PASSES][];
        final int[][] segCount = new int[PASSES][];
        final int[] totalSegs = new int[PASSES];

        Cache(List<SkyLightning.Bolt> list, double radius, double worldPerPixel, double halfPx) {
            this.radius = radius;
            this.worldPerPixel = worldPerPixel;
            this.halfPx = halfPx;
            this.bolts = list.size();
            for (int p = 0; p < PASSES; p++) {
                segStart[p] = new int[bolts];
                segCount[p] = new int[bolts];
                int total = 0;
                for (int j = 0; j < bolts; j++) {
                    SkyLightning.Bolt b = list.get(j);
                    int count = (p == 3 && b.depth > 1) ? 0 : Math.max(0, decimatedLength(b.pts.length, STRIDE[p]) - 1);
                    segStart[p][j] = total;
                    segCount[p][j] = count;
                    total += count;
                }
                totalSegs[p] = total;
                pos[p] = BufferUtils.createFloatBuffer(Math.max(1, total * 12));
                uv[p] = BufferUtils.createFloatBuffer(Math.max(1, total * 8));
                col[p] = BufferUtils.createFloatBuffer(Math.max(1, total * 16));
                colArr[p] = new float[total * 16];
                lastAmp[p] = new float[bolts];
                java.util.Arrays.fill(lastAmp[p], Float.NaN);
                along[p] = new float[total * 4];
                segEnd[p] = new int[total];
                for (int j = 0; j < bolts; j++) {
                    if (segCount[p][j] > 0) {
                        fill(p, j, list.get(j));
                    }
                }
            }
        }

        private void fill(int p, int j, SkyLightning.Bolt b) {
            int[] srcIdx = decimatedIndices(b.pts.length, STRIDE[p]);
            int n = srcIdx.length;
            boolean trunkLike = b.depth == 0;
            double taper = b.depth == 0 ? 1.0 : b.depth == 1 ? 0.60 : 0.38;
            double half = halfPx * taper * worldPerPixel * radius * WIDTH[p];
            double endWidth = trunkLike ? 0.42 : 0.30;
            double endAlpha = trunkLike ? 0.70 : 0.06;
            double[][] pts = new double[n][3];
            double[][] side = new double[n][3];
            float[] alongA = new float[n];
            for (int i = 0; i < n; i++) {
                double[] src = b.pts[srcIdx[i]];
                pts[i][0] = src[0] * radius;
                pts[i][1] = src[1] * radius;
                pts[i][2] = src[2] * radius;
            }
            for (int i = 0; i < n; i++) {
                double[] p0 = pts[Math.max(0, i - 1)];
                double[] p1 = pts[Math.min(n - 1, i + 1)];
                double dx = p1[0] - p0[0];
                double dy = p1[1] - p0[1];
                double dz = p1[2] - p0[2];
                // боковой вектор: поперёк нити и поперёк взгляда из начала координат на точку
                double vx = -pts[i][0];
                double vy = -pts[i][1];
                double vz = -pts[i][2];
                double sx = dy * vz - dz * vy;
                double sy = dz * vx - dx * vz;
                double sz = dx * vy - dy * vx;
                double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (len < 1.0e-12) {
                    sx = 1.0;
                    sy = 0.0;
                    sz = 0.0;
                    len = 1.0;
                }
                double s = n > 1 ? i / (double) (n - 1) : 0.0;
                double w = half * (1.0 - (1.0 - endWidth) * s); // к нижнему концу тоньше
                side[i][0] = sx / len * w;
                side[i][1] = sy / len * w;
                side[i][2] = sz / len * w;
                alongA[i] = (float) (1.0 - (1.0 - endAlpha) * (endAlpha < 0.3 ? s * s : s));
            }
            int base = segStart[p][j];
            for (int i = 0; i < n - 1; i++) {
                int seg = base + i;
                segEnd[p][seg] = srcIdx[i + 1];
                // четыре вершины звена: (i, левый край), (i+1, левый край), (i+1, правый край), (i, правый край); поперёк ленты u = 0..1
                put(p, seg, 0, pts[i], side[i], -1.0, 0.0F, alongA[i]);
                put(p, seg, 1, pts[i + 1], side[i + 1], -1.0, 0.0F, alongA[i + 1]);
                put(p, seg, 2, pts[i + 1], side[i + 1], 1.0, 1.0F, alongA[i + 1]);
                put(p, seg, 3, pts[i], side[i], 1.0, 1.0F, alongA[i]);
            }
        }

        private void put(int p, int seg, int corner, double[] c, double[] s, double m, float u, float a) {
            int v = seg * 4 + corner;
            pos[p].put(v * 3, (float) (c[0] + s[0] * m));
            pos[p].put(v * 3 + 1, (float) (c[1] + s[1] * m));
            pos[p].put(v * 3 + 2, (float) (c[2] + s[2] * m));
            uv[p].put(v * 2, u);
            uv[p].put(v * 2 + 1, 0.5F);
            along[p][v] = a;
        }
    }

    private static int decimatedLength(int n, int stride) {
        if (stride <= 1) {
            return n;
        }
        int m = (n - 1) / stride + 1;
        return m + ((n - 1) % stride != 0 ? 1 : 0);
    }

    /** Номера точек исходной нити, которые берём: каждая {@code stride}-я, последняя сохраняется. */
    private static int[] decimatedIndices(int n, int stride) {
        if (stride <= 1) {
            int[] all = new int[n];
            for (int i = 0; i < n; i++) {
                all[i] = i;
            }
            return all;
        }
        int m = (n - 1) / stride + 1;
        boolean tail = (n - 1) % stride != 0;
        int[] out = new int[m + (tail ? 1 : 0)];
        for (int i = 0; i < m; i++) {
            out[i] = i * stride;
        }
        if (tail) {
            out[m] = n - 1;
        }
        return out;
    }

    /** Картинка «колокола» поперёк ленты: яркость по ломаной через гаусс (центр 1, на четверти ширины около 0.5, на краях 0), серая; цвет задают вершины. */
    private static void bindProfile() {
        if (profileTexture < 0 || !GL11.glIsTexture(profileTexture)) {
            ByteBuffer buf = BufferUtils.createByteBuffer(PROFILE_SIZE * 4);
            double[] knots = {0.0, Math.exp(-2.8 * 0.25), 1.0, Math.exp(-2.8 * 0.25), 0.0};
            for (int x = 0; x < PROFILE_SIZE; x++) {
                double t = (x + 0.5) / PROFILE_SIZE * 4.0; // 0..4: между пятью опорными точками
                int k = Math.min(3, (int) t);
                double v = knots[k] + (knots[k + 1] - knots[k]) * (t - k);
                if (x == 0 || x == PROFILE_SIZE - 1) {
                    v = 0.0; // на самых краях ленты строго ноль, как у прежних вершин
                }
                byte g = (byte) Math.round(v * 255.0);
                buf.put(g).put(g).put(g).put((byte) 255);
            }
            buf.flip();
            profileTexture = GlStateManager.generateTexture();
            GlStateManager.bindTexture(profileTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, PROFILE_SIZE, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        } else {
            GlStateManager.bindTexture(profileTexture);
        }
    }

    /** Готовит состояние для рисования молний (наибольшее значение вместо сложения, текстура «колокола», массивы вершин). Вызывать один раз на все молнии кадра. */
    static void begin() {
        GL14.glBlendEquation(GL14.GL_MAX);
        GlStateManager.enableTexture2D();
        bindProfile();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0); // массивы лежат в обычной памяти, а не в буфере видеокарты
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
    }

    /** Возвращает состояние как было. */
    static void end() {
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GlStateManager.disableTexture2D();
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
    }

    /**
     * Рисует одну молнию (между {@link #begin} и {@link #end}).
     *
     * @param strike молния (нити и построенные вершины)
     * @param radius радиус, на который выносим молнию (точки умножаются на него)
     * @param worldPerPixel размер одного пикселя экрана в блоках на единицу расстояния (2 tan(fov/2) / высота экрана)
     * @param halfPx полуширина ствола в пикселях
     * @param brightness яркость 0..1
     * @param age возраст молнии, секунд (первые доли секунды она растёт вниз)
     * @param view направление взгляда (единичный вектор) или {@code null}; {@code cosLimit} косинус угла до самого дальнего угла кадра с запасом: нить, все
     *     точки которой дальше этого угла, в кадре не видна
     */
    static void draw(EmissionStorm.Strike strike, double radius, double worldPerPixel, double halfPx, double brightness, double age,
                     double[] view, double cosLimit) {
        List<SkyLightning.Bolt> bolts = strike.bolts;
        if (brightness < 0.01 || bolts.isEmpty()) {
            return;
        }
        Cache c = strike.boltCache instanceof Cache ? (Cache) strike.boltCache : null;
        if (c == null || Math.abs(c.radius - radius) > 1.0e-6 || Math.abs(c.worldPerPixel - worldPerPixel) > 1.0e-12 || Math.abs(c.halfPx - halfPx) > 1.0e-9) {
            c = new Cache(bolts, radius, worldPerPixel, halfPx);
            strike.boltCache = c;
        }
        double[][] trunk = bolts.get(0).pts;
        double topY = trunk[0][1];
        double bottomY = trunk[trunk.length - 1][1];
        double g = Math.min(1.0, age / GROW_SECONDS);
        g = 1.0 - (1.0 - g) * (1.0 - g);
        boolean growing = g < 1.0;
        double front = growing ? topY - g * (topY - bottomY) : -2.0; // ниже этой высоты молния ещё не дошла

        // какие нити видны и с какой силой (одинаково для всех проходов)
        boolean[] visible = new boolean[c.bolts];
        int[] firstBelow = new int[c.bolts];
        for (int j = 0; j < c.bolts; j++) {
            SkyLightning.Bolt b = bolts.get(j);
            visible[j] = brightness * b.power >= 0.02 && (view == null || inView(b.pts, view, cosLimit));
            firstBelow[j] = Integer.MAX_VALUE;
            if (visible[j] && growing) {
                firstBelow[j] = b.pts.length;
                for (int i = 0; i < b.pts.length; i++) {
                    if (b.pts[i][1] < front) {
                        firstBelow[j] = i;
                        break;
                    }
                }
            }
        }
        for (int p = 0; p < PASSES; p++) {
            int vertices = c.totalSegs[p] * 4;
            if (vertices <= 0) {
                continue;
            }
            float[] colArr = c.colArr[p];
            float[] along = c.along[p];
            float[] lastAmp = c.lastAmp[p];
            float cr = PALETTE[p][0];
            float cg = PALETTE[p][1];
            float cb = PALETTE[p][2];
            boolean changed = false;
            for (int j = 0; j < c.bolts; j++) {
                int count = c.segCount[p][j];
                if (count == 0) {
                    continue;
                }
                double ampD = 0.0;
                if (visible[j]) {
                    ampD = brightness * bolts.get(j).power * GAIN[p];
                    if (CLAMP[p]) {
                        ampD = Math.min(1.0, ampD);
                    }
                }
                float amp = (float) ampD;
                // нить не менялась с прошлого кадра (та же сила, роста нет): цвет в массиве уже верный
                if (!growing && amp == lastAmp[j]) {
                    continue;
                }
                lastAmp[j] = growing ? Float.NaN : amp;
                changed = true;
                int s0 = c.segStart[p][j];
                for (int s = 0; s < count; s++) {
                    boolean segVisible = amp > 0.0F && (!growing || c.segEnd[p][s0 + s] < firstBelow[j]);
                    int v0 = (s0 + s) * 4;
                    for (int k = 0; k < 4; k++) {
                        int v = v0 + k;
                        float f = segVisible ? amp * along[v] : 0.0F; // сила и яркость вдоль нити не больше 1, зажим не нужен
                        int o = v * 4;
                        colArr[o] = cr * f;
                        colArr[o + 1] = cg * f;
                        colArr[o + 2] = cb * f;
                        colArr[o + 3] = 1.0F;
                    }
                }
            }
            if (changed) {
                c.col[p].clear();
                c.col[p].put(colArr);
            }
            c.pos[p].clear();
            c.uv[p].clear();
            c.col[p].clear();
            GL11.glVertexPointer(3, 0, c.pos[p]);
            GL11.glTexCoordPointer(2, 0, c.uv[p]);
            GL11.glColorPointer(4, 0, c.col[p]);
            GL11.glDrawArrays(GL11.GL_QUADS, 0, vertices);
        }
    }

    /** Есть ли у нити хоть одна точка в конусе взгляда (точки на единичной сфере, густые: пропустить видимую нить между ними нельзя). */
    private static boolean inView(double[][] pts, double[] view, double cosLimit) {
        for (double[] p : pts) {
            if (p[0] * view[0] + p[1] * view[1] + p[2] * view[2] >= cosLimit) {
                return true;
            }
        }
        return false;
    }
}
