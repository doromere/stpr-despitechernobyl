package ru.despitechernobyl.mc.client.hud;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestProgress;
import ru.despitechernobyl.core.quest.QuestStage;
import ru.despitechernobyl.core.ui.CompassMath;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.core.ui.MinimapMath;
import ru.despitechernobyl.mc.client.quest.ClientQuestState;
import ru.despitechernobyl.mc.client.ui.UiDraw;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Радар / миникарта HUD v3 по макету автора (art/ui/new_minimap.png + new_VIEW.png, 1920x1080):
 * - Прижат к правому верхнему углу (240x214), сверху — название локации и игровое время.
 * - Круг миникарты (в будущем под него ляжет карта локации) с сектором обзора, белой стрелкой игрока,
 *   меткой Севера (С) и маркерами активных заданий. Мобов миникарта не показывает.
 * - Счётчик слева внизу — радар-триггер: считает только других игроков в радиусе (без точек на круге).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class MinimapHud {

    private static final float W = 240.0F;
    private static final float TOP_Y = 18.0F;
    private static final float CX = 109.5F;
    private static final float CY = 116.5F;
    private static final float RADIUS = 80.5F;
    private static final double RANGE_BLOCKS = 48.0;

    private static final int CIRCLE_SEGMENTS = 48;

    private MinimapHud() {
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null || player.isSpectator()
                || !ModConfig.ui.showMinimap || HudVisibility.isHidden()) {
            return;
        }

        float yaw = player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw) * event.getPartialTicks();
        double azimuth = CompassMath.yawToAzimuth(yaw);
        boolean ru = mc.gameSettings.language == null
                || mc.gameSettings.language.toLowerCase(Locale.ROOT).startsWith("ru");
        boolean preview = HudPreviewState.isActive();

        HudLayout.Frame hud = HudScreen.begin(mc);
        GlStateManager.translate((float) (hud.width - W), (float) hud.topY(TOP_Y), 0.0F);

        UiFont regular = UiFont.regular();
        UiFont bold = UiFont.bold();

        // 1. Строка локации и времени над корпусом (y=4, выровнено по центру/правому краю как в new_VIEW.png)
        String locName = preview ? "Перепутье #1" : locationLabel(mc, player);
        String timeStr = preview ? "14:35" : MinimapMath.formatWorldTime(mc.world.getWorldTime());
        String topLine = locName + "  |  " + timeStr;
        float topW = regular.width(topLine, 10.5F, 0.2F);
        float topX = Math.max(24.0F, W - 12.0F - topW);
        regular.draw(topLine, topX + 0.8F, 5.0F, 10.5F, 0xAA000000, 0.2F);
        regular.draw(topLine, topX, 4.0F, 10.5F, 0xFFD4D4D4, 0.2F);

        // 2. Фигурный корпус радара (точно по new_minimap.png)
        drawMinimapFrame();

        // 3. Тёмный круг радара (чуть глубже корпуса #1E1E1E), концентрические кольца, крестовина, конус обзора
        drawFilledCircle(CX, CY, RADIUS, 0xF0121212);
        drawVisionCone(CX, CY, RADIUS - 1.5F);
        drawCircleOutline(CX, CY, RADIUS * 0.34F, 0x2EFFFFFF, 1.0F);
        drawCircleOutline(CX, CY, RADIUS * 0.67F, 0x2EFFFFFF, 1.0F);
        // Крестовина осей
        Gui.drawRect(Math.round(CX - RADIUS + 2), Math.round(CY), Math.round(CX + RADIUS - 2), Math.round(CY) + 1, 0x22FFFFFF);
        Gui.drawRect(Math.round(CX), Math.round(CY - RADIUS + 2), Math.round(CX) + 1, Math.round(CY + RADIUS - 2), 0x22FFFFFF);
        drawCircleOutline(CX, CY, RADIUS, 0xAA686868, 1.2F);

        // 4. Метка Севера (вращается по реальному азимуту; вверху когда игрок смотрит на Север)
        MinimapMath.RadarPoint north = MinimapMath.project(0.0, -100.0, azimuth, 100.0);
        float nx = (float) (CX + north.x * (RADIUS - 11.5F));
        float ny = (float) (CY + north.y * (RADIUS - 11.5F)) - 5.0F;
        bold.drawCentered(ru ? "С" : "N", nx, ny, 9.5F, 0xFFEAEAEA, 0.0F);

        // 5. Радар-триггер (только игроки рядом, без точек мобов) и маркер цели квеста
        int contacts;
        if (preview) {
            contacts = 4;
            drawQuestDiamond(CX + 18.0F, CY - 58.0F, 3.8F, 0xFFD8A838);
        } else {
            contacts = countNearbyPlayers(mc, player);
            drawTrackedQuestMarker(player, azimuth);
        }

        // 6. Центральная острая белая стрелка игрока
        UiDraw.polygon(0xFFFFFFFF,
                CX, CY - 7.5F,
                CX + 4.8F, CY + 5.5F,
                CX, CY + 2.5F,
                CX - 4.8F, CY + 5.5F);

        // 7. Декоративная вертикальная шкала справа (как в new_minimap.png)
        Gui.drawRect(225, 56, 226, 110, 0x88949494);
        int[] tickW = {5, 9, 5, 9, 5};
        for (int i = 0; i < tickW.length; i++) {
            int ty = 62 + i * 11;
            Gui.drawRect(220 - tickW[i], ty, 220, ty + 1, 0x77949494);
        }

        // 8. Левый нижний угол корпуса: вертикальная риска | и счётчик контактов рядом
        Gui.drawRect(10, 184, 11, 200, 0xAA8A8A8A);
        regular.draw(String.valueOf(contacts), 20.0F, 184.5F, 13.5F, HudV3Draw.C_TEXT, 0.0F);

        HudScreen.end();
    }

    /**
     * Радар-триггер: считает только других живых игроков в радиусе {@link #RANGE_BLOCKS}.
     * Мобы на миникарте и в счётчике не отображаются.
     */
    private static int countNearbyPlayers(Minecraft mc, EntityPlayerSP player) {
        double maxSq = RANGE_BLOCKS * RANGE_BLOCKS;
        int count = 0;
        for (EntityPlayer other : mc.world.playerEntities) {
            if (other == player || other.isDead || other.isInvisible() || other.isSpectator()) {
                continue;
            }
            double dx = other.posX - player.posX;
            double dz = other.posZ - player.posZ;
            if (dx * dx + dz * dz <= maxSq) {
                count++;
            }
        }
        return count;
    }

    private static void drawTrackedQuestMarker(EntityPlayerSP player, double azimuth) {
        QuestDefinition def = ClientQuestState.getTrackedDefinition();
        QuestProgress prog = ClientQuestState.getTrackedProgress();
        if (def == null || prog == null) {
            return;
        }
        QuestStage stage = def.getStage(prog.getStageIndex());
        if (stage == null) {
            return;
        }
        List<QuestObjective> objs = stage.getObjectives();
        for (int i = 0; i < objs.size(); i++) {
            QuestObjective o = objs.get(i);
            if (o.isHidden()) {
                continue;
            }
            AreaPoint pt = ClientQuestState.resolveArea(def.getId(), prog.getStageIndex(), i, o);
            if (pt == null || pt.getDimension() != player.dimension) {
                continue;
            }
            MinimapMath.RadarPoint rp = MinimapMath.project(pt.getX() - player.posX, pt.getZ() - player.posZ, azimuth, RANGE_BLOCKS);
            float r = rp.clamped ? (RADIUS - 3.5F) : (RADIUS - 5.5F);
            drawQuestDiamond((float) (CX + rp.x * r), (float) (CY + rp.y * r), 3.6F, 0xFFD8A838);
            break;
        }
    }

    private static String locationLabel(Minecraft mc, EntityPlayerSP player) {
        if (player.dimension == -1) {
            return "Подземелье";
        }
        if (player.dimension == 1) {
            return "Аномальный сектор";
        }
        String biome = mc.world.getBiome(player.getPosition()).getBiomeName();
        return (biome == null || biome.trim().isEmpty()) ? "Зона" : biome;
    }

    /** Точный многоугольник корпуса радара из art/ui/new_minimap.png (240x214). */
    private static void drawMinimapFrame() {
        float[] poly = {
                66, 22,   78, 22,   82, 26,   134, 26,  138, 22,  240, 22,
                240, 141, 214, 141, 201, 154, 201, 168, 157, 212,
                6, 212,   0, 206,   0, 175,   20, 155,  20, 68
        };
        HudV3Draw.drawNotchedShape(CX, CY, poly, HudV3Draw.C_BG, HudV3Draw.C_EDGE);
    }

    private static void drawFilledCircle(float cx, float cy, float r, int color) {
        float a = (color >>> 24 & 255) / 255.0F;
        float cr = (color >> 16 & 255) / 255.0F;
        float cg = (color >> 8 & 255) / 255.0F;
        float cb = (color & 255) / 255.0F;
        GlStateManager.disableTexture2D();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(cx, cy, 0.0).color(cr, cg, cb, a).endVertex();
        for (int i = 0; i <= CIRCLE_SEGMENTS; i++) {
            double ang = (Math.PI * 2.0 * i) / CIRCLE_SEGMENTS;
            buf.pos(cx + Math.cos(ang) * r, cy + Math.sin(ang) * r, 0.0).color(cr, cg, cb, a).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }

    private static void drawCircleOutline(float cx, float cy, float r, int color, float lineW) {
        float a = (color >>> 24 & 255) / 255.0F;
        float cr = (color >> 16 & 255) / 255.0F;
        float cg = (color >> 8 & 255) / 255.0F;
        float cb = (color & 255) / 255.0F;
        GlStateManager.disableTexture2D();
        GL11.glLineWidth(lineW);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < CIRCLE_SEGMENTS; i++) {
            double ang = (Math.PI * 2.0 * i) / CIRCLE_SEGMENTS;
            buf.pos(cx + Math.cos(ang) * r, cy + Math.sin(ang) * r, 0.0).color(cr, cg, cb, a).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }

    /** Полупрозрачный конус обзора игрока вверх (±30°). */
    private static void drawVisionCone(float cx, float cy, float r) {
        GlStateManager.disableTexture2D();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(cx, cy, 0.0).color(1.0F, 1.0F, 1.0F, 0.16F).endVertex();
        int steps = 12;
        double start = Math.toRadians(-120.0);
        double end = Math.toRadians(-60.0);
        for (int i = 0; i <= steps; i++) {
            double ang = start + (end - start) * (i / (double) steps);
            buf.pos(cx + Math.cos(ang) * r, cy + Math.sin(ang) * r, 0.0).color(1.0F, 1.0F, 1.0F, 0.02F).endVertex();
        }
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableTexture2D();
    }

    private static void drawQuestDiamond(float x, float y, float r, int color) {
        UiDraw.polygon(color, x, y - r, x + r, y, x, y + r, x - r, y);
    }
}
