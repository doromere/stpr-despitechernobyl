package ru.despitechernobyl.mc.client.anomaly;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.AnomalyNoise;
import ru.despitechernobyl.core.anomaly.ElectraBolts;
import ru.despitechernobyl.core.anomaly.PlasmaLook;
import ru.despitechernobyl.core.anomaly.PlasmaRules;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.EntityBolt;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;

/**
 * Вид аномалии «Плазма» (шар Теслы): стеклянный шар (прозрачный, ярче у края и с бликом), из светящегося центра к стенке тянутся тонкие
 * лиловые нити, которые медленно блуждают по шару; когда рядом кто-то есть, нити собираются в пучок в его сторону, а при ударе (сообщение
 * {@code PLASMA_ZAP} от сервера, раз в полсекунды) из шара вылетает яркая молния в каждого, кто в зоне (или в случайные стороны, если сгорел болт).
 * Лиловый цвет отличает плазму от голубой «Электры». Свет на окружающие блоки не отбрасывает (только мягкое сияние шара и пятно на земле),
 * шейдеров нет. Числа и формы считают {@link PlasmaLook} и {@link PlasmaRules} (без Minecraft, с тестами).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class PlasmaGlobe {

    private static final double DRAW_DISTANCE = 80.0;
    /** Тёмно-синяя палитра для обычного смешивания: днём светящаяся (добавлением) нить на светлом небе белеет, а эта держит цвет. */
    private static final float[][] DARK_BLUE = {{0.03F, 0.10F, 0.45F}, {0.08F, 0.26F, 0.80F}, {0.30F, 0.58F, 1.0F}};
    /** Цвет самого шара (синий). Чтобы вернуть лиловый, поменяйте эти числа и палитры {@link BoltDraw#PLASMA}, {@link #DARK_BLUE}. */
    private static final float[] GLASS = {0.06F, 0.24F, 0.78F};
    private static final float[] GLOW = {0.28F, 0.55F, 1.0F};
    private static final float[] GLOW_HOT = {0.55F, 0.78F, 1.0F};
    /** Густота сетки сферы: гладкий силуэт и плавный блик. */
    private static final int LAT = 40;
    private static final int LON = 80;
    private static final double LIGHT_X = -0.42;
    private static final double LIGHT_Y = 0.82;
    private static final double LIGHT_Z = 0.38;

    private static final class State {
        double lean;
        /** Куда тянутся нити (сглаженное направление на цель): после ухода цели остаётся прежним, пока нити плавно расслабляются. */
        final double[] tdir = {0.0, 1.0, 0.0};
        boolean hasDir;
        long lastFrame = Long.MIN_VALUE;
        long zapStart = Long.MIN_VALUE;
    }

    private static final Map<BlockPos, State> STATES = new HashMap<>();
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);

    private PlasmaGlobe() {
    }

    /** Шар ударил молнией: запускаем вспышку (вызывается с клиентского потока). */
    static void zap(BlockPos pos) {
        State s = STATES.computeIfAbsent(pos.toImmutable(), k -> new State());
        s.zapStart = AnomalyClock.nanoTime();
    }

    private static void additive() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    private static void normal() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    private static long seedOf(BlockPos pos) {
        return pos.getX() * 73856093L ^ pos.getZ() * 19349663L ^ pos.getY() * 83492791L;
    }

    @SubscribeEvent
    public static void onRender(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        if (mc.world == null || view == null) {
            return;
        }
        List<TileEntityAnomaly> balls = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() == TileEntityAnomaly.Kind.PLASMA) {
                balls.add(a);
            }
        }
        if (balls.isEmpty()) {
            STATES.clear();
            return;
        }
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        double eyeY = py + view.getEyeHeight();
        int h = mc.displayHeight;
        PROJECTION.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        MODELVIEW.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW);
        float[] mv = new float[16];
        float[] pr = new float[16];
        MODELVIEW.get(mv);
        PROJECTION.get(pr);
        PROJECTION.rewind();
        BoltDraw.setCamera(px, eyeY, pz, PROJECTION.get(5), Math.max(1, h));
        AnomalyGlow.setCamera(view, pt);

        long now = AnomalyClock.nanoTime();
        double time = now / 1.0e9;
        boolean started = false;
        for (TileEntityAnomaly a : balls) {
            BlockPos pos = a.getPos();
            double dist = Math.sqrt(pos.distanceSq(px, py, pz));
            if (dist > DRAW_DISTANCE) {
                continue;
            }
            if (!started) {
                started = true;
                GlStateManager.pushMatrix();
                GlStateManager.translate(-px, -py, -pz);
                GlStateManager.disableTexture2D();
                GlStateManager.disableLighting();
                GlStateManager.disableCull();
                GlStateManager.disableAlpha();
                GlStateManager.disableFog();
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
                GlStateManager.enableDepth();
                GlStateManager.depthMask(false);
            }
            // шар, которого в кадре всё равно нет (за спиной или сбоку), не рисуем: вершины строить незачем; состояние нитей при этом ведём
            double r = a.getRadius();
            double reach = Math.max(Math.max(1.5, r) * 0.9, PlasmaRules.ballRadius(a.getRadius()) * 2.0) + PlasmaRules.zoneHeight(r) + r + 2.0;
            boolean visible = AnomalyCull.sphereVisible(mv, pr, px, py, pz, pos.getX() + 0.5, pos.getY() + PlasmaRules.ballCenterHeight(a.getRadius()), pos.getZ() + 0.5, reach);
            drawBall(mc, a, now, time, px, eyeY, pz, Math.max(0.0, Math.min(1.0, (DRAW_DISTANCE - dist) / 16.0)), visible);
        }
        if (started) {
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableCull();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.popMatrix();
        }
        STATES.keySet().removeIf(p -> !(mc.world.getTileEntity(p) instanceof TileEntityAnomaly));
    }

    /** Живые существа и болты в зоне, ближайшие первыми (до четырёх): точки на уровне груди. */
    private static List<double[]> targets(Minecraft mc, TileEntityAnomaly a, double cx, double cy, double cz) {
        double r = a.getRadius();
        AxisAlignedBB box = new AxisAlignedBB(cx - r, a.getPos().getY() - 0.5, cz - r, cx + r, a.getPos().getY() + PlasmaRules.zoneHeight(r), cz + r);
        List<double[]> found = new ArrayList<>();
        for (Entity e : mc.world.getEntitiesWithinAABB(Entity.class, box)) {
            boolean living = e instanceof EntityLivingBase;
            if (e.isDead || !(living || e instanceof EntityBolt)) {
                continue;
            }
            boolean self = e == mc.player && mc.gameSettings.thirdPersonView == 0;
            double dx = e.posX - cx;
            double dz = e.posZ - cz;
            if (dx * dx + dz * dz > r * r) {
                continue;
            }
            // в себя в первом лице бьём у ног, чтобы молния шла вниз перед глазами, а не прямо в камеру
            double y = e.posY + (self ? 0.25 : living ? e.height * 0.6 : 0.1);
            double ddy = y - cy;
            found.add(new double[] {e.posX, y, e.posZ, dx * dx + ddy * ddy + dz * dz});
        }
        Collections.sort(found, (p, q) -> Double.compare(p[3], q[3]));
        return found.size() > 4 ? new ArrayList<>(found.subList(0, 4)) : found;
    }

    private static void drawBall(Minecraft mc, TileEntityAnomaly a, long now, double time, double px, double eyeY, double pz, double fade, boolean visible) {
        BlockPos pos = a.getPos();
        State st = STATES.computeIfAbsent(pos.toImmutable(), k -> new State());
        int radius = a.getRadius();
        long seed = seedOf(pos);
        double ballR = PlasmaRules.ballRadius(radius);
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + PlasmaRules.ballCenterHeight(radius);
        double cz = pos.getZ() + 0.5;
        double groundY = pos.getY();
        double dt = st.lastFrame == Long.MIN_VALUE ? 0.0 : Math.min(0.25, (now - st.lastFrame) / 1.0e9);
        st.lastFrame = now;
        double zapT = st.zapStart == Long.MIN_VALUE ? -1.0 : (now - st.zapStart) / 1.0e9;
        double zap = PlasmaLook.zapEnvelope(zapT);
        double flick = PlasmaLook.flicker(time, seed);

        List<double[]> targets = targets(mc, a, cx, cy, cz);
        if (targets.isEmpty()) {
            st.lean = Math.max(0.0, st.lean - PlasmaLook.LEAN_FALL * dt); // направление не трогаем: нити плавно возвращаются на свои места
            if (st.lean <= 0.0) {
                st.hasDir = false;
            }
        } else {
            double[] t0 = targets.get(0);
            double dx = t0[0] - cx;
            double dy = t0[1] - cy;
            double dz = t0[2] - cz;
            double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (l > 1.0e-6) {
                dx /= l;
                dy /= l;
                dz /= l;
                if (!st.hasDir) {
                    st.tdir[0] = dx;
                    st.tdir[1] = dy;
                    st.tdir[2] = dz;
                    st.hasDir = true;
                } else { // направление догоняет цель плавно (цель движется, ближайшая может смениться)
                    double k = 1.0 - Math.exp(-6.0 * dt);
                    st.tdir[0] += (dx - st.tdir[0]) * k;
                    st.tdir[1] += (dy - st.tdir[1]) * k;
                    st.tdir[2] += (dz - st.tdir[2]) * k;
                    double tl = Math.sqrt(st.tdir[0] * st.tdir[0] + st.tdir[1] * st.tdir[1] + st.tdir[2] * st.tdir[2]);
                    if (tl > 1.0e-9) {
                        st.tdir[0] /= tl;
                        st.tdir[1] /= tl;
                        st.tdir[2] /= tl;
                    }
                }
            }
            st.lean = Math.min(1.0, st.lean + PlasmaLook.LEAN_RISE * dt);
        }
        double[] tdir = st.tdir;
        if (!visible) {
            return;
        }

        // --- земля и общее сияние (свечение добавлением; ничего не затемняет)
        double zoneR = Math.max(1.5, radius);
        AnomalyGlow.ground(cx, groundY + 0.04, cz, zoneR * 0.9, fade * (0.05 + 0.03 * flick + 0.22 * zap), GLOW[0], GLOW[1], GLOW[2]);
        AnomalyGlow.glow(cx, cy, cz, ballR * 2.0, fade * 0.16 * flick, GLOW[0], GLOW[1], GLOW[2]);
        AnomalyGlow.glow(cx, cy, cz, ballR * 0.95, fade * Math.min(1.0, (0.30 + 0.35 * zap) * flick), GLOW_HOT[0], GLOW_HOT[1], GLOW_HOT[2]);

        // --- нити внутри шара: плавные волнистые линии от центра к стенке (форма течёт по времени, без перебросов кадр от кадра)
        long slot = (long) Math.floor(time * 20.0); // кадры нужны только для вспышек молний ниже
        int n = PlasmaLook.filaments(radius);
        double[] base = new double[3];
        double[] dir = new double[3];
        double[] from = {cx, cy, cz};
        List<double[]> ends = new ArrayList<>(n);
        List<List<ElectraBolts.Bolt>> filaments = new ArrayList<>(n);
        double[] glow = new double[n];
        for (int i = 0; i < n; i++) {
            PlasmaLook.filamentDirection(base, seed, i, time);
            PlasmaLook.lean(dir, base, tdir, st.lean, seed, i);
            double[] end = {cx + dir[0] * ballR * 0.97, cy + dir[1] * ballR * 0.97, cz + dir[2] * ballR * 0.97};
            double[][] pts = new double[PlasmaLook.FILAMENT_POINTS][3];
            PlasmaLook.filamentPath(pts, from, end, seed, i, time);
            List<ElectraBolts.Bolt> one = new ArrayList<>(1);
            one.add(new ElectraBolts.Bolt(pts, 0, 1.0));
            filaments.add(one);
            glow[i] = PlasmaLook.filamentGlow(seed, i, time);
            ends.add(end);
        }
        // сначала обычным смешиванием тёмным синим (держит цвет на светлом небе), потом светящимся добавлением
        normal();
        for (int i = 0; i < n; i++) {
            BoltDraw.bolts(filaments.get(i), fade * glow[i] * 0.9, DARK_BLUE, 1.6);
        }
        additive();
        for (int i = 0; i < n; i++) {
            BoltDraw.bolts(filaments.get(i), fade * glow[i] * flick * (1.0 + 0.8 * zap), BoltDraw.PLASMA, 1.35);
            double[] end = ends.get(i);
            AnomalyGlow.glow(end[0], end[1], end[2], ballR * 0.10, fade * 0.55 * glow[i], GLOW_HOT[0], GLOW_HOT[1], GLOW_HOT[2]);
        }
        AnomalyGlow.glow(cx, cy, cz, ballR * 0.30, fade * Math.min(1.0, 0.9 * flick), 0.92F, 0.97F, 1.0F);

        // --- стеклянная стенка поверх нитей (яркая у края, с бликом)
        if (PlasmaShellShader.ready()) {
            drawShellShader(cx, cy, cz, ballR, px, eyeY, pz, fade, fade * (0.8 + 0.4 * zap));
        } else {
            normal();
            drawShell(cx, cy, cz, ballR, px, eyeY, pz, fade, true);
            additive();
            drawShell(cx, cy, cz, ballR, px, eyeY, pz, fade * (0.8 + 0.4 * zap), false);
        }

        // --- молния наружу при ударе
        if (zap > 0.01) {
            drawZap(a, seed, slot, cx, cy, cz, ballR, targets, zap * fade);
        }
    }

    /** Готовый список рисования единичной сферы (строится один раз): шейдерная стенка рисует его, сдвинув в центр шара и растянув до его радиуса. */
    private static int shellList = -1;

    private static void ensureShellList() {
        if (shellList >= 0 && GL11.glIsList(shellList)) {
            return;
        }
        if (shellList < 0) {
            shellList = GL11.glGenLists(1);
        }
        GL11.glNewList(shellList, GL11.GL_COMPILE);
        GL11.glBegin(GL11.GL_QUADS);
        for (int i = 0; i < LAT; i++) {
            double t0 = Math.PI * i / LAT;
            double t1 = Math.PI * (i + 1) / LAT;
            for (int j = 0; j < LON; j++) {
                double p0 = Math.PI * 2.0 * j / LON;
                double p1 = Math.PI * 2.0 * (j + 1) / LON;
                GL11.glVertex3d(Math.sin(t0) * Math.cos(p0), Math.cos(t0), Math.sin(t0) * Math.sin(p0));
                GL11.glVertex3d(Math.sin(t1) * Math.cos(p0), Math.cos(t1), Math.sin(t1) * Math.sin(p0));
                GL11.glVertex3d(Math.sin(t1) * Math.cos(p1), Math.cos(t1), Math.sin(t1) * Math.sin(p1));
                GL11.glVertex3d(Math.sin(t0) * Math.cos(p1), Math.cos(t0), Math.sin(t0) * Math.sin(p1));
            }
        }
        GL11.glEnd();
        GL11.glEndList();
    }

    /**
     * Стенка шара шейдером ({@link PlasmaShellShader}): освещение в каждом пикселе, поэтому никаких видимых многоугольников. Два прохода: тёмно-синее
     * стекло обычным смешиванием и светящийся край с бликом добавлением. Сфера лежит в готовом списке в «единичных» координатах: шейдеру
     * центр (0, 0, 0) и глаз в единицах радиуса шара, направления получаются те же.
     */
    private static void drawShellShader(double cx, double cy, double cz, double r, double eyeX, double eyeY, double eyeZ, double glassGain, double glowGain) {
        ensureShellList();
        org.lwjgl.opengl.GL20.glUseProgram(PlasmaShellShader.program());
        org.lwjgl.opengl.GL20.glUniform3f(PlasmaShellShader.uCenter, 0.0F, 0.0F, 0.0F);
        org.lwjgl.opengl.GL20.glUniform3f(PlasmaShellShader.uEye, (float) ((eyeX - cx) / r), (float) ((eyeY - cy) / r), (float) ((eyeZ - cz) / r));
        org.lwjgl.opengl.GL20.glUniform3f(PlasmaShellShader.uLight, (float) LIGHT_X, (float) LIGHT_Y, (float) LIGHT_Z);
        org.lwjgl.opengl.GL20.glUniform3f(PlasmaShellShader.uGlass, GLASS[0], GLASS[1], GLASS[2]);
        org.lwjgl.opengl.GL20.glUniform3f(PlasmaShellShader.uGlow, GLOW[0], GLOW[1], GLOW[2]);
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, cy, cz);
        GlStateManager.scale(r, r, r);
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 0) {
                normal();
            } else {
                additive();
            }
            org.lwjgl.opengl.GL20.glUniform1f(PlasmaShellShader.uMode, pass);
            org.lwjgl.opengl.GL20.glUniform1f(PlasmaShellShader.uGain, (float) (pass == 0 ? glassGain : glowGain));
            GL11.glCallList(shellList);
        }
        GlStateManager.popMatrix();
        org.lwjgl.opengl.GL20.glUseProgram(0);
    }

    /** Сфера из полос: непрозрачность по углу взгляда (стекло ярче у края) плюс блик от света. */
    private static void drawShell(double cx, double cy, double cz, double r, double eyeX, double eyeY, double eyeZ, double gain, boolean tint) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        double[][] ring0 = new double[LON + 1][];
        double[][] ring1 = new double[LON + 1][];
        for (int i = 0; i < LAT; i++) {
            double t0 = Math.PI * i / LAT;
            double t1 = Math.PI * (i + 1) / LAT;
            for (int j = 0; j <= LON; j++) {
                double p = Math.PI * 2.0 * j / LON;
                ring0[j] = new double[] {Math.sin(t0) * Math.cos(p), Math.cos(t0), Math.sin(t0) * Math.sin(p)};
                ring1[j] = new double[] {Math.sin(t1) * Math.cos(p), Math.cos(t1), Math.sin(t1) * Math.sin(p)};
            }
            for (int j = 0; j < LON; j++) {
                shellVertex(buf, ring0[j], cx, cy, cz, r, eyeX, eyeY, eyeZ, gain, tint);
                shellVertex(buf, ring1[j], cx, cy, cz, r, eyeX, eyeY, eyeZ, gain, tint);
                shellVertex(buf, ring1[j + 1], cx, cy, cz, r, eyeX, eyeY, eyeZ, gain, tint);
                shellVertex(buf, ring0[j + 1], cx, cy, cz, r, eyeX, eyeY, eyeZ, gain, tint);
            }
        }
        tess.draw();
    }

    private static void shellVertex(BufferBuilder buf, double[] n, double cx, double cy, double cz, double r, double eyeX, double eyeY, double eyeZ,
                                    double gain, boolean tint) {
        double x = cx + n[0] * r;
        double y = cy + n[1] * r;
        double z = cz + n[2] * r;
        double vx = eyeX - x;
        double vy = eyeY - y;
        double vz = eyeZ - z;
        double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double facing = vl < 1.0e-9 ? 1.0 : Math.abs((n[0] * vx + n[1] * vy + n[2] * vz) / vl);
        double alpha = PlasmaLook.shellAlpha(facing);
        if (tint) { // тёмно-лиловое стекло обычным смешиванием: держит цвет и днём
            buf.pos(x, y, z).color(GLASS[0], GLASS[1], GLASS[2], (float) Math.min(1.0, (0.10 + 1.1 * alpha) * gain)).endVertex();
            return;
        }
        double hl = PlasmaLook.highlight(n[0] * LIGHT_X + n[1] * LIGHT_Y + n[2] * LIGHT_Z);
        float white = (float) Math.min(1.0, hl * 1.4);
        float cr = GLOW[0] + (1.0F - GLOW[0]) * white;
        float cg = GLOW[1] + (1.0F - GLOW[1]) * white;
        float cb = GLOW[2] + (1.0F - GLOW[2]) * white;
        float a = (float) Math.min(1.0, (alpha + 0.55 * hl) * gain);
        buf.pos(x, y, z).color(cr, cg, cb, a).endVertex();
    }

    /** Яркие молнии из шара в цели (или в случайные стороны, если целей нет: сгорел болт), с короткими ответвлениями и вспышкой на цели. */
    private static void drawZap(TileEntityAnomaly a, long seed, long slot, double cx, double cy, double cz, double ballR, List<double[]> targets, double alpha) {
        double[] from = {cx, cy, cz};
        List<double[]> ends = new ArrayList<>();
        if (targets.isEmpty()) {
            double reach = Math.max(1.6, a.getRadius() * 0.8);
            for (int i = 0; i < 3; i++) {
                double ang = AnomalyNoise.rand(seed, slot, 341 + i) * Math.PI * 2.0;
                double up = -0.1 + 0.7 * AnomalyNoise.rand(seed, slot, 351 + i);
                ends.add(new double[] {cx + Math.cos(ang) * reach, cy + up * reach, cz + Math.sin(ang) * reach});
            }
        } else {
            ends.addAll(targets);
        }
        List<ElectraBolts.Bolt> list = new ArrayList<>();
        for (int k = 0; k < ends.size(); k++) {
            double[] e = ends.get(k);
            double[] to = {e[0], e[1], e[2]};
            ElectraBolts.Bolt main = ElectraBolts.arc(seed * 17L + slot * 104729L + k * 31L, from, to, 5, 0.13, 1.0);
            list.add(main);
            int mid = main.pts.length / 2;
            for (int f = 0; f < 2; f++) {
                double[] p = main.pts[Math.max(1, Math.min(main.pts.length - 2, mid + (f == 0 ? -3 : 4)))];
                double ang = AnomalyNoise.rand(seed, slot * 5L + k, 361 + f) * Math.PI * 2.0;
                double len = 0.5 + 0.7 * AnomalyNoise.rand(seed, slot * 5L + k, 371 + f);
                double[] fe = {p[0] + Math.cos(ang) * len, p[1] + (AnomalyNoise.rand(seed, slot * 5L + k, 381 + f) - 0.5) * len, p[2] + Math.sin(ang) * len};
                list.add(new ElectraBolts.Bolt(ElectraBolts.arc(seed + slot * 13L + k * 7L + f, p, fe, 3, 0.2, 0.7).pts, 1, 0.7));
            }
            if (!targets.isEmpty()) {
                AnomalyGlow.glow(to[0], to[1], to[2], 0.5, Math.min(1.0, 0.55 * alpha), GLOW_HOT[0], GLOW_HOT[1], GLOW_HOT[2]); // вспышка там, куда ударило
            }
        }
        BoltDraw.bolts(list, Math.min(1.0, alpha), BoltDraw.PLASMA, 2.0);
    }
}
