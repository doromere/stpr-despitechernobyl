package ru.despitechernobyl.mc.client.anomaly;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.FuzzLook;
import ru.despitechernobyl.core.anomaly.FuzzSway;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityFuzz;

/**
 * Вид аномалии «Жгучий пух» по референсу автора (кадр из S.T.A.L.K.E.R.: высокий бледно-серый полупрозрачный столб, свисающий с балки; в оригинале пух
 * похож на мох или лианы, свисающие занавесом). Столб это несколько десятков длинных прядей: у каждой спрайт с волокнистой текстурой
 * ({@code textures/fx/fuzz_strands.png}, рисует {@code tools/gen_fuzz_textures.py}), закреплённый вверху у потолка и качающийся свободным концом
 * ({@link FuzzLook#sway}); много тонких полупрозрачных прядей друг на друге дают мягкий объём, сквозь который видно, что за ним. Пряди всегда повёрнуты
 * к игроку вокруг своей вертикали и рисуются от дальних к ближним; вблизи пряди становятся тоньше (нити, а не полотнища), а вплотную к камере тают,
 * чтобы не закрывать экран, когда стоишь внутри.
 * Вокруг медленно падают хлопья ({@code fuzz_flake.png}). Пух не светится: яркость зависит от освещённости места, как у обычных предметов (ночью и в тёмном
 * помещении он темнеет вместе со всем вокруг).
 * Когда существо касается пуха (сообщение {@code FUZZ_TOUCH} от сервера, раз в 5 тиков), он дрожит сильнее, без вспышек и свечения;
 * потом за секунду успокаивается. Всё считается от времени, без случайных перебросов по кадрам. Положения, форму и ритм считает {@link FuzzLook}
 * (без Minecraft, с тестами); длину столба передаёт сервер.
 * <p>
 * Если есть модель автора ({@link FuzzModel}, файлы делает {@code tools/prepare_fuzz_model.py}), рисуется она, а не пряди: тёмно-серая полупрозрачная сетка
 * из .glb, подогнанная под зону маркера (по горизонтали по радиусу, по вертикали по длине столба) и едва заметно колышущаяся ({@link FuzzSway}:
 * верх у потолка стоит, свободный конец качается туда-сюда, плюс мелкое дрожание волокон). Прядей и хлопьев тогда нет. Без модели рисуются пряди.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class FuzzRenderer {

    private static final double DRAW_DISTANCE = 72.0;
    private static final int MAX_STRAND_ITEMS = 320;
    private static final int MAX_COLUMNS = 8;
    private static final ResourceLocation TEX_STRANDS = new ResourceLocation(Reference.MOD_ID, "textures/fx/fuzz_strands.png");
    private static final ResourceLocation TEX_FLAKE = new ResourceLocation(Reference.MOD_ID, "textures/fx/fuzz_flake.png");
    private static final double INSET_U = 0.5 / 512.0;
    private static final double INSET_V = 0.5 / 512.0;
    /** Видимая часть текстуры пряди уже самого квада (волокна занимают примерно три пятых ширины), поэтому квад делаем шире желаемой ширины пряди. */
    private static final double QUAD_WIDEN = 1.6;

    /** Состояние одного столба: реакция на касание, часы качания, неизменные пряди. */
    private static final class Column {
        long lastTouch = Long.MIN_VALUE;
        double flare;
        /** Часы качания и хлопьев: идут как время, но быстрее при касании (накапливаются по кадрам, чтобы скорость менялась без скачков). */
        double phase;
        long lastFrame = Long.MIN_VALUE;
        int cachedRadius = -1;
        FuzzLook.Strand[] strands = new FuzzLook.Strand[0];
    }

    /** Одна прядь в этом кадре (для сортировки по расстоянию). */
    private static final class Item {
        FuzzLook.Strand s;
        double bx;
        double bz;
        double top;
        double length;
        double time;
        double alpha;
        float r;
        float g;
        float b;
        double dist2;
    }

    /** Один столб, который рисуем моделью автора в этом кадре. */
    private static final class ModelDraw {
        double cx;
        double cz;
        double top;
        double length;
        int radius;
        double fade;
        double phase;
        long seed;
        /** Освещённость места для лайтмапа игры: свет блоков и неба, умноженные на 16 (как у предметов и сущностей). */
        float lightU;
        float lightV;
    }

    private static final Map<BlockPos, Column> COLUMNS = new HashMap<>();
    private static final Item[] ITEMS = new Item[MAX_STRAND_ITEMS];
    private static final FuzzLook.Flake FLAKE = new FuzzLook.Flake();
    private static final double[] SWAY = new double[2];
    private static final double[] TINT = new double[3];
    private static int itemCount;
    private static final double[] DRIVE = new double[2];
    private static final double[] FLUTTER = new double[2];
    private static float[] modelX = new float[0];
    private static float[] modelY = new float[0];
    private static float[] modelZ = new float[0];
    private static int mipmappedTexture = -1;
    /** Насколько модель ниже потолка (блоков): чтобы верхние грани не мигали вровень с плоскостью потолка. */
    private static final double MODEL_TOP_GAP = 0.02;
    private static final double MODEL_MAX_STRETCH = 1.25;

    static {
        for (int i = 0; i < ITEMS.length; i++) {
            ITEMS[i] = new Item();
        }
    }

    private FuzzRenderer() {
    }

    /** Кто-то касается пуха в {@code pos}: он дрожит (вызывается с клиентского потока). */
    static void touch(BlockPos pos) {
        COLUMNS.computeIfAbsent(pos.toImmutable(), k -> new Column()).lastTouch = AnomalyClock.nanoTime();
    }

    /** Вспышка касания 0..1 сейчас (для проверок). */
    public static double flareLevel(BlockPos pos) {
        Column c = COLUMNS.get(pos);
        return c == null ? 0.0 : c.flare;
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
        boolean any = false;
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() == TileEntityAnomaly.Kind.FUZZ) {
                any = true;
                break;
            }
        }
        if (!any) {
            COLUMNS.clear();
            return;
        }
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        long now = AnomalyClock.nanoTime();
        double time = (now / 1.0e9) % 100000.0;

        itemCount = 0;
        int columns = 0;
        // хлопья нужно рисовать после прядей, поэтому сначала собираем всё, потом рисуем; параметры столбов для хлопьев запоминаем в этих списках
        java.util.List<double[]> flakeColumns = new java.util.ArrayList<>();
        java.util.List<TileEntityFuzz> flakeTiles = new java.util.ArrayList<>();
        java.util.List<ModelDraw> modelDraws = new java.util.ArrayList<>();
        FuzzModel model = FuzzModel.get();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() != TileEntityAnomaly.Kind.FUZZ || !(a instanceof TileEntityFuzz) || columns >= MAX_COLUMNS) {
                continue;
            }
            TileEntityFuzz tile = (TileEntityFuzz) a;
            BlockPos pos = tile.getPos();
            double cx = pos.getX() + 0.5;
            double cz = pos.getZ() + 0.5;
            double top = tile.top();
            double length = tile.length();
            double midY = top - length * 0.5;
            double dx = cx - px;
            double dz = cz - pz;
            double dy = midY - py;
            double dist = Math.sqrt(dx * dx + dz * dz + dy * dy);
            if (dist - length - tile.getRadius() > DRAW_DISTANCE) {
                continue;
            }
            columns++;
            Column col = COLUMNS.computeIfAbsent(pos.toImmutable(), k -> new Column());
            double dt = col.lastFrame == Long.MIN_VALUE ? 0.0 : Math.min(0.25, (now - col.lastFrame) / 1.0e9);
            col.lastFrame = now;
            double since = col.lastTouch == Long.MIN_VALUE ? -1.0 : (now - col.lastTouch) / 1.0e9;
            col.flare = FuzzLook.approach(col.flare, FuzzLook.flareTarget(since), dt);
            col.phase += dt * FuzzLook.shiver(col.flare);
            int radius = tile.getRadius();
            long seed = seedOf(pos);
            if (col.cachedRadius != radius) {
                int n = FuzzLook.strandCount(radius);
                col.strands = new FuzzLook.Strand[n];
                for (int i = 0; i < n; i++) {
                    col.strands[i] = new FuzzLook.Strand();
                    FuzzLook.strand(col.strands[i], seed, i, radius);
                }
                col.cachedRadius = radius;
            }
            // освещённость места с учётом времени суток: на клиенте World.getLight() небо не затемняет ночью, поэтому считаем сами
            int packedLight = mc.world.getCombinedLight(new BlockPos(pos.getX(), (int) Math.floor(midY), pos.getZ()), 0);
            int light = Math.max((packedLight >> 4) & 15, ((packedLight >> 20) & 15) - mc.world.calculateSkylightSubtracted(1.0F));
            double bright = FuzzLook.brightness(light);
            FuzzLook.tint(TINT);
            double distFade = Math.max(0.0, Math.min(1.0, (DRAW_DISTANCE - dist) / 12.0));
            if (model != null) { // модель автора вместо прядей и хлопьев
                ModelDraw md = new ModelDraw();
                md.cx = cx;
                md.cz = cz;
                md.top = top;
                md.length = length;
                md.radius = radius;
                md.fade = distFade;
                // модель освещает мир, как обычный предмет (лайтмап игры по свету в середине столба): сама она не светится
                int packed = mc.world.getCombinedLight(new BlockPos(pos.getX(), (int) Math.floor(midY), pos.getZ()), 0);
                md.lightU = packed & 0xFFFF;
                md.lightV = (packed >> 16) & 0xFFFF;
                md.phase = col.phase;
                md.seed = seed;
                modelDraws.add(md);
                continue;
            }
            for (FuzzLook.Strand s : col.strands) {
                if (itemCount >= MAX_STRAND_ITEMS) {
                    break;
                }
                Item it = ITEMS[itemCount];
                it.s = s;
                it.bx = cx + s.x;
                it.bz = cz + s.z;
                it.top = top;
                it.length = s.length * length;
                it.time = col.phase;
                double ddx = it.bx - px;
                double ddz = it.bz - pz;
                it.dist2 = ddx * ddx + ddz * ddz;
                it.alpha = s.alpha * FuzzLook.breath(s, time) * FuzzLook.cameraFade(Math.sqrt(it.dist2)) * distFade;
                double k = bright * s.tint;
                it.r = (float) (TINT[0] * k);
                it.g = (float) (TINT[1] * k);
                it.b = (float) (TINT[2] * k);
                itemCount++;
            }
            flakeColumns.add(new double[] {cx, cz, top, length, radius, bright * distFade, col.phase, seed});
            flakeTiles.add(tile);
        }
        if (itemCount == 0 && flakeColumns.isEmpty() && modelDraws.isEmpty()) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(-px, -py, -pz);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.depthMask(false);
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        if (!modelDraws.isEmpty()) {
            // текстура модели с обычной (не предумноженной) прозрачностью; тест прозрачности выключаем: альфа у текстуры слабая и иначе её отсекло бы
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableAlpha();
            drawModels(model, modelDraws);
            GlStateManager.enableAlpha();
        }
        drawStrands(px, pz);
        drawFlakes(flakeColumns, view, px, pz);
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
        // забываем столбы, которых больше нет
        Iterator<BlockPos> it = COLUMNS.keySet().iterator();
        while (it.hasNext()) {
            BlockPos pos = it.next();
            if (!(mc.world.getTileEntity(pos) instanceof TileEntityFuzz)) {
                it.remove();
            }
        }
    }

    /**
     * Рисует модель автора для каждого столба: каждая вершина сдвигается колыханием ({@link FuzzSway}: ведущее качание столба на высоту вершины плюс мелкое
     * дрожание волокон), потом все треугольники выводятся одним проходом. Модель вытягивается так, чтобы её верх был у потолка, а низ у конца столба
     * (по вертикали не больше чем в {@link #MODEL_MAX_STRETCH} раза от размеров модели), по горизонтали так, чтобы радиус модели совпал с радиусом зоны.
     * Цвет у модели общий (тёмно-серый из текстуры), порядок треугольников не важен: слои слабой прозрачности складываются почти одинаково в любом порядке.
     * Свечения нет: модель освещает лайтмап игры по свету в середине столба (днём тёмно-серая, ночью и в тёмном помещении темнеет вместе со всем вокруг).
     */
    private static void drawModels(FuzzModel m, java.util.List<ModelDraw> draws) {
        int n = m.vertexCount();
        if (modelX.length < n) {
            modelX = new float[n];
            modelY = new float[n];
            modelZ = new float[n];
        }
        useModelTexture();
        Minecraft.getMinecraft().entityRenderer.enableLightmap();
        double height = Math.max(1.0e-6, m.top - m.bottom);
        Tessellator tess = Tessellator.getInstance();
        for (ModelDraw d : draws) {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, d.lightU, d.lightV);
            double sxz = Math.max(0.3, d.radius / Math.max(0.1, m.radius));
            double sy = Math.min(MODEL_MAX_STRETCH, d.length / height);
            double amp = FuzzSway.amplitude(d.length);
            FuzzSway.drive(DRIVE, d.seed, d.phase);
            double driveX = DRIVE[0] * amp;
            double driveZ = DRIVE[1] * amp;
            double yTop = d.top - MODEL_TOP_GAP;
            for (int i = 0; i < n; i++) {
                double x = m.pos[i * 3];
                double y = m.pos[i * 3 + 1];
                double z = m.pos[i * 3 + 2];
                double hh = m.h[i];
                FuzzSway.flutter(FLUTTER, d.phase, x, z, hh, d.length);
                double bend = m.bend[i];
                modelX[i] = (float) (d.cx + x * sxz + driveX * bend + FLUTTER[0]);
                modelY[i] = (float) (yTop - (m.top - y) * sy);
                modelZ[i] = (float) (d.cz + z * sxz + driveZ * bend + FLUTTER[1]);
            }
            BufferBuilder buf = tess.getBuffer();
            buf.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_TEX_COLOR);
            float a = (float) d.fade;
            for (int k = 0; k < m.idx.length; k++) {
                int i = m.idx[k];
                buf.pos(modelX[i], modelY[i], modelZ[i]).tex(m.uv[i * 2], m.uv[i * 2 + 1]).color(1.0F, 1.0F, 1.0F, a).endVertex();
            }
            tess.draw();
        }
        Minecraft.getMinecraft().entityRenderer.disableLightmap();
    }

    /** Текстура модели: линейная фильтрация с мипмапами (мелкие волокна не рябят вдали) и повтор развёртки (её координаты выходят за 0..1). */
    private static void useModelTexture() {
        net.minecraft.client.renderer.texture.ITextureObject tex = Minecraft.getMinecraft().getTextureManager().getTexture(FuzzModel.TEXTURE);
        Minecraft.getMinecraft().getTextureManager().bindTexture(FuzzModel.TEXTURE);
        tex = Minecraft.getMinecraft().getTextureManager().getTexture(FuzzModel.TEXTURE);
        boolean mips = false;
        if (tex != null && GLContext.getCapabilities().OpenGL30) {
            if (mipmappedTexture != tex.getGlTextureId()) {
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
                mipmappedTexture = tex.getGlTextureId();
            }
            mips = true;
        }
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, mips ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
    }

    private static void useTexture(ResourceLocation rl) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(rl);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    /** Рисует пряди от дальних к ближним: каждая из {@link FuzzLook#SEGMENTS} отрезков, повёрнутых вокруг вертикали лицом к камере. */
    private static void drawStrands(double camX, double camZ) {
        if (itemCount == 0) {
            return;
        }
        for (int i = 1; i < itemCount; i++) {
            Item key = ITEMS[i];
            int j = i - 1;
            while (j >= 0 && ITEMS[j].dist2 < key.dist2) {
                ITEMS[j + 1] = ITEMS[j];
                j--;
            }
            ITEMS[j + 1] = key;
        }
        useTexture(TEX_STRANDS);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        int segs = FuzzLook.SEGMENTS;
        double[] lx = new double[segs + 1];
        double[] lz = new double[segs + 1];
        double[] rx2 = new double[segs + 1];
        double[] rz2 = new double[segs + 1];
        double[] yy = new double[segs + 1];
        double[] aa = new double[segs + 1];
        double[] vv = new double[segs + 1];
        for (int n = 0; n < itemCount; n++) {
            Item it = ITEMS[n];
            if (it.alpha < 0.003) {
                continue;
            }
            FuzzLook.Strand s = it.s;
            double tx = camX - it.bx;
            double tz = camZ - it.bz;
            double len = Math.sqrt(tx * tx + tz * tz);
            double rx = len < 1.0e-6 ? 1.0 : -tz / len;
            double rz = len < 1.0e-6 ? 0.0 : tx / len;
            double hw0 = s.width * 0.5 * QUAD_WIDEN * FuzzLook.closeWidth(len);
            for (int k = 0; k <= segs; k++) {
                double h = (double) k / segs;
                FuzzLook.sway(SWAY, s, it.time, h);
                double x = it.bx + SWAY[0];
                double z = it.bz + SWAY[1];
                double hw = hw0 * FuzzLook.widthAt(h);
                lx[k] = x - rx * hw;
                lz[k] = z - rz * hw;
                rx2[k] = x + rx * hw;
                rz2[k] = z + rz * hw;
                yy[k] = it.top - it.length * h;
                aa[k] = it.alpha * FuzzLook.lengthAlpha(h);
                vv[k] = INSET_V + h * (1.0 - 2.0 * INSET_V);
            }
            double ua = (double) s.variant / FuzzLook.VARIANTS + INSET_U;
            double ub = (double) (s.variant + 1) / FuzzLook.VARIANTS - INSET_U;
            double uLeft = s.flip ? ub : ua;
            double uRight = s.flip ? ua : ub;
            for (int k = 0; k < segs; k++) {
                float a0 = (float) aa[k];
                float a1 = (float) aa[k + 1];
                buf.pos(lx[k], yy[k], lz[k]).tex(uLeft, vv[k]).color(a0 * it.r, a0 * it.g, a0 * it.b, a0).endVertex();
                buf.pos(rx2[k], yy[k], rz2[k]).tex(uRight, vv[k]).color(a0 * it.r, a0 * it.g, a0 * it.b, a0).endVertex();
                buf.pos(rx2[k + 1], yy[k + 1], rz2[k + 1]).tex(uRight, vv[k + 1]).color(a1 * it.r, a1 * it.g, a1 * it.b, a1).endVertex();
                buf.pos(lx[k + 1], yy[k + 1], lz[k + 1]).tex(uLeft, vv[k + 1]).color(a1 * it.r, a1 * it.g, a1 * it.b, a1).endVertex();
            }
        }
        tess.draw();
    }

    /** Хлопья пуха: маленькие мягкие спрайты лицом к камере медленно падают вдоль столба. */
    private static void drawFlakes(java.util.List<double[]> columns, Entity view, double camX, double camZ) {
        if (columns.isEmpty()) {
            return;
        }
        useTexture(TEX_FLAKE);
        double yaw = Math.toRadians(view.rotationYaw);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (double[] c : columns) {
            double cx = c[0];
            double cz = c[1];
            double top = c[2];
            double length = c[3];
            int radius = (int) c[4];
            double level = Math.max(0.0, Math.min(1.0, c[5]));
            double phase = c[6];
            long seed = (long) c[7];
            int n = FuzzLook.flakeCount(radius);
            for (int i = 0; i < n; i++) {
                if (!FuzzLook.flake(FLAKE, seed, i, phase, radius, length, level)) {
                    continue;
                }
                double x = cx + FLAKE.x;
                double y = top - FLAKE.depth;
                double z = cz + FLAKE.z;
                double th = Math.toRadians(FLAKE.rotation);
                double c0 = Math.cos(th) * FLAKE.size;
                double s0 = Math.sin(th) * FLAKE.size;
                // оси спрайта: «вправо» от камеры и «вверх», повёрнутые на угол хлопка
                double ux = rx * c0;
                double uy = s0;
                double uz = rz * c0;
                double vx = -rx * s0;
                double vy = c0;
                double vz = -rz * s0;
                float w = (float) FLAKE.alpha;
                float cr = w * 0.92F;
                float cg = w * 0.92F;
                float cb = w * 0.88F;
                buf.pos(x - ux - vx, y - uy - vy, z - uz - vz).tex(0.0, 1.0).color(cr, cg, cb, w).endVertex();
                buf.pos(x + ux - vx, y + uy - vy, z + uz - vz).tex(1.0, 1.0).color(cr, cg, cb, w).endVertex();
                buf.pos(x + ux + vx, y + uy + vy, z + uz + vz).tex(1.0, 0.0).color(cr, cg, cb, w).endVertex();
                buf.pos(x - ux + vx, y - uy + vy, z - uz + vz).tex(0.0, 0.0).color(cr, cg, cb, w).endVertex();
            }
        }
        tess.draw();
    }
}
