package ru.despitechernobyl.mc.client.anomaly;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.KisselLook;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityKissel;

/**
 * Вид аномалии «Кисель» по фото-референсу автора (неоново-зелёная гелевая лужа с яркими жилками), плюс небольшая анимация: края дышат, по
 * жилкам бегут волны света, со дна поднимаются и лопаются пузыри. Саму картинку считает шейдер {@link KisselShader}, числа пузырей и
 * огибающие {@link KisselLook} (без Minecraft, с тестами). Когда в луже кто-то стоит (сообщение {@code KISSEL_STIR} от сервера, раз в
 * полсекунды), лужа «закипает»: пузыри идут чаще, жилки ярче; потом за пару секунд успокаивается. Два вида: зелёный и бирюзовый (цвета
 * в {@link KisselLook#glowColor}). Шейдер лёгкий (один квадрат на лужу), поэтому отдельной настройки нет.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class KisselRenderer {

    private static final double DRAW_DISTANCE = 80.0;

    private static final class Puddle {
        long lastTouch = Long.MIN_VALUE;
        long firstTouch = Long.MIN_VALUE;
        /** Часы пузырей: идут как время, но быстрее при кипении (накапливаются по кадрам, чтобы скорость менялась без скачков). */
        double phase;
        long lastFrame = Long.MIN_VALUE;
        double stir;
    }

    private static final Map<BlockPos, Puddle> PUDDLES = new HashMap<>();
    private static final FloatBuffer BUBBLES = BufferUtils.createFloatBuffer(KisselLook.BUBBLES * 4);
    private static final KisselLook.Bubble BUBBLE = new KisselLook.Bubble();

    private KisselRenderer() {
    }

    /** Кто-то стоит в луже в {@code pos}: она закипает (вызывается с клиентского потока). */
    static void stir(BlockPos pos) {
        Puddle p = PUDDLES.computeIfAbsent(pos.toImmutable(), k -> new Puddle());
        long now = AnomalyClock.nanoTime();
        double since = p.lastTouch == Long.MIN_VALUE ? 99.0 : (now - p.lastTouch) / 1.0e9;
        if (since > KisselLook.STIR_FALL_SECONDS + 0.5) {
            p.firstTouch = now; // вошли заново: кипение нарастает с нуля
        }
        p.lastTouch = now;
    }

    /** Кипение лужи 0..1 сейчас (для частиц и проверок). */
    public static double stirLevel(BlockPos pos) {
        Puddle p = PUDDLES.get(pos);
        return p == null ? 0.0 : p.stir;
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
            if (a.getKind() == TileEntityAnomaly.Kind.KISSEL) {
                any = true;
                break;
            }
        }
        if (!any) {
            PUDDLES.clear();
            return;
        }
        if (!KisselShader.ready()) {
            return;
        }
        double pt = event.getPartialTicks();
        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        long now = AnomalyClock.nanoTime();
        double time = (now / 1.0e9) % 10000.0;

        boolean started = false;
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() != TileEntityAnomaly.Kind.KISSEL || !(a instanceof TileEntityKissel)) {
                continue;
            }
            BlockPos pos = a.getPos();
            double dx = pos.getX() + 0.5 - px;
            double dz = pos.getZ() + 0.5 - pz;
            double dist = Math.sqrt(dx * dx + dz * dz + (pos.getY() - py) * (pos.getY() - py));
            if (dist - a.getRadius() * 1.6 > DRAW_DISTANCE) {
                continue;
            }
            Puddle p = PUDDLES.computeIfAbsent(pos.toImmutable(), k -> new Puddle());
            double stir = 0.0;
            if (p.lastTouch != Long.MIN_VALUE) {
                stir = KisselLook.stir((now - p.lastTouch) / 1.0e9) * KisselLook.stirRise((now - p.firstTouch) / 1.0e9);
            }
            p.stir = stir;
            double dt = p.lastFrame == Long.MIN_VALUE ? 0.0 : Math.min(0.25, (now - p.lastFrame) / 1.0e9);
            p.lastFrame = now;
            p.phase += dt * KisselLook.bubbleSpeed(stir);

            boolean cyan = ((TileEntityKissel) a).isCyan();
            long seed = seedOf(pos);
            double[] glow = KisselLook.glowColor(cyan);
            double radius = a.getRadius();
            BUBBLES.clear();
            for (int i = 0; i < KisselLook.BUBBLES; i++) {
                if (KisselLook.bubble(BUBBLE, seed, i, p.phase)) {
                    BUBBLES.put((float) (BUBBLE.x)).put((float) (BUBBLE.z)).put((float) BUBBLE.size).put((float) BUBBLE.pop);
                } else {
                    BUBBLES.put(0f).put(0f).put(0f).put(0f);
                }
            }
            BUBBLES.flip();

            if (!started) {
                started = true;
                GlStateManager.pushMatrix();
                GlStateManager.translate(-px, -py, -pz);
                GlStateManager.disableLighting();
                GlStateManager.disableCull();
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                GlStateManager.depthMask(false);
                GlStateManager.enablePolygonOffset();
                GlStateManager.doPolygonOffset(-2.0F, -2.0F);
                GlStateManager.disableTexture2D();
                GL20.glUseProgram(KisselShader.program());
            }
            GL20.glUniform1f(KisselShader.uTime, (float) time);
            GL20.glUniform1f(KisselShader.uRadius, (float) radius);
            GL20.glUniform1f(KisselShader.uSeed, (float) ((seed & 1023L) / 17.0));
            GL20.glUniform1f(KisselShader.uGlow, (float) KisselLook.glow(time, seed, stir));
            GL20.glUniform1f(KisselShader.uStir, (float) stir);
            GL20.glUniform1f(KisselShader.uAlpha, (float) Math.max(0.0, Math.min(1.0, (DRAW_DISTANCE - dist) / 16.0)));
            GL20.glUniform3f(KisselShader.uColor, (float) glow[0], (float) glow[1], (float) glow[2]);
            if (cyan) {
                GL20.glUniform3f(KisselShader.uBase, 0.01f, 0.12f, 0.16f);
            } else {
                GL20.glUniform3f(KisselShader.uBase, 0.03f, 0.15f, 0.01f);
            }
            GL20.glUniform4(KisselShader.uBub, BUBBLES);

            double half = radius * 1.6;
            double y = pos.getY() + 0.02;
            Tessellator tess = Tessellator.getInstance();
            BufferBuilder buf = tess.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            double cx = pos.getX() + 0.5;
            double cz = pos.getZ() + 0.5;
            buf.pos(cx - half, y, cz - half).tex(-half, -half).endVertex();
            buf.pos(cx - half, y, cz + half).tex(-half, half).endVertex();
            buf.pos(cx + half, y, cz + half).tex(half, half).endVertex();
            buf.pos(cx + half, y, cz - half).tex(half, -half).endVertex();
            tess.draw();
        }
        if (started) {
            GL20.glUseProgram(0);
            GlStateManager.enableTexture2D();
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
        // забываем лужи, которых больше нет
        Iterator<BlockPos> it = PUDDLES.keySet().iterator();
        while (it.hasNext()) {
            BlockPos pos = it.next();
            if (!(mc.world.getTileEntity(pos) instanceof TileEntityKissel)) {
                it.remove();
            }
        }
    }
}
